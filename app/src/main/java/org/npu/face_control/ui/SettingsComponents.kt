package org.npu.face_control.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import org.npu.face_control.FaceAnalyzer.FaceAction
import org.npu.face_control.R
import org.npu.face_control.config.AppLanguage
import org.npu.face_control.config.GestureBehavior
import org.npu.face_control.config.GestureProfile

@Composable
internal fun GestureProfile.label(): String = stringResource(when (this) {
    GestureProfile.PORTRAIT -> R.string.profile_portrait
    GestureProfile.LANDSCAPE -> R.string.profile_landscape
    GestureProfile.POINTER -> R.string.profile_pointer
})

@Composable
internal fun AppLanguage.label(): String =
    stringResource(if (this == AppLanguage.ENGLISH) R.string.language_english else R.string.language_chinese)

@Composable
internal fun FaceAction.label(): String = stringResource(when (this) {
    FaceAction.DOUBLE_BLINK -> R.string.action_double_blink
    FaceAction.LONG_BLINK -> R.string.action_long_blink
    FaceAction.HEAD_DOWN -> R.string.action_down
    FaceAction.LOOK_UP -> R.string.action_up
    FaceAction.SHAKE_LEFT -> R.string.action_left
    FaceAction.SHAKE_RIGHT -> R.string.action_right
    FaceAction.MOUTH_OPEN -> R.string.action_open
    FaceAction.MOUTH_CLOSE -> R.string.action_close
    FaceAction.BLINK -> R.string.action_blink
})

@Composable
internal fun GestureBehavior.label(): String = stringResource(when (this) {
    GestureBehavior.NONE -> R.string.behavior_none
    GestureBehavior.SWIPE_UP -> R.string.behavior_swipe_up
    GestureBehavior.SWIPE_DOWN -> R.string.behavior_swipe_down
    GestureBehavior.SWIPE_LEFT -> R.string.behavior_swipe_left
    GestureBehavior.SWIPE_RIGHT -> R.string.behavior_swipe_right
    GestureBehavior.CLICK -> R.string.behavior_click
    GestureBehavior.DOUBLE_CLICK -> R.string.behavior_double_click
    GestureBehavior.LONG_CLICK -> R.string.behavior_long_click
    GestureBehavior.PRESS_START -> R.string.behavior_press_start
    GestureBehavior.PRESS_END -> R.string.behavior_press_end
    GestureBehavior.ENTER_POINTER -> R.string.pointer_enter
    GestureBehavior.EXIT_POINTER -> R.string.pointer_exit
    GestureBehavior.DOUBLE_CLICK_CENTER -> R.string.behavior_double_click_center
    GestureBehavior.VIDEO_SWIPE_LEFT -> R.string.behavior_short_left
    GestureBehavior.VIDEO_SWIPE_RIGHT -> R.string.behavior_short_right
    GestureBehavior.BACK -> R.string.behavior_back
    GestureBehavior.TOGGLE_PAUSE -> R.string.behavior_pause
    GestureBehavior.MOVE_POINTER -> R.string.behavior_move
})

@Composable
internal fun SettingsPanel(
    title: String? = null,
    detail: String? = null,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = containerColor,
        border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = .7f))
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            if (title != null) Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            if (detail != null) SettingsHint(detail, Modifier.padding(top = if (title == null) 0.dp else 5.dp))
            if (title != null || detail != null) {
                Column(Modifier.padding(top = 8.dp), content = content)
            } else {
                content()
            }
        }
    }
}

@Composable
internal fun SettingsHint(text: String, modifier: Modifier = Modifier, warning: Boolean = false) {
    Text(
        text, modifier,
        style = MaterialTheme.typography.bodySmall,
        color = if (warning) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
internal fun SettingSwitch(title: String, detail: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    SettingsPanel(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                SettingsHint(detail)
            }
            Switch(checked = checked, onCheckedChange = onChange)
        }
    }
}

@Composable
internal fun SettingsRow(title: String, value: String, detail: String? = null, onClick: (() -> Unit)? = null) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .then(if (onClick == null) Modifier else Modifier.clickable(onClick = onClick))
            .heightIn(min = 52.dp)
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            if (detail != null) SettingsHint(detail)
        }
        Text(
            value,
            modifier = Modifier.weight(.95f),
            textAlign = TextAlign.End,
            color = if (onClick == null) colors.onSurfaceVariant else colors.primary,
            style = MaterialTheme.typography.labelLarge
        )
        if (onClick != null) {
            Text("›", Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.titleLarge, color = colors.primary)
        }
    }
}

@Composable
internal fun SettingsTabs(labels: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), color = colors.surfaceContainer) {
        Row(Modifier.selectableGroup().padding(4.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            labels.forEachIndexed { index, label ->
                val active = selected == index
                val background by animateColorAsState(
                    if (active) colors.primaryContainer else colors.surfaceContainer, label = "tab selection"
                )
                Text(
                    text = label,
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(background)
                        .selectable(selected = active, role = Role.Tab, onClick = { onSelect(index) })
                        .padding(horizontal = 5.dp, vertical = 13.dp),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (active) colors.onPrimaryContainer else colors.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
internal fun SettingsDialog(
    title: String,
    detail: String? = null,
    onDismiss: () -> Unit,
    buttons: @Composable RowScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val height = (LocalConfiguration.current.screenHeightDp * .88f).dp.coerceAtMost(620.dp)
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth().heightIn(max = height),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 3.dp
        ) {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
                Text(title, style = MaterialTheme.typography.headlineSmall)
                if (detail != null) SettingsHint(detail, Modifier.padding(top = 6.dp))
                Column(
                    Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                    content = content
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    Modifier.fillMaxWidth().padding(top = 5.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                    content = buttons
                )
            }
        }
    }
}

@Composable
internal fun RadioChoice(label: String, selected: Boolean, onSelect: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(14.dp), color = if (selected) colors.primaryContainer else colors.surface) {
        Row(
            Modifier.fillMaxWidth().selectable(selected, role = Role.RadioButton, onClick = onSelect)
                .heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RadioButton(selected = selected, onClick = null)
            Text(label, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
