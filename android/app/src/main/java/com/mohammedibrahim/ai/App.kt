package com.mohammedibrahim.ai

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import androidx.room.Room
import com.mohammedibrahim.ai.agent.AgentOrchestrator
import com.mohammedibrahim.ai.ai.TaskUnderstandingEngine
import com.mohammedibrahim.ai.ai.VisualUnderstandingEngine
import com.mohammedibrahim.ai.browser.ActionExecutor
import com.mohammedibrahim.ai.browser.PageReader
import com.mohammedibrahim.ai.capture.EvidenceCapturer
import com.mohammedibrahim.ai.data.AppDatabase
import com.mohammedibrahim.ai.data.SettingsStore
import com.mohammedibrahim.ai.data.TaskRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Manual dependency container: small app, no DI framework needed. */
class AppContainer(app: Application) {
    val db = Room.databaseBuilder(app, AppDatabase::class.java, "mi_ai.db").build()
    val repo = TaskRepository(db.tasks())
    val settings = SettingsStore(app)
    val reader = PageReader()
    val executor = ActionExecutor(app, reader)
    val capturer = EvidenceCapturer(app)
    val visual = VisualUnderstandingEngine()
    val understanding = TaskUnderstandingEngine()
    val orchestrator = AgentOrchestrator(app, repo, settings, reader, executor, capturer, understanding, visual)
}

class App : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH_AGENT, "Agent", NotificationManager.IMPORTANCE_LOW))
        nm.createNotificationChannel(NotificationChannel(CH_CAPTURE, "Evidence permission", NotificationManager.IMPORTANCE_LOW))
        nm.createNotificationChannel(NotificationChannel(CH_GRANT, "Evidence request", NotificationManager.IMPORTANCE_HIGH))
        CoroutineScope(Dispatchers.IO).launch { container.repo.closeOrphans() }
    }

    companion object {
        const val CH_AGENT = "agent"
        const val CH_CAPTURE = "capture"
        const val CH_GRANT = "grant"
    }
}
