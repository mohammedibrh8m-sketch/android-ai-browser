package com.mohammedibrahim.ai.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mohammedibrahim.ai.MainViewModel
import com.mohammedibrahim.ai.R
import com.mohammedibrahim.ai.browser.ChromeLauncher
import com.mohammedibrahim.ai.capture.ProjectionPermissionActivity
import com.mohammedibrahim.ai.domain.Verdict

@Composable
fun DashboardScreen(vm: MainViewModel, modifier: Modifier, openTasks: () -> Unit) {
    val ctx = LocalContext.current
    val agent by vm.agent.collectAsStateWithLifecycle()
    val tasks by vm.tasks.collectAsStateWithLifecycle()
    val accessibility by vm.accessibility.collectAsStateWithLifecycle()
    val evidence by vm.evidenceReady.collectAsStateWithLifecycle()

    val completed = tasks.count { it.status == "COMPLETED" || it.status == "COMPLETED_NO_EVIDENCE" }
    val failed = tasks.count { it.status in setOf("FAILED", "BLOCKED_POLICY", "CANCELLED", "NEEDS_USER") }
    val withShots = tasks.filter { it.screenshotPath != null }
    val aiCloud = vm.settings.llmConfig() != null && vm.settings.allowPageToAi

    LazyColumn(modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Spacer(Modifier.height(12.dp)); Brand() }

        // Start / Stop
        item {
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PulseDot(agent.running)
                    Text(stringResource(if (agent.running) R.string.agent_running else R.string.agent_idle), fontWeight = FontWeight.SemiBold)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { vm.start() }, enabled = !agent.running, modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = Palette.Primary)
                    ) { Icon(Icons.Filled.PlayArrow, null); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.start_agent)) }
                    Button(
                        onClick = { vm.stop() }, enabled = agent.running, modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = Palette.Danger, contentColor = Palette.Bg)
                    ) { Icon(Icons.Filled.Close, null); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.stop_agent)) }
                }
            }
        }

        // Connection status
        item {
            Panel {
                PanelTitle(R.string.status_chrome)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip(stringResource(R.string.status_chrome), stringResource(if (vm.chromeInstalled) R.string.installed else R.string.not_installed), vm.chromeInstalled)
                    Chip(stringResource(R.string.status_accessibility), stringResource(if (accessibility) R.string.connected else R.string.not_connected), accessibility)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip(stringResource(R.string.status_evidence), stringResource(if (evidence) R.string.ready else R.string.not_granted), evidence)
                    Chip(stringResource(R.string.status_ai), stringResource(if (aiCloud) R.string.ai_cloud else R.string.ai_local), true)
                }
                FlowActions {
                    if (!accessibility) TextButton(onClick = { ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }) { Text(stringResource(R.string.enable_accessibility)) }
                    if (!evidence) TextButton(onClick = { ctx.startActivity(Intent(ctx, ProjectionPermissionActivity::class.java)) }) { Text(stringResource(R.string.grant_evidence)) }
                    TextButton(onClick = { ChromeLauncher.open(ctx, null) }) { Text(stringResource(R.string.open_chrome)) }
                }
            }
        }

        // Current task + AI thinking
        item {
            Panel {
                PanelTitle(R.string.current_task)
                Text(agent.taskText ?: stringResource(R.string.no_current_task), maxLines = 4, color = if (agent.taskText == null) Palette.Muted else Palette.Text)
                if (agent.taskText == null && tasks.none { it.status == "QUEUED" }) {
                    Text(stringResource(R.string.queue_empty), color = Palette.Muted, fontSize = 12.sp)
                    TextButton(onClick = openTasks) { Text(stringResource(R.string.add_task)) }
                }
            }
        }
        item {
            Panel {
                PanelTitle(R.string.ai_thinking)
                Text(stringResource(phaseRes(agent.phase)), color = Palette.Accent, fontWeight = FontWeight.Bold)
                if (agent.running) LinearProgressIndicator(Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)), color = Palette.Primary, trackColor = Palette.Surface2)
                if (agent.thought.isNotBlank()) Text(agent.thought, color = Palette.Muted, fontSize = 13.sp)
                agent.log.takeLast(5).forEach { Text("• $it", fontSize = 11.sp, color = Palette.Muted, maxLines = 2) }
            }
        }

        // Verification
        item {
            Panel {
                PanelTitle(R.string.verification)
                val v = agent.verification
                if (v == null) Text(stringResource(R.string.no_verification), color = Palette.Muted)
                else {
                    val c = when (v.verdict) { Verdict.VERIFIED -> Palette.Success; Verdict.FAILED -> Palette.Danger; else -> Palette.Warn }
                    Text("${stringResource(when (v.verdict) { Verdict.VERIFIED -> R.string.verdict_VERIFIED; Verdict.FAILED -> R.string.verdict_FAILED; else -> R.string.verdict_INCONCLUSIVE })} · ${(v.confidence * 100).toInt()}%",
                        color = c, fontWeight = FontWeight.Bold)
                    Text(v.summary, fontSize = 13.sp)
                    v.signals.forEach { Text("${if (it.passed) "✔" else "✘"} ${it.name}: ${it.detail}", fontSize = 11.sp, color = if (it.passed) Palette.Success else Palette.Danger) }
                }
            }
        }

        // Stats
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Stat(completed, stringResource(R.string.completed_tasks), Palette.Success, Modifier.weight(1f))
                Stat(failed, stringResource(R.string.failed_tasks), Palette.Danger, Modifier.weight(1f))
            }
        }

        // Evidence gallery preview
        item {
            Panel {
                PanelTitle(R.string.evidence_gallery)
                if (withShots.isEmpty()) Text(stringResource(R.string.no_evidence), color = Palette.Muted, fontSize = 12.sp)
                else LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(withShots.take(8), key = { it.id }) { t ->
                        val bmp = rememberBitmap(t.screenshotPath, 6)
                        if (bmp != null) Image(bmp, null, Modifier.height(140.dp).width(80.dp).clip(RoundedCornerShape(10.dp)), contentScale = ContentScale.Crop)
                    }
                }
            }
        }

        // History preview
        item {
            Panel {
                PanelTitle(R.string.task_history)
                if (tasks.isEmpty()) Text(stringResource(R.string.no_tasks), color = Palette.Muted)
                tasks.take(5).forEach {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(it.originalText, maxLines = 1, modifier = Modifier.weight(1f).padding(end = 8.dp), fontSize = 13.sp)
                        StatusBadge(it.status)
                    }
                }
            }
        }
        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun FlowActions(content: @Composable RowScope.() -> Unit) =
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp), content = content)
