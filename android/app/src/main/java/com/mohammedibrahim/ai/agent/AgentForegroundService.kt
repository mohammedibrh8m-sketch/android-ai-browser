package com.mohammedibrahim.ai.agent

import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.mohammedibrahim.ai.App
import com.mohammedibrahim.ai.MainActivity
import com.mohammedibrahim.ai.R

/** Keeps the process alive while the agent works in Chrome. Shows a visible notification, does no work itself. */
class AgentForegroundService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(this, App.CH_AGENT)
            .setSmallIcon(android.R.drawable.ic_menu_manage)
            .setContentTitle(getString(R.string.notif_agent_title))
            .setContentText(getString(R.string.notif_agent_text))
            .setContentIntent(open).setOngoing(true).build()
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        else ServiceInfo.FOREGROUND_SERVICE_TYPE_MANIFEST
        ServiceCompat.startForeground(this, 40, n, type)
        return START_NOT_STICKY
    }

    companion object {
        private const val ACTION_STOP = "stop"
        fun start(ctx: Context) { ctx.startForegroundService(Intent(ctx, AgentForegroundService::class.java)) }
        fun stop(ctx: Context) { ctx.stopService(Intent(ctx, AgentForegroundService::class.java)) }
    }
}
