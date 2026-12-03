package org.npu.face_control.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.npu.face_control.FaceAnalyzer.FaceAction
import org.npu.face_control.FaceControlForegroundService
import org.npu.face_control.FaceControlForegroundService.Status
import org.npu.face_control.GestureRecording
import org.npu.face_control.LiveMetrics
import org.npu.face_control.R
import org.npu.face_control.config.AppConfig
import org.npu.face_control.config.CompoundGesture
import org.npu.face_control.config.ConfigRepository
import org.npu.face_control.config.GestureBehavior
import org.npu.face_control.config.GestureProfile
import org.npu.face_control.config.configurableActions

@Composable
internal fun CompoundSettings(
    config: AppConfig,
    profile: GestureProfile,
    onEdit: (Int?) -> Unit,
    onPreset: (Boolean) -> Unit
) {
    SettingSwitch(
        stringResource(R.string.sequence_title),
        stringResource(R.string.sequence_description),
        config.compoundGesturesEnabled
    ) { ConfigRepository.save(config.copy(compoundGesturesEnabled = it)) }
    if (!config.compoundGesturesEnabled) return

    val effective = remember(config) { config.effective() }
    SettingsPanel(title = stringResource(R.string.sequence_saved), detail = profile.label()) {
        config.customSequences.forEachIndexed { index, sequence ->
            if (sequence.profile == profile) {
                SettingsRow(
                    sequence.steps.summary(), sequence.behavior.label(),
                    detail = sequenceConflict(effective, profile, sequence.steps),
                    onClick = { onEdit(index) }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
        FilledTonalButton(
            onClick = { onEdit(null) },
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
        ) { Text(stringResource(R.string.sequence_add)) }
    }
    if (profile != GestureProfile.POINTER) {
        SettingsPanel(title = stringResource(R.string.sequence_presets)) {
            SettingsRow(stringResource(R.string.action_horizontal), config.horizontalCompound.label()) { onPreset(true) }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            SettingsRow(stringResource(R.string.action_vertical), config.verticalCompound.label()) { onPreset(false) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CompoundEditor(config: AppConfig, profile: GestureProfile, index: Int?, onDismiss: () -> Unit) {
    val existing = index?.let { config.customSequences.getOrNull(it) }
    var steps by remember { mutableStateOf(existing?.steps.orEmpty()) }
    var behavior by remember { mutableStateOf(existing?.behavior ?: GestureBehavior.BACK) }
    val captured by GestureRecording.steps.collectAsState()
    val status by FaceControlForegroundService.status.collectAsState()
    val recording = captured != null
    val shown = captured ?: steps
    val canRecord = status == Status.RUNNING || status == Status.PAUSED

    DisposableEffect(Unit) { onDispose { GestureRecording.stop() } }
    LaunchedEffect(captured) {
        captured?.let { steps = it }
    }
    LaunchedEffect(canRecord) {
        if (!canRecord && GestureRecording.isActive) GestureRecording.stop()
    }

    val effective = remember(config) { config.effective() }
    val conflicts = blockingOrientations(effective, profile, shown)
    val blocked = if (profile == GestureProfile.POINTER) conflicts.size == 2 else conflicts.isNotEmpty()
    val duplicate = config.customSequences.withIndex().any { (otherIndex, saved) ->
        otherIndex != index && saved.profile == profile && saved.steps == shown
    }
    val valid = shown.size >= CompoundGesture.MIN_STEPS && !blocked && !duplicate

    SettingsDialog(
        title = stringResource(if (existing == null) R.string.sequence_add else R.string.sequence_edit),
        detail = stringResource(R.string.mapping_applies_on, profile.label()),
        onDismiss = onDismiss,
        buttons = {
            if (index != null) TextButton(onClick = {
                ConfigRepository.save(config.copy(customSequences = config.customSequences.filterIndexed { i, _ -> i != index }))
                onDismiss()
            }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
            Button(
                enabled = valid,
                onClick = {
                    val rule = CompoundGesture(profile, shown, behavior)
                    val updated = config.customSequences.toMutableList()
                    if (index == null) updated.add(rule) else updated[index] = rule
                    ConfigRepository.save(config.copy(customSequences = updated))
                    onDismiss()
                }
            ) { Text(stringResource(R.string.save)) }
        }
    ) {
        Text(stringResource(R.string.sequence_steps), style = MaterialTheme.typography.titleSmall)
        SettingsHint(
            if (shown.isEmpty()) stringResource(R.string.sequence_empty) else shown.summary(),
            Modifier.padding(bottom = 4.dp)
        )
        if (recording) {
            val metrics by LiveMetrics.values.collectAsState()
            SettingsHint(stringResource(if (metrics.tracking) R.string.sequence_ready_hint else R.string.diag_waiting))
        } else {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                configurableActions.forEach { action ->
                    FilterChip(
                        selected = false, onClick = { steps = steps + action },
                        enabled = shown.size < CompoundGesture.MAX_STEPS,
                        label = { Text(action.label()) }
                    )
                }
            }
        }
        if (!canRecord) SettingsHint(stringResource(R.string.sequence_no_camera))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(
                onClick = {
                    if (recording) {
                        steps = shown
                        GestureRecording.stop()
                    } else GestureRecording.start()
                },
                modifier = Modifier.weight(1f),
                enabled = canRecord || recording
            ) {
                Text(stringResource(if (recording) R.string.sequence_finish_record else R.string.sequence_record))
            }
            if (!recording && shown.isNotEmpty()) {
                TextButton(onClick = { steps = steps.dropLast(1) }) { Text(stringResource(R.string.sequence_undo)) }
            }
        }
        HorizontalDivider(Modifier.padding(vertical = 5.dp), color = MaterialTheme.colorScheme.outlineVariant)
        Text(stringResource(R.string.sequence_pick_action), style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            GestureBehavior.sequenceOptions(profile).forEach { option ->
                FilterChip(selected = behavior == option, onClick = { behavior = option }, label = { Text(option.label()) })
            }
        }
        if (duplicate) SettingsHint(stringResource(R.string.sequence_duplicate), warning = true)
        if (conflicts.isNotEmpty()) {
            val names = conflicts.map { it.label() }.joinToString(" · ")
            SettingsHint(stringResource(R.string.sequence_blocked, names), warning = blocked)
        }
    }
}

@Composable
private fun List<FaceAction>.summary(): String = map { it.label() }.joinToString(" → ")

@Composable
private fun sequenceConflict(config: AppConfig, profile: GestureProfile, steps: List<FaceAction>): String? {
    val conflicts = blockingOrientations(config, profile, steps)
    return if (conflicts.isEmpty()) null else {
        val names = conflicts.map { it.label() }.joinToString(" · ")
        stringResource(R.string.sequence_blocked, names)
    }
}

private fun blockingOrientations(
    config: AppConfig, profile: GestureProfile, steps: List<FaceAction>
): List<GestureProfile> = if (profile == GestureProfile.POINTER) {
    listOf(GestureProfile.PORTRAIT, GestureProfile.LANDSCAPE)
        .filter { orientation -> steps.any { it in config.pointerGestures(orientation).exit } }
} else {
    listOf(profile).filter { steps.any { it in config.pointerGestures(profile).enter } }
}
