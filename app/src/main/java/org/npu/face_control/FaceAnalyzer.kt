package org.npu.face_control

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.SystemClock
import android.util.Log
import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.components.containers.NormalizedLandmark
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarker
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarkerResult
import org.npu.face_control.config.ConfigRepository
import org.npu.face_control.config.RuntimeTuning
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 人脸动作识别引擎 — 核心算法模块
 *
 * 检测动作：
 *   LONG_BLINK    → 主动长闭眼（时长可配，默认 >= 800ms，光标模式下睁眼时确认）
 *   DOUBLE_BLINK  → 双眨眼
 *   HEAD_DOWN     → 低头
 *   LOOK_UP       → 抬头
 *   SHAKE_LEFT    → 向左扭头
 *   SHAKE_RIGHT   → 向右扭头
 *   MOUTH_OPEN    → 张嘴
 *   MOUTH_CLOSE   → 闭嘴
 */
class FaceAnalyzer(
    context: Context,
    private val onActionDetected: (FaceAction) -> Unit,
    private val onHeadDirection: ((Float, Float) -> Unit)? = null,
    private val onFaceLost: () -> Unit,
    private val isActionMapped: (FaceAction) -> Boolean,
    private val useHeadSequences: () -> Boolean,
    private val confirmLongBlinkOnReopen: () -> Boolean,
    private val onInitFailed: ((Throwable) -> Unit)? = null
) : ImageAnalysis.Analyzer {

    companion object {
        private const val TAG = "FaceAnalyzer"

        // 短眨眼（生理性）时长上限：低于此值才计为双眨眼候选
        private const val SHORT_BLINK_MAX_MS = 300L
        // 双眨眼两段间隔窗口（放宽以提高灵敏度）
        private const val BLINK_DISABLE_DURATION_MS = 1000L
        private const val FACE_LOST_TIMEOUT_MS = 650L
        // Re-estimate the open-eye baseline after a rotation or tracking loss.
        private const val BASELINE_CALIBRATION_MS = 450L
    }

    private var faceLandmarker: FaceLandmarker? = null

    // 眨眼状态
    private var isEyesClosed = false
    private var eyesClosedStartTime = 0L
    private var longBlinkFired = false
    private var waitForReopen = false
    private var lastPhysioBlinkTimestamp = 0L
    private var frameCount = 0L

    private var blinkSuppressedUntil = 0L

    // 自适应 EAR 基线
    private var earBaseline = RuntimeTuning.REFERENCE_EAR  // 默认睁眼 EAR 典型值，会动态更新
    private var eyeCalibrationStartedAt = -1L
    private var calibrationPeakEar = 0f

    // 其他动作
    private val horizontalSequence = HeadGestureSequence()
    private val verticalSequence = HeadGestureSequence()
    private var usedHeadSequences = false
    private var lastAction: FaceAction? = null
    private var horizontalAction: FaceAction? = null
    private var verticalAction: FaceAction? = null
    private var isMouthOpened = false
    private var lastFaceDetectedTime = 0L

    @Volatile private var isReleased = false
    private val resetRequested = AtomicBoolean(false)
    private val pointerCalibrationRequested = AtomicBoolean(false)
    private var horizontalCenter: Float? = null
    private var verticalCenter: Float? = null
    private var neutralHorizontal: Float? = null
    private var neutralVertical: Float? = null

    fun resetAfterRotation() { resetRequested.set(true) }
    fun calibratePointerAtNextOpenFrame() { pointerCalibrationRequested.set(true) }

    init {
        try {
            val baseOptions = BaseOptions.builder().setModelAssetPath("face_landmarker.task").build()
            val options = FaceLandmarker.FaceLandmarkerOptions.builder()
                .setBaseOptions(baseOptions)
                .setRunningMode(RunningMode.LIVE_STREAM)
                .setResultListener { result, _ -> processResult(result) }
                .build()
            faceLandmarker = FaceLandmarker.createFromOptions(context, options)
            Log.i(TAG, "FaceLandmarker 初始化成功")
        } catch (e: Throwable) {
            Log.e(TAG, "FaceLandmarker 初始化失败", e)
            faceLandmarker = null
            onInitFailed?.invoke(e)
        }
    }

    @OptIn(ExperimentalGetImage::class)
    override fun analyze(image: ImageProxy) {
        val landmarker = faceLandmarker
        if (isReleased || landmarker == null) { image.close(); return }
        try {
            val originalBitmap = image.toBitmap()
            val rotatedBitmap = if (image.imageInfo.rotationDegrees != 0) {
                val matrix = Matrix().apply { postRotate(image.imageInfo.rotationDegrees.toFloat()) }
                Bitmap.createBitmap(originalBitmap, 0, 0, originalBitmap.width, originalBitmap.height, matrix, true)
            } else originalBitmap
            val mpImage = BitmapImageBuilder(rotatedBitmap).build()
            val timestampMs = image.imageInfo.timestamp / 1_000_000
            landmarker.detectAsync(mpImage, timestampMs)
        } catch (e: Throwable) {
            Log.e(TAG, "analyze frame failed", e)
        } finally { image.close() }
    }

    private fun processResult(result: FaceLandmarkerResult) {
        if (isReleased) return
        if (resetRequested.getAndSet(false)) {
            resetAllStates()
            earBaseline = RuntimeTuning.REFERENCE_EAR
        }
        val landmarksList = result.faceLandmarks()
        val now = SystemClock.uptimeMillis()
        if (landmarksList.isNullOrEmpty()) {
            if (lastFaceDetectedTime != 0L && now - lastFaceDetectedTime > FACE_LOST_TIMEOUT_MS) {
                resetAllStates()
                LiveMetrics.update(FaceMetrics())
                lastFaceDetectedTime = 0L
                onFaceLost()
            }
            return
        }
        lastFaceDetectedTime = now
        val landmarks = landmarksList[0]
        val th = ConfigRepository.tuning

        // --- 眨眼检测 ---
        val leftEar = calculateEAR(landmarks, 362, 385, 387, 263, 373, 380)
        val rightEar = calculateEAR(landmarks, 33, 160, 158, 133, 153, 144)
        val avgEar = (leftEar + rightEar) / 2f

        frameCount++
        if (eyeCalibrationStartedAt < 0L) eyeCalibrationStartedAt = now
        val calibratingEyes = now - eyeCalibrationStartedAt < BASELINE_CALIBRATION_MS
        if (calibratingEyes) {
            calibrationPeakEar = maxOf(calibrationPeakEar, avgEar)
            earBaseline = calibrationPeakEar.coerceAtLeast(0.12f)
        } else if (!isEyesClosed && avgEar >= th.eyeThresholdFor(earBaseline)) {
            earBaseline += (avgEar - earBaseline) * 0.02f
        }
        val earCloseThreshold = th.eyeThresholdFor(earBaseline)
        if (!calibratingEyes) handleBlink(avgEar < earCloseThreshold)
        if (pointerCalibrationRequested.getAndSet(false)) {
            horizontalCenter = null
            verticalCenter = null
        }

        if (frameCount % 60L == 0L) {
            Log.d(TAG, "帧${frameCount}: EAR=$avgEar 基线=$earBaseline 闭眼阈值=$earCloseThreshold 闭眼=${avgEar < earCloseThreshold}")
        }

        // --- 偏头方向（供准心模式光标移动，输出 -1/0/+1 方向向量）---
        val nose = landmarks[1]
        val rightFaceEdge = landmarks[234]
        val leftFaceEdge = landmarks[454]
        val forehead = landmarks[10]
        val chin = landmarks[152]

        val useSequences = useHeadSequences()
        if (useSequences != usedHeadSequences) {
            horizontalSequence.reset()
            verticalSequence.reset()
            usedHeadSequences = useSequences
        }
        var horizontal: Float? = null
        var vertical: Float? = null
        var mouthRatio: Float? = null
        var headDx = 0f  // +1 右, -1 左
        var headDy = 0f  // +1 下, -1 上

        // 摇头（横向）：基础手势用 th 阈值（不变），准心方向用更小的阈值
        val faceWidth = leftFaceEdge.x() - rightFaceEdge.x()
        if (faceWidth > 0) {
            val ratio = (nose.x() - rightFaceEdge.x()) / faceWidth
            val center = neutralHeadCenter(ratio, neutralHorizontal, calibratingEyes)
            neutralHorizontal = center
            val centeredRatio = ratio - center + .5f
            horizontal = centeredRatio
            val next = when {
                calibratingEyes -> null
                centeredRatio > th.shakeLeftRatio -> FaceAction.SHAKE_LEFT
                centeredRatio < th.shakeRightRatio -> FaceAction.SHAKE_RIGHT
                else -> null
            }
            if (useSequences) {
                horizontalSequence.update(
                    when (next) {
                        FaceAction.SHAKE_LEFT -> -1
                        FaceAction.SHAKE_RIGHT -> 1
                        else -> 0
                    },
                    now,
                    th.sequenceConfirmMs,
                    onSingle = { dispatchNonBlinkAction(if (it < 0) FaceAction.SHAKE_LEFT else FaceAction.SHAKE_RIGHT) },
                    onSequence = { dispatchNonBlinkAction(FaceAction.SHAKE_TWICE) }
                )
            } else if (next != null && horizontalAction == null) dispatchNonBlinkAction(next)
            horizontalAction = next

            if (!isEyesClosed && !calibratingEyes) {
                val pointerCenter = horizontalCenter ?: ratio.coerceIn(.25f, .75f).also { horizontalCenter = it }
                headDx = -pointerDirection(ratio, pointerCenter, th.crosshairShakeRightRatio, th.crosshairShakeLeftRatio)
            }
        }

        // 低头/抬头（纵向）：基础手势用 th 阈值（不变），准心方向用更小的阈值
        val faceHeight = dist(forehead, chin)
        if (faceHeight > 0) {
            val nodRatio = (nose.y() - forehead.y()) / faceHeight
            val center = neutralHeadCenter(nodRatio, neutralVertical, calibratingEyes)
            neutralVertical = center
            val centeredRatio = nodRatio - center + .5f
            vertical = centeredRatio
            val next = when {
                calibratingEyes -> null
                centeredRatio > th.nodRatio -> FaceAction.HEAD_DOWN
                centeredRatio < th.lookUpRatio -> FaceAction.LOOK_UP
                else -> null
            }
            if (useSequences) {
                verticalSequence.update(
                    when (next) {
                        FaceAction.LOOK_UP -> -1
                        FaceAction.HEAD_DOWN -> 1
                        else -> 0
                    },
                    now,
                    th.sequenceConfirmMs,
                    onSingle = { dispatchNonBlinkAction(if (it < 0) FaceAction.LOOK_UP else FaceAction.HEAD_DOWN) },
                    onSequence = { dispatchNonBlinkAction(FaceAction.NOD_TWICE) }
                )
            } else if (next != null && verticalAction == null) dispatchNonBlinkAction(next)
            verticalAction = next

            if (!isEyesClosed && !calibratingEyes) {
                val pointerCenter = verticalCenter ?: nodRatio.coerceIn(.25f, .75f).also { verticalCenter = it }
                headDy = pointerDirection(nodRatio, pointerCenter, th.crosshairLookUpRatio, th.crosshairNodRatio)
            }
        }

        onHeadDirection?.invoke(headDx, headDy)

        // --- 张嘴 ---
        val upperLip = landmarks[13]; val lowerLip = landmarks[14]
        val leftMouth = landmarks[78]; val rightMouth = landmarks[308]
        val mouthHeight = dist(upperLip, lowerLip)
        val mouthWidth = dist(leftMouth, rightMouth)
        if (mouthWidth > 0) {
            val mar = mouthHeight / mouthWidth
            mouthRatio = mar
            if (!calibratingEyes && mar > th.mouthOpenMar) {
                if (!isMouthOpened) { isMouthOpened = true; dispatchNonBlinkAction(FaceAction.MOUTH_OPEN) }
            } else {
                if (isMouthOpened) { isMouthOpened = false; dispatchNonBlinkAction(FaceAction.MOUTH_CLOSE) }
            }
        }
        if (!isReleased) LiveMetrics.update(FaceMetrics(
            tracking = true,
            ear = avgEar * RuntimeTuning.REFERENCE_EAR / earBaseline.coerceAtLeast(0.05f),
            eyeThreshold = th.blinkEarThreshold,
            horizontal = horizontal, vertical = vertical, mar = mouthRatio, lastAction = lastAction
        ))
    }

    // ============================================================
    // 眨眼状态机：光标模式在睁眼时确认长闭眼。
    // ============================================================
    private fun handleBlink(eyesClosedNow: Boolean) {
        val now = SystemClock.uptimeMillis()

        val isBlinkControlEnabled = now >= blinkSuppressedUntil
        if (eyesClosedNow) {
            if (!isEyesClosed) {
                isEyesClosed = true
                eyesClosedStartTime = now
                longBlinkFired = false
                waitForReopen = confirmLongBlinkOnReopen()
                Log.d(TAG, "→ 闭眼开始")
            }
            // 闭眼持续中：检查是否达到长闭眼阈值
            if (!longBlinkFired && isBlinkControlEnabled) {
                val duration = now - eyesClosedStartTime
                if (longBlinkIsReady(duration, ConfigRepository.tuning.longBlinkMinMs, waitForReopen, eyesClosed = true)) {
                    longBlinkFired = true
                    Log.i(TAG, "✓ 触发 LONG_BLINK (闭眼${duration}ms)")
                    emit(FaceAction.LONG_BLINK)
                }
            }
        } else {
            if (isEyesClosed) {
                val duration = now - eyesClosedStartTime
                isEyesClosed = false
                Log.d(TAG, "← 睁眼 (持续${duration}ms)")
                if (!isBlinkControlEnabled || longBlinkFired) {
                    lastPhysioBlinkTimestamp = 0L
                } else if (
                    waitForReopen && confirmLongBlinkOnReopen() &&
                    longBlinkIsReady(duration, ConfigRepository.tuning.longBlinkMinMs, true, eyesClosed = false)
                ) {
                    lastPhysioBlinkTimestamp = 0L
                    emit(FaceAction.LONG_BLINK)
                } else if (duration < SHORT_BLINK_MAX_MS) {
                    checkDoubleBlink(now)
                } else {
                    // 中等时长眨眼（介于短眨眼与长闭眼之间），重置计数避免误判
                    lastPhysioBlinkTimestamp = 0L
                }
            }
        }
    }

    private fun checkDoubleBlink(now: Long) {
        val interval = now - lastPhysioBlinkTimestamp
        val tuning = ConfigRepository.tuning
        if (lastPhysioBlinkTimestamp != 0L &&
            interval in tuning.doubleBlinkMinIntervalMs..tuning.doubleBlinkMaxIntervalMs
        ) {
            emit(FaceAction.DOUBLE_BLINK)
            lastPhysioBlinkTimestamp = 0L
        } else {
            lastPhysioBlinkTimestamp = now
        }
    }

    private fun emit(action: FaceAction) {
        lastAction = action
        onActionDetected(action)
    }

    private fun dispatchNonBlinkAction(action: FaceAction) {
        if (!isActionMapped(action)) return
        emit(action)
        blinkSuppressedUntil = SystemClock.uptimeMillis() + BLINK_DISABLE_DURATION_MS
        isEyesClosed = false
        longBlinkFired = false
        lastPhysioBlinkTimestamp = 0L
    }

    private fun resetAllStates() {
        isEyesClosed = false
        longBlinkFired = false
        waitForReopen = false
        isMouthOpened = false
        horizontalAction = null
        verticalAction = null
        horizontalCenter = null
        verticalCenter = null
        neutralHorizontal = null
        neutralVertical = null
        horizontalSequence.reset()
        verticalSequence.reset()
        lastAction = null
        blinkSuppressedUntil = 0L
        lastPhysioBlinkTimestamp = 0L
        eyeCalibrationStartedAt = -1L
        calibrationPeakEar = 0f
    }

    private fun neutralHeadCenter(ratio: Float, previous: Float?, calibrating: Boolean): Float {
        if (previous == null) return ratio.coerceIn(.25f, .75f)
        if (!calibrating) return previous
        return (previous + (ratio - previous) * .10f).coerceIn(.25f, .75f)
    }

    private fun calculateEAR(l: List<NormalizedLandmark>, p1: Int, p2: Int, p3: Int, p4: Int, p5: Int, p6: Int): Float =
        FaceMath.calculateEAR(
            l[p1].x(), l[p1].y(), l[p2].x(), l[p2].y(), l[p3].x(), l[p3].y(),
            l[p4].x(), l[p4].y(), l[p5].x(), l[p5].y(), l[p6].x(), l[p6].y()
        )

    private fun dist(a: NormalizedLandmark, b: NormalizedLandmark): Float =
        FaceMath.dist(a.x(), a.y(), b.x(), b.y())

    fun close() {
        isReleased = true
        try { faceLandmarker?.close() } catch (e: Throwable) { Log.e(TAG, "关闭失败", e) }
        faceLandmarker = null
    }

    enum class FaceAction {
        DOUBLE_BLINK, LONG_BLINK, HEAD_DOWN, LOOK_UP,
        SHAKE_LEFT, SHAKE_RIGHT, MOUTH_OPEN, MOUTH_CLOSE, BLINK, SHAKE_TWICE, NOD_TWICE
    }
}
