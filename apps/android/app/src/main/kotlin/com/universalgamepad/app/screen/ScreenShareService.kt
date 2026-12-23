package com.universalgamepad.app.screen

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.SystemClock
import android.util.Base64
import android.util.DisplayMetrics
import android.view.Display
import android.widget.Toast
import com.universalgamepad.app.R
import com.universalgamepad.app.UniversalGamepadApp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.ByteArrayOutputStream

private const val CHANNEL_ID = "screen_share"
private const val NOTIFICATION_ID = 7
private const val ACTION_STOP = "com.universalgamepad.app.STOP_SCREEN_SHARE"
private const val EXTRA_CONSENT = "consent"
private const val LONG_SIDE = 960
private const val FRAME_GAP_MS = 200L
private const val REPEAT_MS = 2_000L

/** Sends pictures of this phone's screen to the PC while the user keeps it switched on. */
class ScreenShareService : Service() {

    private var projection: MediaProjection? = null
    private var display: VirtualDisplay? = null
    private var reader: ImageReader? = null
    private var thread: HandlerThread? = null
    private var handler: Handler? = null
    private var lastJpeg: String? = null
    private var lastSentAt = 0L
    private var warnedAt = -5_000L

    private val client get() = (application as UniversalGamepadApp).gamepadClient

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        @Suppress("DEPRECATION")
        val consent: Intent? = intent?.getParcelableExtra(EXTRA_CONSENT)
        if (intent?.action == ACTION_STOP || consent == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (projection != null) return START_NOT_STICKY

        // Android requires the notification to be up before the screen may be read.
        startForeground(NOTIFICATION_ID, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val granted = manager.getMediaProjection(Activity.RESULT_OK, consent)
        if (granted == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        val worker = HandlerThread("screen-share").apply { start() }
        val work = Handler(worker.looper)
        thread = worker
        handler = work
        projection = granted
        granted.registerCallback(
            object : MediaProjection.Callback() {
                override fun onStop() = stopSelf()
            },
            work,
        )

        val (width, height) = targetSize()
        val images = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
        reader = images
        display = granted.createVirtualDisplay(
            "phone-on-pc",
            width,
            height,
            resources.configuration.densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            images.surface,
            null,
            work,
        )
        sharing.value = true
        client.onPhoneScreenDenied = {
            Handler(mainLooper).post {
                Toast.makeText(this, "The PC stopped the screen view", Toast.LENGTH_LONG).show()
                stopSelf()
            }
        }
        client.onPhoneInput = { events ->
            // Nothing happens unless the user switched phone control on in Android's settings.
            Handler(mainLooper).post {
                if (!sharing.value) return@post
                val control = PhoneControlService.instance
                if (control != null) {
                    control.perform(events)
                } else if (SystemClock.elapsedRealtime() - warnedAt > 5_000) {
                    warnedAt = SystemClock.elapsedRealtime()
                    Toast.makeText(
                        this,
                        "PC clicked, but phone control is off. Turn it on in Accessibility settings",
                        Toast.LENGTH_LONG,
                    ).show()
                }
            }
        }
        work.post(::tick)
        return START_NOT_STICKY
    }

    private fun targetSize(): Pair<Int, Int> {
        // The newer WindowMetrics needs Android 11; this app also runs on Android 10.
        val size = DisplayMetrics()
        @Suppress("DEPRECATION")
        (getSystemService(Context.DISPLAY_SERVICE) as DisplayManager)
            .getDisplay(Display.DEFAULT_DISPLAY)
            .getRealMetrics(size)
        val scale = LONG_SIDE.toFloat() / maxOf(size.widthPixels, size.heightPixels, LONG_SIDE)
        return (size.widthPixels * scale).toInt() to (size.heightPixels * scale).toInt()
    }

    private fun tick() {
        val old = reader ?: return
        val (width, height) = targetSize()
        if (width != old.width || height != old.height) {
            // The phone was turned: change the picture to the new shape.
            val images = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
            display?.resize(width, height, resources.configuration.densityDpi)
            display?.surface = images.surface
            reader = images
            old.close()
        }
        val fresh = reader?.let(::readJpeg)
        if (fresh != null) lastJpeg = fresh
        val now = SystemClock.elapsedRealtime()
        // A still screen gives no new pictures, so repeat the last one for a PC that reconnected.
        if (fresh != null || now - lastSentAt >= REPEAT_MS) {
            lastJpeg?.let {
                client.sendPhoneScreen(it)
                lastSentAt = now
            }
        }
        handler?.postDelayed(::tick, FRAME_GAP_MS)
    }

    private fun readJpeg(images: ImageReader): String? {
        val image = images.acquireLatestImage() ?: return null
        return image.use {
            val plane = it.planes[0]
            // Rows can be wider than the picture, so copy them whole and then cut.
            val padded = Bitmap.createBitmap(plane.rowStride / plane.pixelStride, it.height, Bitmap.Config.ARGB_8888)
            padded.copyPixelsFromBuffer(plane.buffer)
            val picture = Bitmap.createBitmap(padded, 0, 0, it.width, it.height)
            val bytes = ByteArrayOutputStream()
            picture.compress(Bitmap.CompressFormat.JPEG, 50, bytes)
            Base64.encodeToString(bytes.toByteArray(), Base64.NO_WRAP)
        }
    }

    private fun notification(): Notification {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Screen sharing", NotificationManager.IMPORTANCE_LOW),
        )
        val stop = PendingIntent.getService(
            this,
            0,
            Intent(this, ScreenShareService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Sharing your phone screen with the PC")
            .setContentText("Tap to stop")
            .setContentIntent(stop)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        val wasSharing = sharing.value
        sharing.value = false
        client.onPhoneScreenDenied = null
        client.onPhoneInput = null
        // Stop the worker first, so no picture is sent after the "stopped" message.
        thread?.let {
            it.quit()
            it.join(1_000)
        }
        handler = null
        display?.release()
        reader?.close()
        reader = null
        projection?.stop()
        projection = null
        if (wasSharing) client.stopPhoneScreen()
        super.onDestroy()
    }

    companion object {
        private val sharing = MutableStateFlow(false)
        val isSharing: StateFlow<Boolean> = sharing.asStateFlow()

        /** [consent] is what Android returned when the user allowed screen capture. */
        fun start(context: Context, consent: Intent) {
            context.startForegroundService(
                Intent(context, ScreenShareService::class.java).putExtra(EXTRA_CONSENT, consent),
            )
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, ScreenShareService::class.java))
        }
    }
}
