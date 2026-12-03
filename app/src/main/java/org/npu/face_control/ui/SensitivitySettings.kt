package org.npu.face_control.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.npu.face_control.R
import org.npu.face_control.config.AppConfig
import org.npu.face_control.config.ConfigRepository
import org.npu.face_control.config.RuntimeTuning
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.math.roundToLong

@Composable
internal fun SensitivitySettings(config: AppConfig) {
    var draft by remember(config.sensitivity) { mutableStateOf(config.sensitivity) }
    val commit = {
        val stored = ConfigRepository.stored()
        if (draft != stored.sensitivity) ConfigRepository.save(stored.copy(sensitivity = draft))
    }
    SettingSwitch(
        stringResource(R.string.sensitivity_enable), stringResource(R.string.sensitivity_enable_hint),
        config.customSensitivityEnabled
    ) { ConfigRepository.save(config.copy(customSensitivityEnabled = it)) }
    if (!config.customSensitivityEnabled) return

    val tuning = draft
    val colors = MaterialTheme.colorScheme
    val less = stringResource(R.string.sens_less)
    val more = stringResource(R.string.sens_more)
    Text(stringResource(R.string.sensitivity_quick), style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold)
    val eyeRange = .05f.. .35f
    val eyeLevel = normalized(tuning.blinkEarThreshold, eyeRange)
    SettingsPanel(containerColor = colors.primaryContainer.copy(alpha = .55f)) {
        TuningSlider(
            stringResource(R.string.sens_eye), stringResource(R.string.sens_eye_hint),
            eyeLevel, 0f..100f, stringResource(R.string.unit_percent, eyeLevel.roundToInt()), commit,
            low = less, high = more
        ) {
            draft = draft.copy(blinkEarThreshold = eyeRange.start + it / 100f * (eyeRange.endInclusive - eyeRange.start))
        }
    }
    val headScale = tuning.headSensitivity()
    SettingsPanel(containerColor = colors.secondaryContainer.copy(alpha = .72f)) {
        TuningSlider(
            stringResource(R.string.sens_head), stringResource(R.string.sens_head_hint),
            headScale, .5f..2.25f, stringResource(R.string.unit_percent, (headScale * 100f).roundToInt()), commit,
            low = less, high = more
        ) { draft = draft.withHeadSensitivity(it) }
    }
    SettingsPanel(containerColor = colors.tertiaryContainer.copy(alpha = .66f)) {
        TuningSlider(
            stringResource(R.string.sens_pointer_speed), stringResource(R.string.sens_pointer_speed_hint),
            tuning.crosshairStepPx, 4f..40f, stringResource(R.string.unit_px, tuning.crosshairStepPx.roundToInt()), commit,
            low = stringResource(R.string.sens_slower), high = stringResource(R.string.sens_faster),
            steps = 35
        ) { draft = draft.copy(crosshairStepPx = it) }
    }
    Text(stringResource(R.string.sensitivity_advanced), Modifier.padding(top = 8.dp),
        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    AdvancedTuning(tuning, { draft = it }, commit)
    TextButton(onClick = {
        draft = RuntimeTuning.DEFAULT
        commit()
    }, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.sensitivity_reset))
    }
}

@Composable
private fun TuningSlider(
    title: String,
    detail: String?,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    display: String,
    onFinished: () -> Unit,
    low: String? = null,
    high: String? = null,
    steps: Int = 0,
    onChange: (Float) -> Unit
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
        Text(display, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    }
    if (detail != null) SettingsHint(detail, Modifier.padding(top = 4.dp))
    Slider(
        value = value.coerceIn(range),
        onValueChange = onChange,
        valueRange = range,
        steps = steps,
        onValueChangeFinished = onFinished,
        modifier = Modifier.semantics { contentDescription = title; stateDescription = display }
    )
    if (low != null && high != null) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            SettingsHint(low)
            SettingsHint(high)
        }
    }
}

private data class TuningControl(
    val label: Int,
    val value: Float,
    val range: ClosedFloatingPointRange<Float>,
    val interval: Float,
    val milliseconds: Boolean = false,
    val apply: (Float) -> RuntimeTuning
)

@Composable
private fun AdvancedTuning(tuning: RuntimeTuning, onChange: (RuntimeTuning) -> Unit, onFinished: () -> Unit) {
    var expandedGroup by rememberSaveable { mutableIntStateOf(0) }
    val above = .51f..1f
    val below = 0f.. .49f
    val t = tuning
    val neutralHint = stringResource(R.string.sens_neutral_hint)
    val groups = listOf(
        Triple(R.string.sens_eye_timing, null, listOf(
            TuningControl(R.string.sens_closed_time, t.longBlinkMinMs.toFloat(), 300f..4000f, 50f, true) {
                t.copy(longBlinkMinMs = it.roundToLong())
            },
            TuningControl(R.string.sens_double_min, t.doubleBlinkMinIntervalMs.toFloat(), 50f..299f, 10f, true) {
                t.copy(doubleBlinkMinIntervalMs = it.roundToLong())
            },
            TuningControl(R.string.sens_double_max, t.doubleBlinkMaxIntervalMs.toFloat(), 300f..1500f, 25f, true) {
                t.copy(doubleBlinkMaxIntervalMs = it.roundToLong())
            }
        )),
        Triple(R.string.sens_head_mouth, neutralHint, listOf(
            TuningControl(R.string.sens_left, t.shakeLeftRatio, above, .01f) { t.copy(shakeLeftRatio = it) },
            TuningControl(R.string.sens_right, t.shakeRightRatio, below, .01f) { t.copy(shakeRightRatio = it) },
            TuningControl(R.string.sens_down, t.nodRatio, above, .01f) { t.copy(nodRatio = it) },
            TuningControl(R.string.sens_up, t.lookUpRatio, below, .01f) { t.copy(lookUpRatio = it) },
            TuningControl(R.string.sens_mouth, t.mouthOpenMar, .1f.. .9f, .01f) { t.copy(mouthOpenMar = it) }
        )),
        Triple(R.string.sens_pointer_precision, neutralHint, listOf(
            TuningControl(R.string.sens_pointer_left, t.crosshairShakeLeftRatio, above, .01f) { t.copy(crosshairShakeLeftRatio = it) },
            TuningControl(R.string.sens_pointer_right, t.crosshairShakeRightRatio, below, .01f) { t.copy(crosshairShakeRightRatio = it) },
            TuningControl(R.string.sens_pointer_down, t.crosshairNodRatio, above, .01f) { t.copy(crosshairNodRatio = it) },
            TuningControl(R.string.sens_pointer_up, t.crosshairLookUpRatio, below, .01f) { t.copy(crosshairLookUpRatio = it) }
        )),
        Triple(R.string.sens_sequence_timing, stringResource(R.string.sens_time_hint), listOf(
            TuningControl(R.string.sens_preset_gap, t.sequenceConfirmMs.toFloat(), 250f..2000f, 25f, true) {
                t.copy(sequenceConfirmMs = it.roundToLong())
            },
            TuningControl(R.string.sens_custom_gap, t.customSequenceGapMs.toFloat(), 500f..4000f, 100f, true) {
                t.copy(customSequenceGapMs = it.roundToLong())
            }
        ))
    )
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        for ((title, detail, controls) in groups) {
            val expanded = expandedGroup == title
            TuningSection(stringResource(title), expanded, { expandedGroup = if (expanded) 0 else title }) {
                if (detail != null) SettingsHint(detail, Modifier.padding(bottom = 7.dp))
                controls.forEachIndexed { index, control ->
                    if (index > 0) {
                        HorizontalDivider(Modifier.padding(bottom = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    }
                    val display = if (control.milliseconds) stringResource(R.string.unit_ms, control.value.roundToInt())
                    else String.format(Locale.ROOT, "%.2f", control.value)
                    val ticks = ((control.range.endInclusive - control.range.start) / control.interval).roundToInt() - 1
                    TuningSlider(
                        stringResource(control.label), null, control.value, control.range, display, onFinished,
                        steps = ticks, onChange = { onChange(control.apply(it)) }
                    )
                }
            }
        }
    }
}

@Composable
private fun TuningSection(title: String, expanded: Boolean, onToggle: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val colors = MaterialTheme.colorScheme
    val rotation by animateFloatAsState(
        if (expanded) 180f else 0f, tween(220, easing = FastOutSlowInEasing), label = "threshold chevron"
    )
    val state = stringResource(if (expanded) R.string.sensitivity_show_less else R.string.sensitivity_show_more)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = colors.surfaceContainerLow,
        border = BorderStroke(1.dp, colors.outlineVariant)
    ) {
        Column {
            Row(
                Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onToggle)
                    .semantics { stateDescription = state }.heightIn(min = 54.dp)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                Canvas(Modifier.size(20.dp).rotate(rotation)) {
                    val left = Offset(center.x - 5.dp.toPx(), center.y - 2.dp.toPx())
                    val bottom = Offset(center.x, center.y + 3.dp.toPx())
                    val right = Offset(center.x + 5.dp.toPx(), left.y)
                    drawLine(colors.primary, left, bottom, strokeWidth = 1.8.dp.toPx(), cap = StrokeCap.Round)
                    drawLine(colors.primary, bottom, right, strokeWidth = 1.8.dp.toPx(), cap = StrokeCap.Round)
                }
            }
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(expandFrom = Alignment.Top, animationSpec = tween(240, easing = FastOutSlowInEasing)) +
                    fadeIn(tween(140, delayMillis = 40)),
                exit = fadeOut(tween(95)) + shrinkVertically(shrinkTowards = Alignment.Top, animationSpec = tween(185))
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 14.dp),
                    content = content
                )
            }
        }
    }
}

private fun normalized(value: Float, range: ClosedFloatingPointRange<Float>): Float =
    ((value.coerceIn(range) - range.start) / (range.endInclusive - range.start)) * 100f

private fun RuntimeTuning.headSensitivity(): Float {
    val d = RuntimeTuning.DEFAULT
    val averageGap = (
        (shakeLeftRatio - .5f) / (d.shakeLeftRatio - .5f) +
            (.5f - shakeRightRatio) / (.5f - d.shakeRightRatio) +
            (nodRatio - .5f) / (d.nodRatio - .5f) +
            (.5f - lookUpRatio) / (.5f - d.lookUpRatio)
        ) / 4f
    return (1f / averageGap).coerceIn(.5f, 2.25f)
}

private fun RuntimeTuning.withHeadSensitivity(scale: Float): RuntimeTuning {
    val defaults = RuntimeTuning.DEFAULT
    fun threshold(base: Float): Float = .5f + (base - .5f) / scale
    return copy(
        shakeLeftRatio = threshold(defaults.shakeLeftRatio),
        shakeRightRatio = threshold(defaults.shakeRightRatio),
        nodRatio = threshold(defaults.nodRatio),
        lookUpRatio = threshold(defaults.lookUpRatio)
    )
}
