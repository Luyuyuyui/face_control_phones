package org.npu.face_control.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.npu.face_control.FaceControlForegroundService.Status
import org.npu.face_control.R
import org.npu.face_control.ui.theme.FaceControlTheme

@Composable
fun HomeScreen(
    status: Status,
    hasCamera: Boolean,
    hasAccessibility: Boolean,
    message: Int?,
    onPrimaryAction: () -> Unit,
    onSettings: () -> Unit,
    pointerVisible: Boolean = false,
    usesCustomMapping: Boolean = false,
    onPointerToggle: () -> Unit = {}
) {
    val starting = status == Status.STARTING
    val running = status == Status.RUNNING
    val paused = status == Status.PAUSED
    val dark = isSystemInDarkTheme()
    val ready = hasCamera && hasAccessibility
    val colors = MaterialTheme.colorScheme
    val statusLabel = stringResource(when {
        starting -> R.string.home_connecting
        running -> R.string.home_active
        paused -> R.string.status_paused
        status == Status.FAILED -> R.string.home_failed
        ready -> R.string.home_ready
        else -> R.string.home_setup
    })
    val statusColor = when {
        running || (ready && status == Status.STOPPED) -> colors.tertiary
        status == Status.FAILED -> colors.error
        else -> colors.primary
    }
    val action = stringResource(when {
        starting -> R.string.cancel
        running || paused -> R.string.home_stop
        !hasCamera -> R.string.home_allow_camera
        !hasAccessibility -> R.string.home_enable_accessibility
        status == Status.FAILED -> R.string.home_retry
        else -> R.string.home_start
    })
    val detail = message ?: when (status) {
        Status.STARTING -> R.string.home_opening_camera
        Status.RUNNING -> R.string.home_ready_detail
        Status.FAILED -> R.string.home_failed_detail
        Status.PAUSED -> R.string.home_paused_detail
        Status.STOPPED -> null
    }

    val pageColor by animateColorAsState(
        if (running) colors.background else if (dark) Color(0xFF171B2B) else Color(0xFFF0F4FD),
        animationSpec = tween(600),
        label = "home temperature"
    )
    Surface(modifier = Modifier.fillMaxSize(), color = pageColor, contentColor = colors.onBackground) {
        Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.widthIn(max = 520.dp).fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    FilledTonalButton(onClick = onSettings) { Text(stringResource(R.string.settings_title)) }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.home_hands_busy), style = MaterialTheme.typography.headlineMedium)
                    Text(
                        stringResource(if (usesCustomMapping) R.string.home_custom_intro else R.string.home_intro),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant
                    )
                }

                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp))) {
                    FaceIllustration(status, Modifier.fillMaxWidth().height(208.dp))
                    Surface(
                        shape = CircleShape,
                        color = colors.surface,
                        contentColor = statusColor,
                        modifier = Modifier.align(Alignment.BottomStart).padding(14.dp)
                            .semantics { liveRegion = LiveRegionMode.Polite }
                    ) {
                        Row(
                            Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(Modifier.size(7.dp).background(statusColor, CircleShape))
                            Text(statusLabel, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }

                Button(
                    onClick = onPrimaryAction,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                    shape = RoundedCornerShape(20.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (running || starting || paused) colors.secondaryContainer else colors.primary,
                        contentColor = if (running || starting || paused) colors.onSecondaryContainer else colors.onPrimary
                    )
                ) {
                    Text(action, style = MaterialTheme.typography.titleMedium)
                }

                if (running || paused) {
                    OutlinedButton(
                        onClick = onPointerToggle,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                        shape = RoundedCornerShape(18.dp)
                    ) {
                        Text(
                            stringResource(when {
                                paused -> R.string.home_resume
                                pointerVisible -> R.string.home_hide_pointer
                                else -> R.string.home_show_pointer
                            })
                        )
                    }
                }

                if (detail != null) {
                    Text(
                        stringResource(detail),
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (status == Status.FAILED) colors.error else colors.onSurfaceVariant
                    )
                }

                if (!usesCustomMapping && ready && !paused) {
                    Text(
                        stringResource(R.string.home_pointer_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant
                    )
                }

                AnimatedVisibility(!ready) {
                    PermissionSteps(hasCamera, hasAccessibility)
                }
            }
        }
    }
}

@Composable
private fun PermissionSteps(hasCamera: Boolean, hasAccessibility: Boolean) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            PermissionStep("1", stringResource(R.string.permission_camera), stringResource(R.string.permission_camera_detail), hasCamera)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            PermissionStep("2", stringResource(R.string.permission_accessibility), stringResource(R.string.permission_accessibility_detail), hasAccessibility)
        }
    }
}

@Composable
private fun PermissionStep(number: String, title: String, detail: String, ready: Boolean) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = CircleShape,
            color = if (ready) colors.tertiaryContainer else colors.primaryContainer,
            contentColor = if (ready) colors.onTertiaryContainer else colors.onPrimaryContainer,
            modifier = Modifier.size(32.dp).clearAndSetSemantics {}
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(if (ready) "✓" else number, style = MaterialTheme.typography.labelLarge)
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
        Text(
            stringResource(if (ready) R.string.home_ready else R.string.permission_needed),
            color = if (ready) colors.tertiary else colors.onSurfaceVariant,
            style = MaterialTheme.typography.labelMedium
        )
    }
}

@Composable
private fun FaceIllustration(status: Status, modifier: Modifier) {
    val dark = isSystemInDarkTheme()
    val progress by animateFloatAsState(
        targetValue = if (status == Status.RUNNING) 1f else 0f,
        animationSpec = tween(480),
        label = "face expression"
    )
    val scan = if (status == Status.STARTING && !LocalInspectionMode.current) {
        rememberInfiniteTransition(label = "camera starting").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(1300, easing = LinearEasing), RepeatMode.Reverse),
            label = "scan line"
        )
    } else null
    val running = status == Status.RUNNING
    val bounce by animateFloatAsState(
        if (running) 1.13f else .94f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
        label = "face bounce"
    )
    val top by animateColorAsState(
        if (running) {
            if (dark) Color(0xFF69362F) else Color(0xFFFFBEA5)
        } else {
            if (dark) Color(0xFF2E3651) else Color(0xFFC9D9F6)
        },
        animationSpec = tween(650),
        label = "illustration sky"
    )
    val bottom by animateColorAsState(
        if (running) {
            if (dark) Color(0xFF765136) else Color(0xFFFFE8B6)
        } else {
            if (dark) Color(0xFF423950) else Color(0xFFE7E0F5)
        },
        animationSpec = tween(650),
        label = "illustration glow"
    )
    val skinTop by animateColorAsState(
        if (running) Color(0xFFFFE6AF) else Color(0xFFEEF0FC),
        animationSpec = tween(520),
        label = "face light"
    )
    val skinBottom by animateColorAsState(
        if (running) Color(0xFFFFA17F) else Color(0xFFB4C0E7),
        animationSpec = tween(520),
        label = "face shadow"
    )
    val frameColor by animateColorAsState(
        if (running) {
            if (dark) Color(0xFFF1C0A6) else Color(0xFF98583F)
        } else {
            if (dark) Color(0xFFB9C4EF) else Color(0xFF526895)
        },
        animationSpec = tween(550),
        label = "frame color"
    )

    Canvas(modifier) {
        val unit = size.minDimension / 200f * bounce
        val face = Offset(center.x, size.height * .48f - 9f * unit * progress)
        drawRect(Brush.linearGradient(listOf(top, bottom)))
        drawCircle(Color.White.copy(alpha = .18f), 74f * unit, face)
        drawCircle(Color.White.copy(alpha = .24f), 60f * unit, face)
        drawCircle(frameColor.copy(alpha = .23f), 80f * unit, face, style = Stroke(unit))

        val edge = 55f * unit
        val tick = 12f * unit
        for (xSign in -1..1 step 2) {
            for (ySign in -1..1 step 2) {
                val corner = face + Offset(xSign * edge, ySign * edge)
                drawLine(frameColor, corner, corner - Offset(xSign * tick, 0f), 2f * unit, StrokeCap.Round)
                drawLine(frameColor, corner, corner - Offset(0f, ySign * tick), 2f * unit, StrokeCap.Round)
            }
            val spark = face + Offset(xSign * 109f * unit, y = (-11f * xSign - 8f * progress) * unit)
            val radius = (3.5f + 5f * progress) * unit
            drawLine(frameColor.copy(alpha = .65f), spark.copy(x = spark.x - radius), spark.copy(x = spark.x + radius), 2f * unit, StrokeCap.Round)
            drawLine(frameColor.copy(alpha = .65f), spark.copy(y = spark.y - radius), spark.copy(y = spark.y + radius), 2f * unit, StrokeCap.Round)
            drawCircle(frameColor.copy(alpha = .42f), 2.5f * unit, spark + Offset(xSign * 16f * unit, 21f * unit))
        }

        drawCircle(frameColor.copy(alpha = .24f), 43f * unit, face + Offset(0f, 5f * unit))
        drawCircle(
            Brush.linearGradient(
                listOf(skinTop, skinBottom),
                start = face - Offset(0f, 42f * unit),
                end = face + Offset(0f, 42f * unit)
            ),
            43f * unit,
            face
        )
        val features = Color(0xFF50363C)
        for (sign in -1..1 step 2) {
            val eye = face + Offset(sign * 14f * unit, -6f * unit)
            val eyeHeight = (2.5f + progress * 11.5f) * unit
            drawRoundRect(
                features,
                topLeft = eye - Offset(3f * unit, eyeHeight / 2),
                size = Size(6f * unit, eyeHeight),
                cornerRadius = CornerRadius(4f * unit)
            )
            if (progress > .1f) {
                drawCircle(Color.White.copy(alpha = progress * .9f), 1.1f * unit, eye - Offset(unit, 2.5f * unit))
            }
            drawOval(
                Color(0xFFE67D73).copy(alpha = progress * .8f),
                topLeft = face + Offset((sign * 24f - 6f) * unit, 6f * unit),
                size = Size(13f * unit, 7f * unit)
            )
        }
        val mouthWidth = (4f + 8f * progress) * unit
        val mouth = Path().apply {
            moveTo(face.x - mouthWidth, face.y + 11f * unit)
            quadraticTo(face.x, face.y + (12f + 22f * progress) * unit, face.x + mouthWidth, face.y + 11f * unit)
            quadraticTo(face.x, face.y + (10f + 4f * progress) * unit, face.x - mouthWidth, face.y + 11f * unit)
            close()
        }
        drawPath(mouth, features)
        drawPath(mouth, features, style = Stroke((2.2f - progress) * unit, cap = StrokeCap.Round))

        if (scan != null) {
            val y = face.y + (scan.value * 2f - 1f) * edge
            drawLine(frameColor.copy(alpha = .70f), Offset(face.x - edge, y), Offset(face.x + edge, y), 1.5f * unit, StrokeCap.Round)
        }
    }
}

@Preview(showBackground = true, widthDp = 380, heightDp = 800, locale = "zh-rCN")
@Composable
private fun FirstRunPreview() {
    FaceControlTheme { HomeScreen(Status.STOPPED, false, false, null, {}, {}) }
}

@Preview(showBackground = true, widthDp = 380, heightDp = 800, locale = "zh-rCN")
@Composable
private fun RunningPreview() {
    FaceControlTheme { HomeScreen(Status.RUNNING, true, true, null, {}, {}) }
}
