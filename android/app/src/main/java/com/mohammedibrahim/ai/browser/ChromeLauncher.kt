package com.mohammedibrahim.ai.browser

import android.content.Context
import android.content.Intent
import android.net.Uri

/** Opens/brings Google Chrome to the front with plain Intents. Chrome is never replaced by a WebView. */
object ChromeLauncher {
    const val PKG = "com.android.chrome"

    fun isInstalled(ctx: Context): Boolean =
        runCatching { ctx.packageManager.getPackageInfo(PKG, 0); true }.getOrDefault(false)

    /** [url] null/blank = just bring Chrome to the foreground. */
    fun open(ctx: Context, url: String?): Boolean {
        val intent = if (url.isNullOrBlank()) ctx.packageManager.getLaunchIntentForPackage(PKG)
        else Intent(Intent.ACTION_VIEW, Uri.parse(url)).setPackage(PKG)
        intent ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        // The accessibility service context is the most reliable one for launching from the background.
        val launcher: Context = AgentAccessibilityService.instance ?: ctx
        return runCatching { launcher.startActivity(intent); true }.getOrDefault(false)
    }
}
