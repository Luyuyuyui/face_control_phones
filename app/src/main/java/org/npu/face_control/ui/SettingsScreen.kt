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
import org.npu.face_control.config.SensitivitySettings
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
 * 手势自定义设置页：自定义模式开关、竖屏/横屏/准心三套映射、按动作的灵敏度、恢复默认。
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
                                    "为竖屏、横屏和准心指定操作。",
                                    config.customModeEnabled
                                ) { enabled ->
                                    config = config.copy(customModeEnabled = enabled)
                                    ConfigRepository.save(config)
                                }
                                SettingSwitch(
                                    "复合头势",
                                    "连续左右摆头返回，连续上下摆头暂停或恢复。开启后，单次头势会等待序列确认。",
                                    config.compoundGesturesEnabled
                                ) { enabled ->
                                    config = config.copy(compoundGesturesEnabled = enabled)
                                    ConfigRepository.save(config)
                                }
                                TabRow(selectedTabIndex = mode, containerColor = MaterialTheme.colorScheme.background) {
                                    listOf("竖屏", "横屏", "准心").forEachIndexed { index, label ->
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
                                        "动作容易误触时，调低对应灵敏度。张嘴所需幅度调高后，需要张得更大。",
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
        Text("头部水平比例  ${ratio(metrics.horizontal)}")
        Text("头部垂直比例  ${ratio(metrics.vertical)}")
        Text("嘴部开合比  ${ratio(metrics.mar)}")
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
    onSelected: (GestureBehavior) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, modifier = Modifier.weight(1f))
        BehaviorDropdown(selected = selected, enabled = enabled, onSelected = onSelected)
    }
}

@Composable
private fun BehaviorDropdown(
    selected: GestureBehavior,
    enabled: Boolean,
    onSelected: (GestureBehavior) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { expanded = true }, enabled = enabled) {
            Text(selected.label)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            GestureBehavior.ALL.forEach { behavior ->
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

@Composable
private fun SensitivityControls(
    settings: SensitivitySettings,
    onChange: (SensitivitySettings) -> Unit,
    onChangeFinished: () -> Unit
) {
    val s = settings
    Text("眨眼", style = MaterialTheme.typography.titleMedium)
    SensitivitySliderRow(
        title = "闭眼灵敏度",
        value = s.earCloseSensitivity,
        valueRange = 0.10f..0.90f,
        steps = 15,
        valueText = "%.2f".format(s.earCloseSensitivity),
        onValueChange = { onChange(s.copy(earCloseSensitivity = it)) },
        onValueChangeFinished = onChangeFinished
    )
    SensitivitySliderRow(
        title = "长闭眼时长",
        value = s.longBlinkMs.toFloat(),
        valueRange = 500f..4000f,
        steps = 34,
        valueText = "${s.longBlinkMs} ms",
        onValueChange = { onChange(s.copy(longBlinkMs = it.roundToLong())) },
        onValueChangeFinished = onChangeFinished
    )
    SensitivitySliderRow(
        title = "双眨眼最大间隔",
        value = s.doubleBlinkWindowMs.toFloat(),
        valueRange = 300f..1500f,
        steps = 23,
        valueText = "${s.doubleBlinkWindowMs} ms",
        onValueChange = { onChange(s.copy(doubleBlinkWindowMs = it.roundToLong())) },
        onValueChangeFinished = onChangeFinished
    )
    Text("头动和张嘴", style = MaterialTheme.typography.titleMedium)
    SensitivitySliderRow(
        title = "左右转头灵敏度",
        value = s.shakeSensitivity,
        valueRange = 0.10f..0.90f,
        steps = 15,
        valueText = "%.2f".format(s.shakeSensitivity),
        onValueChange = { onChange(s.copy(shakeSensitivity = it)) },
        onValueChangeFinished = onChangeFinished
    )
    SensitivitySliderRow(
        title = "抬头和低头灵敏度",
        value = s.nodSensitivity,
        valueRange = 0.10f..0.90f,
        steps = 15,
        valueText = "%.2f".format(s.nodSensitivity),
        onValueChange = { onChange(s.copy(nodSensitivity = it)) },
        onValueChangeFinished = onChangeFinished
    )
    SensitivitySliderRow(
        title = "张嘴所需幅度",
        value = s.mouthOpenMar,
        valueRange = 0.20f..0.90f,
        steps = 13,
        valueText = "%.2f".format(s.mouthOpenMar),
        onValueChange = { onChange(s.copy(mouthOpenMar = it)) },
        onValueChangeFinished = onChangeFinished
    )
    Text("准心", style = MaterialTheme.typography.titleMedium)
    SensitivitySliderRow(
        title = "准心移动速度",
        value = s.crosshairSpeedPx,
        valueRange = 4f..40f,
        steps = 17,
        valueText = "${s.crosshairSpeedPx.roundToInt()}",
        onValueChange = { onChange(s.copy(crosshairSpeedPx = it)) },
        onValueChangeFinished = onChangeFinished
    )
    SensitivitySliderRow(
        title = "准心水平灵敏度",
        value = s.crosshairShakeSensitivity,
        valueRange = 0.10f..0.90f,
        steps = 15,
        valueText = "%.2f".format(s.crosshairShakeSensitivity),
        onValueChange = { onChange(s.copy(crosshairShakeSensitivity = it)) },
        onValueChangeFinished = onChangeFinished
    )
    SensitivitySliderRow(
        title = "准心垂直灵敏度",
        value = s.crosshairNodSensitivity,
        valueRange = 0.10f..0.90f,
        steps = 15,
        valueText = "%.2f".format(s.crosshairNodSensitivity),
        onValueChange = { onChange(s.copy(crosshairNodSensitivity = it)) },
        onValueChangeFinished = onChangeFinished
    )

}

@Composable
private fun SensitivitySliderRow(
    title: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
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
            steps = steps,
            onValueChangeFinished = onValueChangeFinished
        )
    }
}
