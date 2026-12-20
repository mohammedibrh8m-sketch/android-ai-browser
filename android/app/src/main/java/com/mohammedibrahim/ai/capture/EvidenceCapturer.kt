package com.mohammedibrahim.ai.capture

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.mohammedibrahim.ai.App
import com.mohammedibrahim.ai.R
import com.mohammedibrahim.ai.ai.VerifiedProof
import com.mohammedibrahim.ai.browser.AgentAccessibilityService
import com.mohammedibrahim.ai.domain.Verdict
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

/**
 * Final-evidence gateway. There is exactly one way to produce a screenshot: [capture], which requires a
 * [VerifiedProof] (only issued for a VERIFIED result). Nothing else in the app touches MediaProjection.
 * Files go to app-private storage (not the public gallery).
 */
class EvidenceCapturer(private val app: Context) {

    val dir: File get() = File(app.filesDir, "evidence").also { it.mkdirs() }

    /**
     * Makes sure a MediaProjection grant exists. If not, asks the user via a notification (tap-exempt from
     * background-launch limits) and a best-effort direct launch, then waits up to [timeoutMs].
     */
    suspend fun ensureGrant(timeoutMs: Long): Boolean {
        if (ScreenCaptureService.ready.value) return true
        val intent = Intent(app, ProjectionPermissionActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val pi = PendingIntent.getActivity(app, 7, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val nm = app.getSystemService(NotificationManager::class.java)
        nm.notify(NOTIF_ID, NotificationCompat.Builder(app, App.CH_GRANT)
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .setContentTitle(app.getString(R.string.notif_grant_title))
            .setContentText(app.getString(R.string.notif_grant_text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pi).setAutoCancel(true).build())
        runCatching { (AgentAccessibilityService.instance ?: app).startActivity(intent) }
        val ok = withTimeoutOrNull(timeoutMs) { ScreenCaptureService.ready.first { it } } == true
        nm.cancel(NOTIF_ID)
        return ok
    }

    /** One screenshot of the current screen, only with proof of verified completion. */
    suspend fun capture(target: File, proof: VerifiedProof): Boolean {
        require(proof.result.verdict == Verdict.VERIFIED) { "Screenshots require a VERIFIED result" }
        val svc = ScreenCaptureService.instance ?: return false
        return svc.captureOnce(target)
    }

    private companion object { const val NOTIF_ID = 77 }
}
