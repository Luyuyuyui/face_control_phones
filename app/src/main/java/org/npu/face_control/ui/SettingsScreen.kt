package org.npu.face_control.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.npu.face_control.FaceAnalyzer.FaceAction
import org.npu.face_control.FaceControlForegroundService
import org.npu.face_control.FaceControlForegroundService.Status
import org.npu.face_control.LiveMetrics
import org.npu.face_control.R
import org.npu.face_control.config.AppConfig
import org.npu.face_control.config.AppLanguage
import org.npu.face_control.config.ConfigRepository
import org.npu.face_control.config.GestureBehavior
import org.npu.face_control.config.GestureProfile
import org.npu.face_control.config.configurableActions
import org.npu.face_control.config.pointerDirections
import java.util.Locale

private sealed interface SettingsModal {
    data object Language : SettingsModal
    data object Reset : SettingsModal
    data class PointerTrigger(val profile: GestureProfile, val entering: Boolean) : SettingsModal
    data class Mapping(val profile: GestureProfile, val action: FaceAction) : SettingsModal
    data class Preset(val horizontal: Boolean) : SettingsModal
    data class Sequence(val profile: GestureProfile, val index: Int?) : SettingsModal
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsScreen(config: AppConfig, onBack: () -> Unit) {
    var page by rememberSaveable { mutableIntStateOf(0) }
    var profile by rememberSaveable { mutableStateOf(GestureProfile.PORTRAIT) }
    var modal by remember { mutableStateOf<SettingsModal?>(null) }
    val stateHolder = rememberSaveableStateHolder()
    val dismiss = { modal = null }
    val languageLabel = stringResource(R.string.language)
    val colors = MaterialTheme.colorScheme

    Scaffold(
        containerColor = colors.background,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = { TextButton(onClick = onBack) { Text(stringResource(R.string.back)) } },
                actions = {
                    FilledTonalButton(
                        onClick = { modal = SettingsModal.Language },
                        modifier = Modifier.padding(end = 12.dp)
                            .semantics { contentDescription = languageLabel }
                    ) {
                        Text(config.language.label())
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.background)
            )
        }
    ) { outerPadding ->
        Box(Modifier.fillMaxSize().padding(outerPadding), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 590.dp).fillMaxSize()) {
                SettingsTabs(
                    labels = listOf(
                        stringResource(R.string.settings_mapping),
                        stringResource(R.string.settings_sensitivity),
                        stringResource(R.string.settings_diagnostics)
                    ),
                    selected = page,
                    onSelect = { page = it },
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp)
                )
                Crossfade(page, animationSpec = tween(165), label = "settings page") { section ->
                    stateHolder.SaveableStateProvider(section) {
                        Column(
                            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                                .padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 26.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            when (section) {
                                0 -> MappingSettings(config, profile, { profile = it }, { modal = it })
                                1 -> SensitivitySettings(config)
                                else -> LiveDiagnostics()
                            }
                            if (section == 0) TextButton(
                                onClick = { modal = SettingsModal.Reset },
                                modifier = Modifier.align(Alignment.CenterHorizontally)
                            ) { Text(stringResource(R.string.reset_all)) }
                        }
                    }
                }
            }
        }
    }

    when (val shown = modal) {
        SettingsModal.Language -> LanguagePicker(config.language, dismiss) {
            ConfigRepository.save(config.copy(language = it))
            dismiss()
        }
        SettingsModal.Reset -> SettingsDialog(
            title = stringResource(R.string.reset_title),
            onDismiss = dismiss,
            buttons = {
                TextButton(onClick = dismiss) { Text(stringResource(R.string.cancel)) }
                Button(onClick = { ConfigRepository.resetToDefault(); dismiss() }) {
                    Text(stringResource(R.string.reset_action))
                }
            }
        ) { SettingsHint(stringResource(R.string.reset_desc)) }
        is SettingsModal.PointerTrigger -> {
            val controls = config.pointerGestures(shown.profile)
            PointerTriggerPicker(shown.profile, shown.entering, if (shown.entering) controls.enter else controls.exit, dismiss) {
                val updated = if (shown.entering) controls.copy(enter = it) else controls.copy(exit = it)
                ConfigRepository.save(config.withPointerGestures(shown.profile, updated))
                dismiss()
            }
        }
        is SettingsModal.Mapping -> {
            val options = if (shown.profile == GestureProfile.POINTER && shown.action in pointerDirections)
                GestureBehavior.POINTER_DIRECTION_OPTIONS else GestureBehavior.MAPPING_OPTIONS
            BehaviorPicker(
                shown.action.label(), stringResource(R.string.mapping_applies_on, shown.profile.label()),
                config.mappedBehavior(shown.profile, shown.action), options, dismiss
            ) {
                ConfigRepository.save(config.withMapping(shown.profile, shown.action, it))
                dismiss()
            }
        }
        is SettingsModal.Preset -> {
            BehaviorPicker(
                stringResource(if (shown.horizontal) R.string.action_horizontal else R.string.action_vertical),
                stringResource(R.string.sequence_presets_scope),
                if (shown.horizontal) config.horizontalCompound else config.verticalCompound,
                GestureBehavior.PRESET_OPTIONS, dismiss
            ) {
                ConfigRepository.save(
                    if (shown.horizontal) config.copy(horizontalCompound = it) else config.copy(verticalCompound = it)
                )
                dismiss()
            }
        }
        is SettingsModal.Sequence -> CompoundEditor(config, shown.profile, shown.index, dismiss)
        null -> Unit
    }
}

@Composable
private fun MappingSettings(
    config: AppConfig,
    profile: GestureProfile,
    onProfileSelected: (GestureProfile) -> Unit,
    showModal: (SettingsModal) -> Unit
) {
    val active by FaceControlForegroundService.activeGestureProfile.collectAsState()
    val orientation by FaceControlForegroundService.deviceGestureProfile.collectAsState()
    val status by FaceControlForegroundService.status.collectAsState()
    val effective = remember(config) { config.effective() }
    SettingsTabs(
        GestureProfile.entries.map { it.label() }, profile.ordinal,
        { onProfileSelected(GestureProfile.entries[it]) }
    )
    val activeName = if (active == GestureProfile.POINTER) "${active.label()} · ${orientation.label()}" else active.label()
    SettingsHint(when (status) {
        Status.RUNNING -> stringResource(R.string.active_profile, activeName)
        Status.PAUSED -> stringResource(R.string.status_paused)
        else -> stringResource(R.string.mode_inactive)
    })
    SettingSwitch(
        stringResource(R.string.custom_mappings),
        stringResource(if (config.customModeEnabled) R.string.custom_mappings_on else R.string.custom_mappings_off),
        config.customModeEnabled
    ) { ConfigRepository.save(config.copy(customModeEnabled = it)) }
    Crossfade(profile, animationSpec = tween(145), label = "mapping mode") { selected ->
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (selected != GestureProfile.POINTER) {
                val controls = effective.pointerGestures(selected)
                SettingsPanel(
                    title = stringResource(R.string.pointer_switches),
                    detail = stringResource(R.string.pointer_switches_hint)
                ) {
                    SettingsRow(
                        stringResource(R.string.pointer_enter), triggerSummary(controls.enter),
                        onClick = if (config.customModeEnabled) ({ showModal(SettingsModal.PointerTrigger(selected, true)) }) else null
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsRow(
                        stringResource(R.string.pointer_exit), triggerSummary(controls.exit),
                        onClick = if (config.customModeEnabled) ({ showModal(SettingsModal.PointerTrigger(selected, false)) }) else null
                    )
                }
            }
            SettingsPanel(
                title = stringResource(R.string.mapping_title),
                detail = if (selected == GestureProfile.POINTER) stringResource(R.string.pointer_actions_hint) else null
            ) {
                configurableActions.forEachIndexed { index, action ->
                    if (index != 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    val entry = selected != GestureProfile.POINTER && action in effective.pointerGestures(selected).enter
                    val exitsPortrait = selected == GestureProfile.POINTER &&
                        action in effective.portraitPointer.exit
                    val exitsLandscape = selected == GestureProfile.POINTER &&
                        action in effective.landscapePointer.exit
                    val onlyExit = exitsPortrait && exitsLandscape
                    val value = when {
                        entry -> stringResource(R.string.pointer_enter)
                        onlyExit -> stringResource(R.string.pointer_exit)
                        else -> effective.mappedBehavior(selected, action).label()
                    }
                    val note = when {
                        onlyExit -> stringResource(R.string.pointer_exit_both)
                        exitsPortrait -> stringResource(R.string.pointer_exit_orientation, GestureProfile.PORTRAIT.label())
                        exitsLandscape -> stringResource(R.string.pointer_exit_orientation, GestureProfile.LANDSCAPE.label())
                        else -> null
                    }
                    val editable = config.customModeEnabled && !entry && !onlyExit
                    SettingsRow(action.label(), value, detail = note,
                        onClick = if (editable) ({ showModal(SettingsModal.Mapping(selected, action)) }) else null)
                }
            }
            CompoundSettings(
                config, selected,
                onEdit = { showModal(SettingsModal.Sequence(selected, it)) },
                onPreset = { showModal(SettingsModal.Preset(it)) }
            )
        }
    }
}

@Composable
private fun triggerSummary(selected: Set<FaceAction>): String =
    if (selected.isEmpty()) stringResource(R.string.pointer_picker_empty)
    else configurableActions.filter { it in selected }.map { it.label() }.joinToString(" · ")

@Composable
private fun PointerTriggerPicker(
    profile: GestureProfile,
    entering: Boolean,
    selected: Set<FaceAction>,
    onDismiss: () -> Unit,
    onSave: (Set<FaceAction>) -> Unit
) {
    var draft by remember { mutableStateOf(selected) }
    SettingsDialog(
        title = stringResource(if (entering) R.string.pointer_enter else R.string.pointer_exit),
        detail = "${stringResource(R.string.mapping_applies_on, profile.label())} · ${stringResource(R.string.pointer_picker_hint)}",
        onDismiss = onDismiss,
        buttons = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
            Button(onClick = { onSave(draft) }) { Text(stringResource(R.string.save)) }
        }
    ) {
        configurableActions.forEach { action ->
            val checked = action in draft
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (checked) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
            ) {
                Row(
                    Modifier.fillMaxWidth().toggleable(checked, role = Role.Checkbox) {
                        draft = if (it) draft + action else draft - action
                    }.heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(checked = checked, onCheckedChange = null)
                    Text(action.label(), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
private fun LanguagePicker(current: AppLanguage, onDismiss: () -> Unit, onSelect: (AppLanguage) -> Unit) {
    SettingsDialog(
        title = stringResource(R.string.language),
        detail = stringResource(R.string.language_hint),
        onDismiss = onDismiss,
        buttons = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    ) {
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            AppLanguage.entries.forEach { language ->
                RadioChoice(language.label(), language == current) { onSelect(language) }
            }
        }
    }
}

@Composable
private fun BehaviorPicker(
    title: String,
    detail: String,
    selected: GestureBehavior,
    options: List<GestureBehavior>,
    onDismiss: () -> Unit,
    onSelect: (GestureBehavior) -> Unit
) {
    SettingsDialog(
        title = title, detail = detail, onDismiss = onDismiss,
        buttons = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    ) {
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            options.forEach { behavior -> RadioChoice(behavior.label(), behavior == selected) { onSelect(behavior) } }
        }
    }
}

@Composable
private fun LiveDiagnostics() {
    val status by FaceControlForegroundService.status.collectAsState()
    val metrics by LiveMetrics.values.collectAsState()
    val active = status == Status.RUNNING || status == Status.PAUSED
    val tracking = active && metrics.tracking
    val tuning = ConfigRepository.tuning
    SettingsPanel(title = stringResource(when {
        !active -> R.string.settings_diagnostics
        tracking -> R.string.diag_detected
        else -> R.string.diag_waiting
    })) {
        if (!active) SettingsHint(stringResource(R.string.diag_start))
        if (tracking) {
            fun ratio(value: Float?) = value?.takeIf { it.isFinite() }
                ?.let { String.format(Locale.ROOT, "%.3f", it) } ?: "—"
            SettingsRow(stringResource(R.string.diag_eye), ratio(metrics.ear))
            SettingsRow(stringResource(R.string.diag_blink_threshold), ratio(metrics.eyeThreshold))
            SettingsRow(
                stringResource(R.string.diag_horizontal), ratio(metrics.horizontal),
                stringResource(R.string.diag_range, ratio(tuning.shakeRightRatio), ratio(tuning.shakeLeftRatio))
            )
            SettingsRow(
                stringResource(R.string.diag_vertical), ratio(metrics.vertical),
                stringResource(R.string.diag_range, ratio(tuning.lookUpRatio), ratio(tuning.nodRatio))
            )
            SettingsRow(
                stringResource(R.string.diag_mouth), ratio(metrics.mar),
                stringResource(R.string.diag_threshold, ratio(tuning.mouthOpenMar))
            )
            SettingsRow(stringResource(R.string.diag_recent), metrics.lastAction?.label() ?: "—")
        }
    }
}
