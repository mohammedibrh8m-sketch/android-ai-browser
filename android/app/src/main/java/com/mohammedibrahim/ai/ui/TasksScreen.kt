package com.mohammedibrahim.ai.ui

import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mohammedibrahim.ai.MainViewModel
import com.mohammedibrahim.ai.R
import com.mohammedibrahim.ai.data.TaskEntity

@Composable
fun TasksScreen(vm: MainViewModel, draft: String, onDraft: (String) -> Unit, modifier: Modifier) {
    val tasks by vm.tasks.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    var selected by remember { mutableStateOf<TaskEntity?>(null) }
    var reading by remember { mutableStateOf(false) }

    LazyColumn(modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Spacer(Modifier.height(12.dp))
            Panel {
                PanelTitle(R.string.add_task)
                OutlinedTextField(
                    value = draft, onValueChange = onDraft, modifier = Modifier.fillMaxWidth(), minLines = 3,
                    placeholder = { Text(stringResource(R.string.task_hint)) }
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { vm.addTask(draft); onDraft("") }, enabled = draft.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = Palette.Primary)) { Text(stringResource(R.string.add)) }
                    OutlinedButton(onClick = {
                        reading = true
                        vm.readFromChrome { text ->
                            reading = false
                            if (text == null) Toast.makeText(ctx, R.string.read_failed, Toast.LENGTH_LONG).show() else onDraft(text)
                        }
                    }, enabled = !reading) { Text(stringResource(R.string.read_from_page)) }
                }
            }
        }
        item { PanelTitle(R.string.task_history) }
        if (tasks.isEmpty()) item { Text(stringResource(R.string.no_tasks), color = Palette.Muted) }
        items(tasks, key = { it.id }) { t ->
            Panel(Modifier.clickable { selected = t }) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    StatusBadge(t.status)
                    Text(formatTime(t.completedAt ?: t.createdAt), color = Palette.Muted, fontSize = 11.sp)
                }
                Text(t.originalText, maxLines = 3, fontSize = 14.sp)
                t.error?.let { Text(it, color = Palette.Warn, fontSize = 12.sp, maxLines = 2) }
            }
        }
        item { Spacer(Modifier.height(12.dp)) }
    }

    selected?.let { t ->
        AlertDialog(
            onDismissRequest = { selected = null },
            containerColor = Palette.Surface,
            confirmButton = { TextButton(onClick = { selected = null }) { Text(stringResource(R.string.close)) } },
            dismissButton = { TextButton(onClick = { vm.deleteTask(t); selected = null }) { Text(stringResource(R.string.delete), color = Palette.Danger) } },
            title = { StatusBadge(t.status) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Section(R.string.original_task, t.originalText)
                    Section(R.string.interpretation, t.interpretation)
                    t.error?.let { Section(R.string.error_info, it) }
                    t.verification?.let { Section(R.string.verification, it) }
                    Section(R.string.completed_at, formatTime(t.completedAt))
                    Section(R.string.step_log, t.stepLog)
                    val bmp = rememberBitmap(t.screenshotPath, 3)
                    if (bmp != null) Image(bmp, null, Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.FillWidth)
                }
            }
        )
    }
}

@Composable
private fun Section(title: Int, body: String) {
    if (body.isBlank()) return
    Text(stringResource(title), color = Palette.Accent, fontSize = 11.sp)
    Text(body, fontSize = 12.sp)
}
