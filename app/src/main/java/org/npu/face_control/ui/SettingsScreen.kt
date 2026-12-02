package org.npu.face_control.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Surface
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.npu.face_control.FaceAnalyzer.FaceAction
import org.npu.face_control.FaceControlForegroundService
import org.npu.face_control.LiveMetrics
import org.npu.face_control.config.ConfigRepository
import org.npu.face_control.config.GestureBehavior
import org.npu.face_control.config.RuntimeTuning
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** 设置页可配置的动作（BLINK 不派发，不展示） */
private val ACTION_KEYS = listOf(
    FaceAction.DOUBLE_BLINK,
    FaceAction.LONG_BLINK,
    FaceAction.HEAD_DOWN,
    FaceAction.LOOK_UP,
    FaceAction.SHAKE_LEFT,
    FaceAction.SHAKE_RIGHT,
    FaceAction.MOUTH_OPEN,
    FaceAction.MOUTH_CLOSE
)

private fun actionLabel(action: FaceAction): String = when (action) {
    FaceAction.DOUBLE_BLINK -> "双眨眼"
    FaceAction.LONG_BLINK -> "长闭眼"
    FaceAction.HEAD_DOWN -> "低头"
    FaceAction.LOOK_UP -> "抬头"
    FaceAction.SHAKE_LEFT -> "向左扭头"
    FaceAction.SHAKE_RIGHT -> "向右扭头"
    FaceAction.MOUTH_OPEN -> "张嘴"
    FaceAction.MOUTH_CLOSE -> "闭嘴"
    FaceAction.BLINK -> "眨眼"
    FaceAction.SHAKE_TWICE -> "连续摇头"
    FaceAction.NOD_TWICE -> "连续上下摆头"
}

/**
 * 手势自定义设置页：自定义模式开关、竖屏/横屏/光标模式三套映射、按动作的灵敏度、恢复默认。
 * 改动即时写入 [ConfigRepository]，运行中的服务下一帧/下一动作即生效。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    BackHandler(onBack = onBack)

    var config by remember { mutableStateOf(ConfigRepository.stored()) }
    var page by rememberSaveable { mutableIntStateOf(0) }
    var mode by rememberSaveable { mutableIntStateOf(0) }
    var confirmReset by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("手势设置", fontWeight = FontWeight.SemiBold) },
                navigationIcon = { TextButton(onClick = onBack) { Text("返回") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { padding ->
        Surface(Modifier.fillMaxSize().padding(padding), color = MaterialTheme.colorScheme.background) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                Column(Modifier.widthIn(max = 560.dp).fillMaxWidth()) {
                    TabRow(selectedTabIndex = page, containerColor = MaterialTheme.colorScheme.background) {
                        listOf("手势映射", "灵敏度", "实时诊断").forEachIndexed { index, label ->
                            Tab(selected = page == index, onClick = { page = index }, text = { Text(label) })
                        }
                    }
                    androidx.compose.runtime.key(page) {
                        Column(
                            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (page == 0) {
                                SettingSwitch(
                                    "自定义手势",
                                    "为竖屏、横屏和光标模式指定操作。",
                                    config.customModeEnabled
                                ) { enabled ->
                                    config = config.copy(customModeEnabled = enabled)
                                    ConfigRepository.save(config)
                                }
                                SettingSwitch(
                                    "复合头势",
                                    "把连续左右摆头、连续上下摆头分别绑定到操作。开启后，单次头势会等待序列确认。",
                                    config.compoundGesturesEnabled
                                ) { enabled ->
                                    config = config.copy(compoundGesturesEnabled = enabled)
                                    ConfigRepository.save(config)
                                }
                                if (config.compoundGesturesEnabled) {
                                    ActionMappingRow(
                                        label = "连续左右摆头",
                                        enabled = true,
                                        selected = config.horizontalCompound,
                                        options = GestureBehavior.COMPOUND_OPTIONS
                                    ) {
                                        config = config.copy(horizontalCompound = it)
                                        ConfigRepository.save(config)
                                    }
                                    ActionMappingRow(
                                        label = "连续上下摆头",
                                        enabled = true,
                                        selected = config.verticalCompound,
                                        options = GestureBehavior.COMPOUND_OPTIONS
                                    ) {
                                        config = config.copy(verticalCompound = it)
                                        ConfigRepository.save(config)
                                    }
                                }
                                TabRow(selectedTabIndex = mode, containerColor = MaterialTheme.colorScheme.background) {
                                    listOf("竖屏", "横屏", "光标模式").forEachIndexed { index, label ->
                                        Tab(selected = mode == index, onClick = { mode = index }, text = { Text(label) })
                                    }
                                }
                                val active = ConfigRepository.effective()
                                val currentMap = when (mode) {
                                    0 -> active.portraitMap
                                    1 -> active.landscapeMap
                                    else -> active.crosshairMap
                                }
                                ACTION_KEYS.forEach { action ->
                                    ActionMappingRow(
                                        label = actionLabel(action),
                                        enabled = config.customModeEnabled,
                                        selected = currentMap[action] ?: GestureBehavior.NONE
                                    ) { behavior ->
                                        val updated = currentMap + (action to behavior)
                                        config = when (mode) {
                                            0 -> config.copy(portraitMap = updated)
                                            1 -> config.copy(landscapeMap = updated)
                                            else -> config.copy(crosshairMap = updated)
                                        }
                                        ConfigRepository.save(config)
                                    }
                                }
                            } else if (page == 1) {
                                SettingSwitch(
                                    "自定义灵敏度",
                                    "可单独开启，继续使用默认手势映射。",
                                    config.customSensitivityEnabled
                                ) { enabled ->
                                    config = config.copy(customSensitivityEnabled = enabled)
                                    ConfigRepository.save(config)
                                }
                                if (config.customSensitivityEnabled) {
                                    Text(
                                        "左右、上下阈值之间的区域为静止区。松开滑块后生效，可到实时诊断查看读数。",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    SensitivityControls(
                                        settings = config.sensitivity,
                                        onChange = { config = config.copy(sensitivity = it) },
                                        onChangeFinished = { ConfigRepository.save(config) }
                                    )
                                }
                            } else {
                                LiveDiagnostics()
                            }
                            if (page != 2) OutlinedButton(onClick = { confirmReset = true }, modifier = Modifier.fillMaxWidth()) {
                                Text("恢复全部默认设置")
                            }
                        }
                    }
                }
            }
        }
    }
    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("恢复默认设置？") },
            text = { Text("手势映射、灵敏度和复合头势将恢复到初始值。") },
            confirmButton = {
                TextButton(onClick = {
                    ConfigRepository.resetToDefault()
                    config = ConfigRepository.stored()
                    confirmReset = false
                }) { Text("恢复默认") }
            },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("取消") } }
        )
    }
}

@Composable
private fun LiveDiagnostics() {
    val status by FaceControlForegroundService.status.collectAsState()
    val metrics by LiveMetrics.values.collectAsState()
    val active = status == FaceControlForegroundService.Status.RUNNING ||
        status == FaceControlForegroundService.Status.PAUSED
    val tracking = active && metrics.tracking
    val tuning = ConfigRepository.tuning
    Text(
        when {
            !active -> "在首页启动面控后，返回这里查看检测数据。"
            tracking -> "已检测到人脸"
            else -> "等待人脸进入前置相机画面"
        },
        style = MaterialTheme.typography.titleMedium
    )
    if (tracking) {
        fun ratio(value: Float?) = value?.takeIf { it.isFinite() }?.let { "%.3f".format(it) } ?: "—"
        Text("眼睛开合比  ${ratio(metrics.ear)}")
        Text("闭眼阈值  ${ratio(metrics.eyeThreshold)}")
        Text("头部水平比例  ${ratio(metrics.horizontal)} · 阈值 ${ratio(tuning.shakeRightRatio)}–${ratio(tuning.shakeLeftRatio)}")
        Text("头部垂直比例  ${ratio(metrics.vertical)} · 阈值 ${ratio(tuning.lookUpRatio)}–${ratio(tuning.nodRatio)}")
        Text("嘴部开合比  ${ratio(metrics.mar)} · 阈值 ${ratio(tuning.mouthOpenMar)}")
        Text("最近识别  ${metrics.lastAction?.let(::actionLabel) ?: "—"}")
    }
}

@Composable
private fun SettingSwitch(title: String, detail: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
        )
    ) {
        Row(
            Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(detail, style = MaterialTheme.typography.bodySmall)
            }
            Switch(checked = checked, onCheckedChange = onChange)
        }
    }
}

@Composable
private fun ActionMappingRow(
    label: String,
    enabled: Boolean,
    selected: GestureBehavior,
    options: List<GestureBehavior> = GestureBehavior.ALL,
    onSelected: (GestureBehavior) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, modifier = Modifier.weight(1f))
        BehaviorDropdown(selected, enabled, options, onSelected)
    }
}

@Composable
private fun BehaviorDropdown(
    selected: GestureBehavior,
    enabled: Boolean,
    options: List<GestureBehavior>,
    onSelected: (GestureBehavior) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { expanded = true }, enabled = enabled) {
            Text(selected.label)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { behavior ->
                DropdownMenuItem(
                    text = { Text(behavior.label) },
                    onClick = {
                        onSelected(behavior)
                        expanded = false
                    }
                )
            }
        }
    }
}

private data class SensitivityParam(
    val title: String,
    val value: Float,
    val range: ClosedFloatingPointRange<Float>,
    val unit: String = "",
    val update: (Float) -> RuntimeTuning
)

@Composable
private fun SensitivityControls(
    settings: RuntimeTuning,
    onChange: (RuntimeTuning) -> Unit,
    onChangeFinished: () -> Unit
) {
    val t = settings
    val groups = listOf(
        "眨眼" to listOf(
            SensitivityParam("闭眼 EAR 阈值", t.blinkEarThreshold, 0.05f..0.35f) { t.copy(blinkEarThreshold = it) },
            SensitivityParam("长闭眼时长", t.longBlinkMinMs.toFloat(), 300f..4000f, "ms") {
                t.copy(longBlinkMinMs = it.roundToLong())
            },
            SensitivityParam("双眨眼最小间隔", t.doubleBlinkMinIntervalMs.toFloat(), 50f..299f, "ms") {
                t.copy(doubleBlinkMinIntervalMs = it.roundToLong())
            },
            SensitivityParam("双眨眼最大间隔", t.doubleBlinkMaxIntervalMs.toFloat(), 300f..1500f, "ms") {
                t.copy(doubleBlinkMaxIntervalMs = it.roundToLong())
            }
        ),
        "头动和张嘴" to listOf(
            SensitivityParam("左扭头阈值", t.shakeLeftRatio, 0.51f..1f) { t.copy(shakeLeftRatio = it) },
            SensitivityParam("右扭头阈值", t.shakeRightRatio, 0f..0.49f) { t.copy(shakeRightRatio = it) },
            SensitivityParam("低头阈值", t.nodRatio, 0.51f..1f) { t.copy(nodRatio = it) },
            SensitivityParam("抬头阈值", t.lookUpRatio, 0f..0.49f) { t.copy(lookUpRatio = it) },
            SensitivityParam("张嘴阈值", t.mouthOpenMar, 0.10f..0.90f) { t.copy(mouthOpenMar = it) }
        ),
        "光标移动" to listOf(
            SensitivityParam("左移阈值", t.crosshairShakeLeftRatio, 0.51f..1f) { t.copy(crosshairShakeLeftRatio = it) },
            SensitivityParam("右移阈值", t.crosshairShakeRightRatio, 0f..0.49f) { t.copy(crosshairShakeRightRatio = it) },
            SensitivityParam("下移阈值", t.crosshairNodRatio, 0.51f..1f) { t.copy(crosshairNodRatio = it) },
            SensitivityParam("上移阈值", t.crosshairLookUpRatio, 0f..0.49f) { t.copy(crosshairLookUpRatio = it) },
            SensitivityParam("光标速度", t.crosshairStepPx, 4f..40f, "px") { t.copy(crosshairStepPx = it) }
        ),
        "复合头势" to listOf(
            SensitivityParam("确认延迟", t.sequenceConfirmMs.toFloat(), 300f..1500f, "ms") {
                t.copy(sequenceConfirmMs = it.roundToLong())
            }
        )
    )
    groups.forEach { (group, params) ->
        Text(group, style = MaterialTheme.typography.titleMedium)
        params.forEach { param ->
            val valueText = if (param.unit.isEmpty()) "%.3f".format(param.value)
                else "${param.value.roundToInt()} ${param.unit}"
            SensitivitySliderRow(
                title = param.title,
                value = param.value,
                valueRange = param.range,
                valueText = valueText,
                onValueChange = { onChange(param.update(it)) },
                onValueChangeFinished = onChangeFinished
            )
        }
    }
}

@Composable
private fun SensitivitySliderRow(
    title: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    valueText: String,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(title, fontSize = 14.sp)
            Text(valueText, fontSize = 14.sp, color = MaterialTheme.colorScheme.primary)
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            onValueChangeFinished = onValueChangeFinished
        )
    }
}
