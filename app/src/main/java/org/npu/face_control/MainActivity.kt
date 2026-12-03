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
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import org.npu.face_control.config.ConfigRepository
import org.npu.face_control.ui.HomeScreen
import org.npu.face_control.ui.SettingsScreen
import org.npu.face_control.ui.theme.FaceControlSettingsTheme
import org.npu.face_control.ui.theme.FaceControlTheme

class MainActivity : ComponentActivity() {
    private var hasCamera by mutableStateOf(false)
    private var setupMessage by mutableStateOf<Int?>(null)
    private var askedCamera = false
    private var startWhenConnected = false

    private val requestCamera = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        refreshCameraPermission()
        if (granted) startOrRequestAccess()
        else setupMessage = R.string.permission_camera_denied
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
            setupMessage = R.string.permission_accessibility_missing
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
            val config by ConfigRepository.configs.collectAsState()
            val context = LocalContext.current
            val configuration = LocalConfiguration.current
            val localized = remember(context, configuration, config.language) {
                config.language.localizedContext(context)
            }
            CompositionLocalProvider(
                LocalContext provides localized,
                LocalConfiguration provides localized.resources.configuration,
                LocalLayoutDirection provides LayoutDirection.Ltr
            ) {
                FaceControlTheme {
                    var showSettings by rememberSaveable { mutableStateOf(false) }
                    val darkTheme = isSystemInDarkTheme()
                    LaunchedEffect(showSettings, darkTheme) {
                        WindowCompat.getInsetsController(window, window.decorView).apply {
                            isAppearanceLightStatusBars = showSettings || !darkTheme
                            isAppearanceLightNavigationBars = showSettings || !darkTheme
                        }
                    }
                    val status by FaceControlForegroundService.status.collectAsState()
                    val connected by FaceAccessibilityService.connected.collectAsState()
                    val pointerVisible by FaceControlForegroundService.pointerVisible.collectAsState()
                    BackHandler(enabled = showSettings) { showSettings = false }
                    AnimatedContent(
                        targetState = showSettings,
                        modifier = Modifier.fillMaxSize(),
                        transitionSpec = {
                            val direction = if (targetState) 1 else -1
                            (fadeIn(tween(190)) + slideInHorizontally(tween(225)) { direction * it / 14 })
                                .togetherWith(fadeOut(tween(145)))
                        },
                        label = "screen navigation"
                    ) { settings ->
                        if (settings) {
                            FaceControlSettingsTheme {
                                SettingsScreen(config = config, onBack = { showSettings = false })
                            }
                        } else {
                            HomeScreen(
                                status = status,
                                hasCamera = hasCamera,
                                hasAccessibility = connected,
                                message = setupMessage,
                                onPrimaryAction = ::handlePrimaryAction,
                                pointerVisible = pointerVisible,
                                usesCustomMapping = config.customModeEnabled,
                                onPointerToggle = ::handleSecondaryAction,
                                onSettings = { showSettings = true }
                            )
                        }
                    }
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

    override fun onPause() {
        GestureRecording.stop()
        super.onPause()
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
            setupMessage = R.string.home_start_error
        }
    }
}
