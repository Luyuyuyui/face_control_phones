package org.npu.face_control

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import org.npu.face_control.config.ConfigRepository
import org.npu.face_control.ui.HomeScreen
import org.npu.face_control.ui.SettingsScreen
import org.npu.face_control.ui.theme.FaceControlTheme

class MainActivity : ComponentActivity() {
    private var hasCamera by mutableStateOf(false)
    private var setupMessage by mutableStateOf<String?>(null)
    private var askedCamera = false
    private var startWhenConnected = false

    private val requestCamera = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        refreshCameraPermission()
        if (granted) startOrRequestAccess()
        else setupMessage = "需要允许使用前置相机，才能识别面部动作。"
    }

    private val openAccessibility = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        val expected = ComponentName(this, FaceAccessibilityService::class.java)
        val manager = getSystemService(AccessibilityManager::class.java)
        startWhenConnected = FaceAccessibilityService.connected.value ||
            manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK).any {
                val service = it.resolveInfo.serviceInfo
                ComponentName(service.packageName, service.name) == expected
            }
        if (!startWhenConnected) {
            setupMessage = "请在无障碍设置中找到并开启 FaceControl。"
        } else if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            startAfterSetup()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        ConfigRepository.init(applicationContext)
        askedCamera = savedInstanceState?.getBoolean("askedCamera") ?: false
        startWhenConnected = savedInstanceState?.getBoolean("startWhenConnected") ?: false
        lifecycleScope.launch {
            FaceAccessibilityService.connected.collect {
                if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) startAfterSetup()
            }
        }
        setContent {
            FaceControlTheme {
                var showSettings by rememberSaveable { mutableStateOf(false) }
                val status by FaceControlForegroundService.status.collectAsState()
                val connected by FaceAccessibilityService.connected.collectAsState()
                val pointerVisible by FaceControlForegroundService.pointerVisible.collectAsState()
                if (showSettings) {
                    SettingsScreen(onBack = { showSettings = false })
                } else {
                    HomeScreen(
                        status = status,
                        hasCamera = hasCamera,
                        hasAccessibility = connected,
                        message = setupMessage,
                        onPrimaryAction = ::handlePrimaryAction,
                        pointerVisible = pointerVisible,
                        usesCustomMapping = ConfigRepository.effective().customModeEnabled,
                        onPointerToggle = ::handleSecondaryAction,
                        onSettings = { showSettings = true }
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshCameraPermission()
    }

    override fun onPostResume() {
        super.onPostResume()
        startAfterSetup()
    }

    private fun startAfterSetup() {
        if (!startWhenConnected || !FaceAccessibilityService.connected.value) return
        startWhenConnected = false
        startFaceControl()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("askedCamera", askedCamera)
        outState.putBoolean("startWhenConnected", startWhenConnected)
        super.onSaveInstanceState(outState)
    }

    private fun refreshCameraPermission() {
        hasCamera = checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    }

    private fun handlePrimaryAction() {
        setupMessage = null
        val intent = Intent(this, FaceControlForegroundService::class.java)
        when (FaceControlForegroundService.status.value) {
            FaceControlForegroundService.Status.RUNNING, FaceControlForegroundService.Status.STARTING,
            FaceControlForegroundService.Status.PAUSED ->
                stopService(intent)
            else -> startOrRequestAccess()
        }
    }

    private fun handleSecondaryAction() {
        val action = when (FaceControlForegroundService.status.value) {
            FaceControlForegroundService.Status.RUNNING -> FaceControlForegroundService.ACTION_TOGGLE_POINTER
            FaceControlForegroundService.Status.PAUSED -> FaceControlForegroundService.ACTION_RESUME_CONTROL
            else -> return
        }
        startService(Intent(this, FaceControlForegroundService::class.java).setAction(action))
    }

    private fun startOrRequestAccess() {
        refreshCameraPermission()
        when {
            !hasCamera -> {
                if (askedCamera && !shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)) {
                    startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
                } else {
                    askedCamera = true
                    requestCamera.launch(Manifest.permission.CAMERA)
                }
            }
            !FaceAccessibilityService.connected.value -> {
                openAccessibility.launch(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
            else -> startFaceControl()
        }
    }

    private fun startFaceControl() {
        if (!hasCamera || !FaceAccessibilityService.connected.value ||
            FaceControlForegroundService.status.value == FaceControlForegroundService.Status.RUNNING ||
            FaceControlForegroundService.status.value == FaceControlForegroundService.Status.STARTING ||
            FaceControlForegroundService.status.value == FaceControlForegroundService.Status.PAUSED
        ) return

        setupMessage = null
        try {
            startForegroundService(Intent(this, FaceControlForegroundService::class.java))
        } catch (error: RuntimeException) {
            setupMessage = "暂时无法启动面控，请保持本页打开并重试。"
        }
    }
}
