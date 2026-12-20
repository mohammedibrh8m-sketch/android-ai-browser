package com.mohammedibrahim.ai.ui

import android.graphics.BitmapFactory
import androidx.annotation.StringRes
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mohammedibrahim.ai.R
import com.mohammedibrahim.ai.agent.AgentPhase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Palette {
    val Bg = Color(0xFF0B0F1A)
    val Surface = Color(0xFF121829)
    val Surface2 = Color(0xFF1A2236)
    val Border = Color(0xFF263149)
    val Primary = Color(0xFF7C5CFF)
    val Accent = Color(0xFF22D3EE)
    val Success = Color(0xFF34D399)
    val Danger = Color(0xFFF87171)
    val Warn = Color(0xFFFBBF24)
    val Text = Color(0xFFF3F4F6)
    val Muted = Color(0xFF9CA3AF)
}

private val scheme = darkColorScheme(
    primary = Palette.Primary, secondary = Palette.Accent, background = Palette.Bg, surface = Palette.Surface,
    onPrimary = Color.White, onBackground = Palette.Text, onSurface = Palette.Text, error = Palette.Danger,
    surfaceVariant = Palette.Surface2, onSurfaceVariant = Palette.Muted, outline = Palette.Border
)

@Composable
fun AppTheme(content: @Composable () -> Unit) = MaterialTheme(colorScheme = scheme, content = content)

@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth()
            .background(Palette.Surface, RoundedCornerShape(20.dp))
            .border(1.dp, Palette.Border, RoundedCornerShape(20.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp), content = content
    )
}

@Composable
fun PanelTitle(@StringRes res: Int) =
    Text(androidx.compose.ui.res.stringResource(res).uppercase(), color = Palette.Muted, fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold, letterSpacing = 1.2.sp)

@Composable
fun Brand() {
    Column {
        Text(
            androidx.compose.ui.res.stringResource(R.string.app_name),
            style = MaterialTheme.typography.headlineMedium.copy(
                brush = Brush.linearGradient(listOf(Palette.Primary, Palette.Accent)),
                fontStyle = FontStyle.Italic, fontWeight = FontWeight.ExtraBold
            )
        )
        Text(androidx.compose.ui.res.stringResource(R.string.tagline), color = Palette.Muted, fontSize = 13.sp)
    }
}

@Composable
fun PulseDot(active: Boolean, color: Color = Palette.Success) {
    val t = rememberInfiniteTransition(label = "pulse")
    val a by t.animateFloat(0.3f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "a")
    Box(Modifier.size(10.dp).alpha(if (active) a else 1f).background(if (active) color else Palette.Muted, CircleShape))
}

@Composable
fun Chip(label: String, value: String, ok: Boolean) {
    Row(
        Modifier.background(Palette.Surface2, RoundedCornerShape(14.dp))
            .border(1.dp, if (ok) Palette.Success.copy(alpha = .5f) else Palette.Border, RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(Modifier.size(8.dp).background(if (ok) Palette.Success else Palette.Warn, CircleShape))
        Column {
            Text(label, color = Palette.Muted, fontSize = 10.sp)
            Text(value, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
fun Stat(value: Int, label: String, color: Color, modifier: Modifier = Modifier) {
    Column(modifier.background(Palette.Surface, RoundedCornerShape(18.dp)).border(1.dp, Palette.Border, RoundedCornerShape(18.dp)).padding(16.dp)) {
        Text(value.toString(), color = color, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold)
        Text(label, color = Palette.Muted, fontSize = 12.sp)
    }
}

@StringRes
fun statusRes(status: String): Int = when (status) {
    "QUEUED" -> R.string.status_QUEUED
    "ANALYZING" -> R.string.status_ANALYZING
    "RUNNING" -> R.string.status_RUNNING
    "VERIFYING" -> R.string.status_VERIFYING
    "COMPLETED" -> R.string.status_COMPLETED
    "COMPLETED_NO_EVIDENCE" -> R.string.status_COMPLETED_NO_EVIDENCE
    "BLOCKED_POLICY" -> R.string.status_BLOCKED_POLICY
    "NEEDS_USER" -> R.string.status_NEEDS_USER
    "CANCELLED" -> R.string.status_CANCELLED
    else -> R.string.status_FAILED
}

fun statusColor(status: String): Color = when (status) {
    "COMPLETED" -> Palette.Success
    "COMPLETED_NO_EVIDENCE", "NEEDS_USER", "QUEUED" -> Palette.Warn
    "RUNNING", "ANALYZING", "VERIFYING" -> Palette.Accent
    else -> Palette.Danger
}

@StringRes
fun phaseRes(p: AgentPhase): Int = when (p) {
    AgentPhase.IDLE -> R.string.phase_IDLE
    AgentPhase.PRECHECK -> R.string.phase_PRECHECK
    AgentPhase.UNDERSTANDING -> R.string.phase_UNDERSTANDING
    AgentPhase.READING -> R.string.phase_READING
    AgentPhase.PLANNING -> R.string.phase_PLANNING
    AgentPhase.ACTING -> R.string.phase_ACTING
    AgentPhase.WAITING -> R.string.phase_WAITING
    AgentPhase.VERIFYING -> R.string.phase_VERIFYING
    AgentPhase.REQUESTING_EVIDENCE -> R.string.phase_REQUESTING_EVIDENCE
    AgentPhase.CAPTURING -> R.string.phase_CAPTURING
    AgentPhase.NEEDS_USER -> R.string.phase_NEEDS_USER
}

@Composable
fun StatusBadge(status: String) {
    val c = statusColor(status)
    Text(
        androidx.compose.ui.res.stringResource(statusRes(status)), color = c, fontSize = 11.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.background(c.copy(alpha = .14f), RoundedCornerShape(10.dp)).padding(horizontal = 10.dp, vertical = 4.dp)
    )
}

@Composable
fun rememberBitmap(path: String?, sample: Int): ImageBitmap? {
    val state = produceState<ImageBitmap?>(null, path, sample) {
        value = withContext(Dispatchers.IO) {
            path?.let { p ->
                BitmapFactory.decodeFile(p, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
            }
        }
    }
    return state.value
}

fun formatTime(ms: Long?): String =
    if (ms == null) "—" else SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(ms))
