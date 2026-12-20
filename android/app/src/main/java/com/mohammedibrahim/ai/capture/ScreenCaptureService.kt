package com.mohammedibrahim.ai.capture

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.mohammedibrahim.ai.App
import com.mohammedibrahim.ai.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Holds a MediaProjection grant in an IDLE state.
 *
 *  - Granting permission creates NO VirtualDisplay and records NOTHING.
 *  - A VirtualDisplay + ImageReader exist only inside [captureOnce], for roughly half a second, and are
 *    released before it returns.
 *  - On Android 14+ a projection token can be used for only one VirtualDisplay, so the grant is dropped
 *    after the single capture and a fresh consent is requested for the next verified task.
 *
 * [captureOnce] is private to this package-level flow: only [EvidenceCapturer.capture], which demands a
 * VerifiedProof, calls it.
 */
class ScreenCaptureService : Service() {

    private var projection: MediaProjection? = null
    private val main = Handler(Looper.getMainLooper())

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val code = intent?.getIntExtra(EXTRA_CODE, 0) ?: 0
        val data: Intent? = if (Build.VERSION.SDK_INT >= 33) intent?.getParcelableExtra(EXTRA_DATA, Intent::class.java)
        else @Suppress("DEPRECATION") intent?.getParcelableExtra(EXTRA_DATA)
        if (data == null || code == 0) { stopSelf(); return START_NOT_STICKY }

        val notif = NotificationCompat.Builder(this, App.CH_CAPTURE)
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .setContentTitle(getString(R.string.notif_capture_title))
            .setContentText(getString(R.string.notif_capture_text))
            .setOngoing(true).build()
        // Must be foreground with the mediaProjection type BEFORE getMediaProjection() on Android 10+.
        ServiceCompat.startForeground(this, 41, notif,
            if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION else 0)

        val mpm = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        projection = mpm.getMediaProjection(code, data)
        projection?.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() { projection = null; release() }
        }, main)
        instance = this
        _ready.value = true
        return START_NOT_STICKY
    }

    suspend fun captureOnce(target: File): Boolean {
        val mp = projection ?: return false
        val dm = resources.displayMetrics
        val w = dm.widthPixels
        val h = dm.heightPixels
        val reader = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 2)
        var display: android.hardware.display.VirtualDisplay? = null
        return try {
            display = mp.createVirtualDisplay("evidence-once", w, h, dm.densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader.surface, null, main)
            delay(450) // let the first frames of the real screen arrive
            var image: android.media.Image? = null
            var tries = 0
            while (image == null && tries < 25) { // bounded: max ~2.5 s
                image = reader.acquireLatestImage()
                if (image == null) { delay(100); tries++ }
            }
            val frame = image ?: return false
            val ok = withContext(Dispatchers.IO) {
                frame.use { img ->
                    val plane = img.planes[0]
                    val rowPadding = plane.rowStride - plane.pixelStride * w
                    val bmp = Bitmap.createBitmap(w + rowPadding / plane.pixelStride, h, Bitmap.Config.ARGB_8888)
                    bmp.copyPixelsFromBuffer(plane.buffer)
                    val cropped = Bitmap.createBitmap(bmp, 0, 0, w, h)
                    target.parentFile?.mkdirs()
                    target.outputStream().use { cropped.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    target.length() > 0
                }
            }
            ok
        } catch (e: Exception) {
            false
        } finally {
            display?.release()
            reader.close()
            if (Build.VERSION.SDK_INT >= 34) main.post { release() } // token is spent on Android 14+
        }
    }

    private fun release() {
        runCatching { projection?.stop() }
        projection = null
        instance = null
        _ready.value = false
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        instance = null
        _ready.value = false
        super.onDestroy()
    }

    companion object {
        private const val EXTRA_CODE = "code"
        private const val EXTRA_DATA = "data"

        @Volatile
        var instance: ScreenCaptureService? = null
            private set
        private val _ready = MutableStateFlow(false)
        val ready: StateFlow<Boolean> = _ready

        fun start(ctx: Context, resultCode: Int, data: Intent) {
            ctx.startForegroundService(Intent(ctx, ScreenCaptureService::class.java)
                .putExtra(EXTRA_CODE, resultCode).putExtra(EXTRA_DATA, data))
        }

        fun stop(ctx: Context) {
            ctx.stopService(Intent(ctx, ScreenCaptureService::class.java))
        }
    }
}
