package org.npu.face_control

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.hardware.display.DisplayManager
import android.util.DisplayMetrics
import android.util.Log
import android.view.Display
import android.view.OrientationEventListener
import android.view.WindowManager
import android.widget.Toast
import androidx.camera.core.CameraSelector
import androidx.camera.core.CameraState
import androidx.camera.core.ImageAnalysis
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.npu.face_control.config.ConfigRepository
import org.npu.face_control.config.GestureBehavior
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * ============================================================
 * 前台服务 + 调度中枢 — 本 App 的"大脑"
 *
 * 职责链：
 *   CameraX (前置摄像头)
 *       ↓ 逐帧
 *   FaceAnalyzer (MediaPipe 人脸检测)
 *       ↓ 识别出 FaceAction
 *   当前方法 (判断横/竖屏，映射为具体手势)
 *       ↓ 调用
 *   FaceAccessibilityService (无障碍手势执行)
 *       ↓
 *   系统触摸事件 → 被控制 App 响应
 * ============================================================
 */
class FaceControlForegroundService : LifecycleService() {

    enum class Status { STOPPED, STARTING, RUNNING, PAUSED, FAILED }

    companion object {
        private val serviceStatus = MutableStateFlow(Status.STOPPED)
        val status = serviceStatus.asStateFlow()
        private val pointerStatus = MutableStateFlow(false)
        val pointerVisible = pointerStatus.asStateFlow()
        const val ACTION_TOGGLE_POINTER = "org.npu.face_control.TOGGLE_POINTER"
        const val ACTION_RESUME_CONTROL = "org.npu.face_control.RESUME_CONTROL"
        private const val ACTION_STOP = "org.npu.face_control.STOP"

        private const val TAG = "FaceControlService"
        private const val CHANNEL_ID = "face_control_channel"
        private const val NOTIFICATION_ID = 1
        private const val ERROR_NOTIFICATION_ID = 2

        // ============================================================
        // 手势坐标常量（屏幕百分比，横竖屏通用；由 px()/py() 换算为像素）
        // ============================================================
        private const val X_CENTER = 0.5f
        private const val Y_CENTER = 0.5f
        private const val Y_TOP = 0.25f
        private const val Y_BOTTOM = 0.75f
        private const val X_LEFT = 0.1f
        private const val X_RIGHT = 0.9f
        private const val VIDEO_X_LEFT = 0.35f
        private const val VIDEO_X_RIGHT = 0.65f

        // 准心光标屏幕边距（像素，避免光标贴边）；步长改为读配置
        private const val CROSSHAIR_MARGIN = 30f

        // 命中检测（高亮命中目标）的节流间隔（毫秒）
        private const val HIT_TEST_INTERVAL_MS = 400L
    }

    /** 相机分析运行在独立线程，不阻塞主线程 */
    private lateinit var cameraExecutor: ExecutorService

    /** CameraX 相机提供者，用于资源释放 */
    private var cameraProvider: ProcessCameraProvider? = null

    /** 人脸分析器实例，用于释放资源 */
    private var faceAnalyzer: FaceAnalyzer? = null

    /** 屏幕尺寸，用于百分比坐标换算（动态更新） */
    private var screenWidth = 1080
    private var screenHeight = 2400

    /** 横竖屏切换时同步 CameraX targetRotation，保持相机图像中的人脸正立。 */
    private var imageAnalysis: ImageAnalysis? = null

    /** 方向传感器用于相机与映射选择，屏幕尺寸仍用于触摸坐标。 */
    @Volatile private var isDevicePortrait = true

    private var physicalRotation: Int? = null
    @Volatile private var paused = false
    private val orientationListener by lazy {
        object : OrientationEventListener(this) {
            override fun onOrientationChanged(orientation: Int) {
                val rotation = cameraRotationFromAngle(orientation) ?: return
                if (physicalRotation == rotation) return
                physicalRotation = rotation
                refreshCameraOrientation(currentDisplayRotation())
                resetPointing()
            }
        }
    }

    /** 显示旋转监听：设备旋转时同步 CameraX targetRotation，从根上解耦手势与朝向 */
    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) {}
        override fun onDisplayRemoved(displayId: Int) {}
        override fun onDisplayChanged(displayId: Int) {
            if (displayId == Display.DEFAULT_DISPLAY) applyDisplayOrientation()
        }
    }

    // ================================================================
    // 准心模式（用户自选点击/长按位置）
    // ================================================================

    /** 准心模式是否开启 */
    @Volatile private var crosshairMode = false

    /** 准心悬浮窗实例（主线程创建/移除，相机线程读取，用 @Volatile 保证可见性） */
    @Volatile private var crosshairView: CursorOverlayView? = null

    /** 用户选定的位置（像素），-1 表示未设置 */
    @Volatile private var selectedX = -1f
    @Volatile private var selectedY = -1f

    /** 准心光标当前位置（像素），仅在准心模式下有效 */
    @Volatile private var cursorX = 0f
    @Volatile private var cursorY = 0f

    /** 上次命中检测时间（用于节流，避免每帧遍历节点树） */
    private var lastHitTestTime = 0L

    /** 命中检测是否正在执行（防止上一次未完成时再排队） */
    @Volatile private var hitTestInProgress = false

    /** 命中检测线程：节点树遍历较重，放后台线程避免阻塞主线程导致光标卡顿 */
    private val hitTestExecutor = Executors.newSingleThreadExecutor()

    private var lastCursorFrameMs = 0L
    private var previousRotation: Int? = null
    private var stopping = false
    private var cameraRequested = false

    /** 主线程 Handler：悬浮窗挂载/移除、Toast 必须在主线程执行 */
    private val mainHandler = Handler(Looper.getMainLooper())

    // ================================================================
    // 生命周期
    // ================================================================

    override fun onCreate() {
        super.onCreate()
        ConfigRepository.init(applicationContext)
        cameraExecutor = Executors.newSingleThreadExecutor()
        updateScreenSize()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        if (intent?.action == ACTION_STOP || FaceAccessibilityService.instance == null) {
            stopping = true
            stopSelf()
        } else if (intent?.action == ACTION_TOGGLE_POINTER || intent?.action == ACTION_RESUME_CONTROL) {
            if (!stopping && serviceStatus.value == Status.RUNNING && intent.action == ACTION_TOGGLE_POINTER) {
                toggleCrosshairMode()
            } else if (!stopping && serviceStatus.value == Status.PAUSED && intent.action == ACTION_RESUME_CONTROL) {
                toggleControlPause()
            } else if (!cameraRequested) stopSelf()
        } else if (!stopping && !cameraRequested) {
            cameraRequested = true
            createNotificationChannel()
            try {
                startForeground(NOTIFICATION_ID, createNotification())
                serviceStatus.value = Status.STARTING
                startCamera()
                registerDisplayOrientationListener()
                if (orientationListener.canDetectOrientation()) orientationListener.enable()
            } catch (error: SecurityException) {
                Log.e(TAG, "相机权限不可用", error)
                handleCameraFailure()
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        stopping = true
        if (cameraRequested) orientationListener.disable()
        FaceAccessibilityService.instance?.stopPendingActions()
        mainHandler.removeCallbacksAndMessages(null)
        if (serviceStatus.value != Status.FAILED) serviceStatus.value = Status.STOPPED
        super.onDestroy()
        try {
            (getSystemService(Context.DISPLAY_SERVICE) as DisplayManager)
                .unregisterDisplayListener(displayListener)
        } catch (e: Exception) {
            Log.w(TAG, "反注册显示监听失败", e)
        }
        releaseResources()
    }

    override fun onBind(intent: Intent): IBinder? {
        super.onBind(intent)
        return null  // 非绑定服务
    }

    /**
     * 屏幕方向变化时重新获取尺寸，保证坐标计算准确
     */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        applyDisplayOrientation()
    }

    // ================================================================
    // 屏幕尺寸工具
    // ================================================================

    /**
     * 动态获取屏幕真实尺寸，兼容不同 API 版本。
     */
    private fun updateScreenSize() {
        val windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.maximumWindowMetrics.bounds
            screenWidth = bounds.width()
            screenHeight = bounds.height()
        } else {
            val metrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay.getRealMetrics(metrics)
            screenWidth = metrics.widthPixels
            screenHeight = metrics.heightPixels
        }
        Log.d(TAG, "屏幕尺寸更新: ${screenWidth}x${screenHeight}")
    }

    /** 当前默认显示屏旋转常量（Surface.ROTATION_0/90/180/270） */
    private fun currentDisplayRotation(): Int {
        val dm = getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
        return dm.getDisplay(Display.DEFAULT_DISPLAY).rotation
    }

    /**
     * 刷新显示尺寸；相机与映射优先使用设备物理朝向。
     */
    private fun applyDisplayOrientation() {
        val oldWidth = screenWidth
        val oldHeight = screenHeight
        updateScreenSize()
        val rot = currentDisplayRotation()
        refreshCameraOrientation(rot)
        if (previousRotation != null &&
            (previousRotation != rot || oldWidth != screenWidth || oldHeight != screenHeight)
        ) {
            resetPointing()
        }
        previousRotation = rot
        Log.i(TAG, "显示朝向更新: rotation=$rot 竖屏=$isDevicePortrait")
    }

    private fun refreshCameraOrientation(displayRotation: Int) {
        val cameraRotation = physicalRotation ?: displayRotation
        val sameAxis = (cameraRotation - displayRotation) % 2 == 0
        isDevicePortrait = (screenHeight >= screenWidth) == sameAxis
        imageAnalysis?.let { analysis ->
            if (analysis.targetRotation != cameraRotation) {
                analysis.targetRotation = cameraRotation
                faceAnalyzer?.resetAfterRotation()
            }
        }
    }

    private fun resetPointing() {
        FaceAccessibilityService.instance?.stopPendingActions()
        crosshairMode = false
        removeCrosshairOverlay()
        selectedX = -1f
        selectedY = -1f
        lastCursorFrameMs = 0L
    }

    /** 注册显示旋转监听（系统已融合陀螺仪/加速度计给出显示旋转，比 resources.configuration 可靠） */
    private fun registerDisplayOrientationListener() {
        val dm = getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
        dm.registerDisplayListener(displayListener, null)
        applyDisplayOrientation()
    }

    /** 百分比 X 坐标 → 像素值 */
    private fun px(percentX: Float): Float = screenWidth * percentX

    /** 百分比 Y 坐标 → 像素值 */
    private fun py(percentY: Float): Float = screenHeight * percentY

    // ================================================================
    // 前台服务通知
    // ================================================================

    /** 创建通知渠道（Android 8+ 必须） */
    private fun createNotificationChannel() {
        val channelName = "Face Control Service"
        val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(CHANNEL_ID, channelName, NotificationManager.IMPORTANCE_LOW)
        manager.createNotificationChannel(channel)
    }

    /** 构建通知内容 */
    private fun createNotification(): Notification {
        val stop = PendingIntent.getService(
            this, 0, Intent(this, FaceControlForegroundService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("FaceControl 面控中")
            .setContentText("前置相机正在识别面部动作")
            .setOngoing(true)
            .setContentIntent(open)
            .addAction(0, "停止面控", stop)
            .setSmallIcon(R.mipmap.ic_launcher)
            .build()
    }

    /**
     * 显示错误通知（摄像头启动失败时）
     */
    private fun showErrorNotification() {
        val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("FaceControl 启动失败")
            .setContentText("无法访问摄像头，请检查权限或摄像头是否被占用")
            .setSmallIcon(R.mipmap.ic_launcher)
            .setAutoCancel(true)
            .build()
        manager.notify(ERROR_NOTIFICATION_ID, notification)
    }

    // ================================================================
    // CameraX 相机流水线
    // ================================================================

    /**
     * 启动前置摄像头 + 人脸分析
     */
    private fun startCamera() {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)
        cameraProviderFuture.addListener({
            if (stopping) return@addListener
            try {
                cameraProvider = cameraProviderFuture.get()

                // ----- 图像分析器配置 -----
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                    .build()
                // 初始目标旋转跟随当前显示方向，保证关键点一开始就处于显示坐标系
                analysis.targetRotation = physicalRotation ?: currentDisplayRotation()
                imageAnalysis = analysis

                // ----- 人脸分析器 -----
                val analyzer = FaceAnalyzer(
                    context = this,
                    onActionDetected = { action ->
                        mainHandler.post { if (!stopping) handleFaceAction(action) }
                    },
                    onHeadDirection = { dx, dy ->
                        val frameMs = SystemClock.uptimeMillis()
                        if (crosshairMode) mainHandler.post {
                            if (!stopping) handleHeadDirection(dx, dy, frameMs)
                        }
                    },
                    onFaceLost = {
                        mainHandler.post {
                            FaceAccessibilityService.instance?.stopPendingActions()
                            lastCursorFrameMs = 0L
                        }
                    },
                    isActionMapped = { action ->
                        val behavior = behaviorFor(action)
                        behavior != GestureBehavior.NONE && (!paused || behavior == GestureBehavior.TOGGLE_PAUSE)
                    },
                    useHeadSequences = {
                        paused || (!crosshairMode && ConfigRepository.effective().compoundGesturesEnabled)
                    },
                    confirmLongBlinkOnReopen = { crosshairMode },
                    onInitFailed = { error ->
                        Log.e(TAG, "人脸识别模型初始化失败", error)
                        handleCameraFailure()
                    }
                )
                faceAnalyzer = analyzer
                analysis.setAnalyzer(cameraExecutor, analyzer)

                if (stopping) return@addListener
                val camera = cameraProvider?.bindToLifecycle(
                    this, CameraSelector.DEFAULT_FRONT_CAMERA, analysis
                )
                camera?.cameraInfo?.cameraState?.observe(this) { state ->
                    when {
                        stopping -> Unit
                        state.error != null -> handleCameraFailure()
                        state.type == CameraState.Type.OPEN ->
                            serviceStatus.value = if (paused) Status.PAUSED else Status.RUNNING
                        else -> {
                            resetPointing()
                            serviceStatus.value = Status.STARTING
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "摄像头启动失败", e)
                handleCameraFailure()
            }
        }, ContextCompat.getMainExecutor(this))
    }

    /**
     * 摄像头打开失败时的处理：通知用户 + 停止服务
     */
    private fun handleCameraFailure() {
        if (stopping) return
        stopping = true
        serviceStatus.value = Status.FAILED
        Toast.makeText(
            this,
            "无法启动摄像头，FaceControl 服务已停止",
            Toast.LENGTH_LONG
        ).show()

        showErrorNotification()
        stopSelf()
    }

    // ================================================================
    // 资源释放
    // ================================================================

    /**
     * 统一释放摄像头及线程资源
     */
    private fun releaseResources() {
        try {
            cameraProvider?.unbindAll()
        } catch (e: Exception) {
            Log.e(TAG, "解绑摄像头时出错", e)
        } finally {
            cameraProvider = null
        }

        try {
            faceAnalyzer?.close()
        } catch (e: Exception) {
            Log.e(TAG, "关闭 FaceAnalyzer 时出错", e)
        } finally {
            faceAnalyzer = null
        }

        removeCrosshairOverlay()
        LiveMetrics.update(FaceMetrics())

        if (::cameraExecutor.isInitialized) {
            cameraExecutor.shutdown()
        }
        hitTestExecutor.shutdown()
    }

    // ================================================================
    // 动作→手势 映射调度
    // ================================================================

    private fun handleFaceAction(action: FaceAnalyzer.FaceAction) {
        val service = FaceAccessibilityService.instance
        if (service == null) {
            Log.w(TAG, "FaceAccessibilityService 未启动，无法执行手势")
            return
        }

        val behavior = behaviorFor(action)
        if (paused && behavior != GestureBehavior.TOGGLE_PAUSE) return
        if (action == FaceAnalyzer.FaceAction.MOUTH_CLOSE) service.stopContinuousPress()

        // 切换准心模式：需在 updateScreenSize 之前处理（与旧逻辑一致）
        if (behavior == GestureBehavior.TOGGLE_CROSSHAIR) {
            toggleCrosshairMode()
            return
        }
        if (behavior == GestureBehavior.NONE) return

        if (behavior != GestureBehavior.PRESS_START) service.stopPendingActions()
        dispatchBehavior(behavior, service)
    }

    private fun behaviorFor(action: FaceAnalyzer.FaceAction): GestureBehavior {
        val config = ConfigRepository.effective()
        if (action == FaceAnalyzer.FaceAction.SHAKE_TWICE || action == FaceAnalyzer.FaceAction.NOD_TWICE) {
            if ((!config.compoundGesturesEnabled && !paused) || crosshairMode) return GestureBehavior.NONE
            return if (action == FaceAnalyzer.FaceAction.SHAKE_TWICE) config.horizontalCompound else config.verticalCompound
        }
        val map = when {
            crosshairMode -> config.crosshairMap
            isDevicePortrait -> config.portraitMap
            else -> config.landscapeMap
        }
        return map[action] ?: GestureBehavior.NONE
    }

    // ================================================================
    // 准心模式
    // ================================================================

    private fun toggleControlPause() {
        paused = !paused
        resetPointing()
        serviceStatus.value = if (paused) Status.PAUSED else Status.RUNNING
        Toast.makeText(this, if (paused) "面控已暂停" else "面控已继续", Toast.LENGTH_SHORT).show()
    }

    private fun toggleCrosshairMode() {
        FaceAccessibilityService.instance?.stopPendingActions()
        lastCursorFrameMs = 0L
        if (crosshairMode) {
            crosshairMode = false
            removeCrosshairOverlay()
            return
        }

        cursorX = clickX()
        cursorY = clickY()
        showCrosshairOverlay()
        crosshairMode = crosshairView != null
        pointerStatus.value = crosshairMode
        if (crosshairMode) {
            faceAnalyzer?.calibratePointerAtNextOpenFrame()
            crosshairView?.updateTarget(cursorX, cursorY)
            performHitTestOverlay()
        }
    }

    /**
     * 鼻尖位置回调（任意线程），换算为屏幕像素后更新光标。
     * dx/dy 是用户的头部运动方向，用当前显示尺寸限制光标范围。
     */
    private fun handleHeadDirection(dx: Float, dy: Float, frameMs: Long) {
        if (!crosshairMode) return
        if (!dx.isFinite() || !dy.isFinite()) return
        // 步长读配置（设置页可调），增量移动并夹在屏幕边距内，光标不越界
        val elapsed = if (lastCursorFrameMs == 0L) 33L else frameMs - lastCursorFrameMs
        lastCursorFrameMs = frameMs
        val step = cursorDistance(ConfigRepository.tuning.crosshairStepPx, elapsed)
        val margin = CROSSHAIR_MARGIN.coerceAtMost(minOf(screenWidth, screenHeight) / 2f)
        cursorX = (cursorX + dx * step).coerceIn(margin, screenWidth - margin)
        cursorY = (cursorY + dy * step).coerceIn(margin, screenHeight - margin)
        crosshairView?.updateTarget(cursorX, cursorY)
        selectedX = cursorX
        selectedY = cursorY

        // 节流命中检测：更新「识别到的按钮」高亮
        val now = SystemClock.uptimeMillis()
        if (now - lastHitTestTime >= HIT_TEST_INTERVAL_MS) {
            lastHitTestTime = now
            performHitTestOverlay()
        }
    }

    /**
     * 命中检测：在后台线程遍历无障碍节点树，结果回主线程更新高亮。
     * 遍历较重（视频页节点很多），绝不能在主线程执行，否则光标会卡住。
     */
    private fun performHitTestOverlay() {
        if (!crosshairMode || hitTestInProgress) return
        val service = FaceAccessibilityService.instance ?: return
        val x = cursorX
        val y = cursorY
        val overlay = crosshairView ?: return
        hitTestInProgress = true
        hitTestExecutor.execute {
            try {
                val result = service.hitTest(x, y)
                mainHandler.post {
                    if (crosshairView === overlay) {
                        overlay.updateHitTest(result.clickTarget, result.longClickTarget)
                    }
                }
            } finally {
                hitTestInProgress = false
            }
        }
    }

    private fun showCrosshairOverlay() {
        if (crosshairView != null) return
        val accessibility = FaceAccessibilityService.instance ?: return
        try {
            crosshairView = CursorOverlayView.createAndAttach(accessibility)
        } catch (e: Exception) {
            Log.e(TAG, "显示光标失败", e)
            Toast.makeText(this, "光标无法显示，请检查 FaceControl 无障碍服务", Toast.LENGTH_SHORT).show()
        }
    }

    private fun removeCrosshairOverlay() {
        pointerStatus.value = false
        val view = crosshairView ?: return
        crosshairView = null
        try {
            view.removeFromWindow()
        } catch (error: IllegalArgumentException) {
            Log.d(TAG, "无障碍服务已移除光标窗口", error)
        }
    }

    /** 当前点击/长按位置：用户选定过则用选定位置，否则用屏幕中心 */
    private fun clickX(): Float =
        if (selectedX > 0) selectedX else px(X_CENTER)

    private fun clickY(): Float =
        if (selectedY > 0) selectedY else py(Y_CENTER)

    // ================================================================
    // 手势行为派发（由配置映射表驱动，竖屏/横屏/准心共用）
    // ================================================================

    /**
     * 执行一个配置映射得到的行为。
     * 坐标来源：准心模式用光标位置；普通模式用「选定位置 / 屏幕中心」。
     */
    private fun dispatchBehavior(behavior: GestureBehavior, service: FaceAccessibilityService) {
        val inCrosshair = crosshairMode
        val x = if (inCrosshair) cursorX else clickX()
        val y = if (inCrosshair) cursorY else clickY()

        when (behavior) {
            GestureBehavior.NONE -> Unit
            GestureBehavior.SWIPE_UP -> service.performSwipeAction(
                px(X_CENTER), py(Y_BOTTOM), px(X_CENTER), py(Y_TOP)
            )
            GestureBehavior.SWIPE_DOWN -> service.performSwipeAction(
                px(X_CENTER), py(Y_TOP), px(X_CENTER), py(Y_BOTTOM)
            )
            GestureBehavior.SWIPE_LEFT -> service.performSwipeAction(
                px(X_RIGHT), py(Y_CENTER), px(X_LEFT), py(Y_CENTER)
            )
            GestureBehavior.SWIPE_RIGHT -> service.performSwipeAction(
                px(X_LEFT), py(Y_CENTER), px(X_RIGHT), py(Y_CENTER)
            )
            GestureBehavior.VIDEO_SWIPE_LEFT -> service.performSwipeAction(
                px(VIDEO_X_RIGHT), py(Y_CENTER), px(VIDEO_X_LEFT), py(Y_CENTER)
            )
            GestureBehavior.VIDEO_SWIPE_RIGHT -> service.performSwipeAction(
                px(VIDEO_X_LEFT), py(Y_CENTER), px(VIDEO_X_RIGHT), py(Y_CENTER)
            )
            GestureBehavior.CLICK -> service.performSmartClick(x, y)
            GestureBehavior.DOUBLE_CLICK -> service.performDoubleClick(x, y)
            GestureBehavior.DOUBLE_CLICK_CENTER -> service.performDoubleClick(px(X_CENTER), py(Y_CENTER))
            GestureBehavior.LONG_CLICK -> {
                if (!service.performSmartLongClick(x, y)) service.performTouchLongClick(x, y)
            }
            GestureBehavior.PRESS_START -> {
                if (!service.performSmartLongClick(x, y)) {
                    service.startContinuousPress(x, y)
                }
            }
            GestureBehavior.PRESS_END -> service.stopContinuousPress()
            GestureBehavior.TOGGLE_CROSSHAIR -> toggleCrosshairMode()
            GestureBehavior.TOGGLE_PAUSE -> toggleControlPause()
            GestureBehavior.BACK -> service.performGlobalAction(
                android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK
            )
        }
    }
}