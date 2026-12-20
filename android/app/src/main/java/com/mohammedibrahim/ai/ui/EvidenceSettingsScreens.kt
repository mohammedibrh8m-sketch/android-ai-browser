package com.mohammedibrahim.ai.ui

import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mohammedibrahim.ai.MainViewModel
import com.mohammedibrahim.ai.R
import com.mohammedibrahim.ai.data.TaskEntity

@Composable
fun EvidenceScreen(vm: MainViewModel, modifier: Modifier) {
    val tasks by vm.tasks.collectAsStateWithLifecycle()
    val shots = tasks.filter { it.screenshotPath != null }
    var open by remember { mutableStateOf<TaskEntity?>(null) }

    Column(modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Brand()
        PanelTitle(R.string.evidence_gallery)
        if (shots.isEmpty()) Text(stringResource(R.string.no_evidence), color = Palette.Muted)
        LazyVerticalGrid(GridCells.Fixed(2), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(shots, key = { it.id }) { t ->
                Column(Modifier.clickable { open = t }) {
                    val bmp = rememberBitmap(t.screenshotPath, 4)
                    if (bmp != null) Image(bmp, null, Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(14.dp)), contentScale = ContentScale.Crop)
                    Text(t.originalText, maxLines = 1, fontSize = 12.sp)
                    Text(formatTime(t.completedAt), color = Palette.Muted, fontSize = 10.sp)
                }
            }
        }
    }
    open?.let { t ->
        AlertDialog(
            onDismissRequest = { open = null }, containerColor = Palette.Surface,
            confirmButton = { TextButton(onClick = { open = null }) { Text(stringResource(R.string.close)) } },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val bmp = rememberBitmap(t.screenshotPath, 2)
                    if (bmp != null) Image(bmp, null, Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.FillWidth)
                    Text(t.originalText, fontSize = 13.sp)
                    t.verification?.let { Text(it, fontSize = 11.sp, color = Palette.Muted) }
                }
            }
        )
    }
}

@Composable
fun SettingsScreen(vm: MainViewModel, modifier: Modifier) {
    val ctx = LocalContext.current
    var s by remember { mutableStateOf(vm.settings) }
    val saved = stringResource(R.string.saved)

    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Brand()
        Text(stringResource(R.string.settings_title), fontSize = 20.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)

        Panel {
            PanelTitle(R.string.language)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("system" to R.string.lang_system, "en" to R.string.lang_en, "ar" to R.string.lang_ar).forEach { (code, label) ->
                    FilterChip(selected = s.language == code, onClick = { s = s.copy(language = code) }, label = { Text(stringResource(label)) })
                }
            }
        }
        Panel {
            PanelTitle(R.string.section_ai)
            Field(R.string.api_base_url, s.apiBaseUrl, KeyboardType.Uri) { s = s.copy(apiBaseUrl = it) }
            Field(R.string.api_key, s.apiKey, KeyboardType.Password, secret = true) { s = s.copy(apiKey = it) }
            Field(R.string.model, s.model) { s = s.copy(model = it) }
            Toggle(R.string.allow_page_to_ai, R.string.allow_page_to_ai_desc, s.allowPageToAi) { s = s.copy(allowPageToAi = it) }
        }
        Panel {
            PanelTitle(R.string.section_agent)
            Toggle(R.string.strict_verification, R.string.strict_verification_desc, s.strictVerification) { s = s.copy(strictVerification = it) }
            Field(R.string.max_steps, s.maxSteps.toString(), KeyboardType.Number) { s = s.copy(maxSteps = it.toIntOrNull() ?: s.maxSteps) }
            Field(R.string.start_url, s.startUrl, KeyboardType.Uri) { s = s.copy(startUrl = it) }
            Field(R.string.section_label, s.sectionLabel) { s = s.copy(sectionLabel = it) }
        }
        Button(onClick = { vm.saveSettings(s); Toast.makeText(ctx, saved, Toast.LENGTH_SHORT).show() }, modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Palette.Primary)) { Text(stringResource(R.string.save)) }
        Text(stringResource(R.string.privacy_note), color = Palette.Muted, fontSize = 12.sp)
    }
}

@Composable
private fun Field(label: Int, value: String, type: KeyboardType = KeyboardType.Text, secret: Boolean = false, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(stringResource(label)) }, singleLine = true,
        modifier = Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions(keyboardType = type),
        visualTransformation = if (secret) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None
    )
}

@Composable
private fun Toggle(title: Int, desc: Int, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(title), fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
            Text(stringResource(desc), color = Palette.Muted, fontSize = 12.sp)
        }
        Switch(checked = value, onCheckedChange = onChange)
    }
}
