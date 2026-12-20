package com.mohammedibrahim.ai

import android.app.Application
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mohammedibrahim.ai.browser.AgentAccessibilityService
import com.mohammedibrahim.ai.browser.ChromeLauncher
import com.mohammedibrahim.ai.capture.ScreenCaptureService
import com.mohammedibrahim.ai.data.AppSettings
import com.mohammedibrahim.ai.data.TaskEntity
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(private val app: Application) : AndroidViewModel(app) {
    private val c = (app as App).container

    val agent = c.orchestrator.state
    val tasks: StateFlow<List<TaskEntity>> = c.repo.all.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val accessibility: StateFlow<Boolean> = AgentAccessibilityService.connected
    val evidenceReady: StateFlow<Boolean> = ScreenCaptureService.ready

    var settings by mutableStateOf(c.settings.load()); private set
    var chromeInstalled by mutableStateOf(ChromeLauncher.isInstalled(app)); private set

    fun refresh() { chromeInstalled = ChromeLauncher.isInstalled(app) }

    fun start() = c.orchestrator.start()
    fun stop() = c.orchestrator.stop()

    fun addTask(text: String) { if (text.isNotBlank()) viewModelScope.launch { c.orchestrator.addTask(text) } }
    fun deleteTask(t: TaskEntity) { viewModelScope.launch { c.repo.delete(t) } }

    fun readFromChrome(onResult: (String?) -> Unit) {
        viewModelScope.launch { onResult(c.orchestrator.readInstructionsFromChrome()) }
    }

    fun saveSettings(s: AppSettings) {
        c.settings.save(s)
        settings = c.settings.load()
        AppCompatDelegate.setApplicationLocales(
            if (s.language == "system") LocaleListCompat.getEmptyLocaleList() else LocaleListCompat.forLanguageTags(s.language)
        )
    }
}
