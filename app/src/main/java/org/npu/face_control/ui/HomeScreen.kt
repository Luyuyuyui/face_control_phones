package org.npu.face_control.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.npu.face_control.FaceControlForegroundService.Status
import org.npu.face_control.ui.theme.FaceControlTheme

@Composable
fun HomeScreen(
    status: Status,
    hasCamera: Boolean,
    hasAccessibility: Boolean,
    message: String?,
    onPrimaryAction: () -> Unit,
    onSettings: () -> Unit
) {
    val starting = status == Status.STARTING
    val running = status == Status.RUNNING
    val paused = status == Status.PAUSED
    val ready = hasCamera && hasAccessibility
    val colors = MaterialTheme.colorScheme
    val statusLabel = when {
        starting -> "正在连接相机"
        running -> "面控已开启"
        paused -> "面控已暂停"
        status == Status.FAILED -> "启动失败"
        ready -> "已准备好"
        else -> "首次设置"
    }
    val statusColor = when {
        running || (ready && status == Status.STOPPED) -> colors.tertiary
        status == Status.FAILED -> colors.error
        else -> colors.primary
    }
    val action = when {
        starting -> "取消启动"
        running || paused -> "停止面控"
        !hasCamera -> "允许使用相机"
        !hasAccessibility -> "开启无障碍服务"
        status == Status.FAILED -> "重新启动"
        else -> "开始面控"
    }
    val detail = message ?: when (status) {
        Status.STARTING -> "请稍等，正在打开前置相机。"
        Status.RUNNING -> "现在可以切到其他 App。用完回来点「停止面控」。"
        Status.FAILED -> "请检查系统相机开关，关闭正在使用相机的 App 后重试。"
        Status.PAUSED -> "连续抬头、低头各两次可恢复面控。也可以在这里停止。"
        Status.STOPPED -> null
    }

    Surface(modifier = Modifier.fillMaxSize(), color = colors.background) {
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
                    Text("FaceControl", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    FilledTonalButton(onClick = onSettings) { Text("手势设置") }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("双手正忙，也能用手机", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        "转头或点头滑动页面，进入准心后用双眨眼点击。",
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

                if (detail != null) {
                    Text(
                        detail,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (status == Status.FAILED) colors.error else colors.onSurfaceVariant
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
            PermissionStep("1", "前置相机", "在手机上识别面部动作", hasCamera)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            PermissionStep("2", "无障碍服务", "在其他 App 点击、滑动和显示准心", hasAccessibility)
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
            if (ready) "已开启" else "待开启",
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
    val top = if (dark) Color(0xFF522D29) else Color(0xFFFFD8BD)
    val rest = if (dark) Color(0xFF62402B) else Color(0xFFFFE9C1)
    val bottom by animateColorAsState(
        if (status == Status.RUNNING) {
            if (dark) Color(0xFF424A33) else Color(0xFFE3EBCB)
        } else rest,
        animationSpec = tween(480),
        label = "illustration background"
    )
    val frameColor = if (dark) Color(0xFFF1C0A6) else Color(0xFF98583F)

    Canvas(modifier) {
        val unit = size.minDimension / 200f
        val face = Offset(center.x, size.height * .47f - 4f * unit * progress)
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
            val spark = face + Offset(xSign * 112f * unit, y = -17f * xSign * unit)
            val radius = 7f * unit
            drawLine(frameColor.copy(alpha = .65f), spark.copy(x = spark.x - radius), spark.copy(x = spark.x + radius), 2f * unit, StrokeCap.Round)
            drawLine(frameColor.copy(alpha = .65f), spark.copy(y = spark.y - radius), spark.copy(y = spark.y + radius), 2f * unit, StrokeCap.Round)
            drawCircle(frameColor.copy(alpha = .42f), 2.5f * unit, spark + Offset(xSign * 16f * unit, 21f * unit))
        }

        drawCircle(Color(0xFFC2684D).copy(alpha = .24f), 43f * unit, face + Offset(0f, 5f * unit))
        drawCircle(
            Brush.linearGradient(
                listOf(Color(0xFFFFE5B0), Color(0xFFFFAA86)),
                start = face - Offset(0f, 42f * unit),
                end = face + Offset(0f, 42f * unit)
            ),
            43f * unit,
            face
        )
        val features = Color(0xFF62342C)
        for (sign in -1..1 step 2) {
            val eye = face + Offset(sign * 14f * unit, -5f * unit)
            drawRoundRect(
                features,
                topLeft = eye - Offset(2.5f * unit, (5.5f - progress) * unit),
                size = Size(5f * unit, (11f - 2f * progress) * unit),
                cornerRadius = CornerRadius(3f * unit)
            )
            drawOval(
                Color(0xFFE67D73).copy(alpha = .65f),
                topLeft = face + Offset((sign * 24f - 6f) * unit, 7f * unit),
                size = Size(12f * unit, 6f * unit)
            )
        }
        val smile = Path().apply {
            moveTo(face.x - 9f * unit, face.y + 10f * unit)
            quadraticTo(face.x, face.y + (20f + 7f * progress) * unit, face.x + 9f * unit, face.y + 10f * unit)
        }
        drawPath(smile, features, style = Stroke(2.8f * unit, cap = StrokeCap.Round))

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
