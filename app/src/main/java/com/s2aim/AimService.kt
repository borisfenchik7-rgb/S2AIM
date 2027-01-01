package com.s2aim

import android.app.Service
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.IBinder
import android.util.DisplayMetrics
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.view.WindowManager
import org.tensorflow.lite.support.image.TensorImage
import org.tensorflow.lite.task.core.BaseOptions
import org.tensorflow.lite.task.vision.detector.Detection
import org.tensorflow.lite.task.vision.detector.ObjectDetector

class AimService : Service() {

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var detector: ObjectDetector? = null

    private val SCALE = 0.5
    private val PERSON_CLASS = "person"

    private var aimEnabled = true
    private var fireEnabled = false
    private var fireHoldMs = 500L

    private val FIRE_X_FRAC = 0.15f
    private val FIRE_Y_FRAC = 0.15f
    private val AIM_ZONE_FRAC = 0.05f

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val resultCode = intent?.getIntExtra("resultCode", -1) ?: return START_NOT_STICKY
        val data = intent.getParcelableExtra<Intent>("data") ?: return START_NOT_STICKY

        val notification = buildNotification()
if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
    startForeground(1, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
} else {
    startForeground(1, notification)
}

val manager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        mediaProjection = manager.getMediaProjection(resultCode, data)

        val metrics = DisplayMetrics()
        val wm = getSystemService(WINDOW_SERVICE) as WindowManager
        wm.defaultDisplay.getRealMetrics(metrics)

        val w = (metrics.widthPixels * SCALE).toInt()
        val h = (metrics.heightPixels * SCALE).toInt()

        val options = ObjectDetector.ObjectDetectorOptions.builder()
            .setMaxResults(5)
            .setScoreThreshold(0.5f)
            .setBaseOptions(BaseOptions.builder().setNumThreads(4).build())
            .build()

        detector = try {
            ObjectDetector.createFromFileAndOptions(this, "efficientdet_lite0.tflite", options)
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }

        imageReader = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 2)
        virtualDisplay = mediaProjection?.createVirtualDisplay(
            "S2Aim", w, h, metrics.densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, imageReader?.surface, null, null
        )

        imageReader?.setOnImageAvailableListener({ reader ->
            val image = reader.acquireLatestImage() ?: return@setOnImageAvailableListener
            val plane = image.planes[0]
            val buffer = plane.buffer
            val bitmap = Bitmap.createBitmap(image.width, image.height, Bitmap.Config.ARGB_8888)
            bitmap.copyPixelsFromBuffer(buffer)
            image.close()

            processFrame(bitmap, w, h, metrics.widthPixels, metrics.heightPixels)
        }, null)

        return START_STICKY
    }

    private fun processFrame(bitmap: Bitmap, w: Int, h: Int, realW: Int, realH: Int) {
        val prefs = getSharedPreferences("s2aim", MODE_PRIVATE)
        aimEnabled = prefs.getBoolean("aim", true)
        fireEnabled = prefs.getBoolean("fire", false)
        fireHoldMs = prefs.getInt("fire_hold", 500).toLong()

        if (!aimEnabled && !fireEnabled) return
        val det = detector ?: return
        val tensorImage = TensorImage.fromBitmap(bitmap)

        val results: List<Detection> = try {
            det.detect(tensorImage)
        } catch (e: Exception) {
            return
        }

        var best: Detection? = null
        var bestScore = 0f
        val screenCx = w / 2f
        val screenCy = h / 2f

      for (r in results) {
            val category = r.categories.firstOrNull() ?: continue
            if (category.label != PERSON_CLASS) continue
            if (category.score < 0.5f) continue

            val box = r.boundingBox
            val cx = box.centerX()
            val cy = box.centerY()
            val dist = Math.hypot((cx - screenCx).toDouble(), (cy - screenCy).toDouble()).toFloat()
val score = category.score / (1f + dist / 100f)

            if (score > bestScore) {
                bestScore = score
                best = r
            }
        }

        if (best != null) {
            val box = best.boundingBox
            val targetX = box.centerX()
            val targetY = box.top + box.height() * 0.25f

            val realTx = (targetX / SCALE).toFloat()
val realTy = (targetY / SCALE).toFloat()
val realScreenCx = (screenCx / SCALE).toFloat()
val realScreenCy = (screenCy / SCALE).toFloat()

            val dx = (realTx - realScreenCx).toFloat()
val dy = (realTy - realScreenCy).toFloat()

val distToCenter = Math.hypot(dx.toDouble(), dy.toDouble()).toFloat()
val aimZonePx = realW * AIM_ZONE_FRAC

            if (aimEnabled && distToCenter > aimZonePx) {
                AimAccessibilityService.instance?.swipe(
                    realScreenCx, realScreenCy,
                    realScreenCx + dx * 0.65f, realScreenCy + dy * 0.65f,
                    40
                )
            }

            if (fireEnabled && distToCenter <= aimZonePx) {
                val fireX = realW * FIRE_X_FRAC
                val fireY = realH * FIRE_Y_FRAC
                AimAccessibilityService.instance?.hold(fireX, fireY, fireHoldMs)
            }
        }
    }

    override fun onDestroy() {
        virtualDisplay?.release()
        imageReader?.close()
        mediaProjection?.stop()
        detector?.close()
        super.onDestroy()
    }

    private fun buildNotification(): Notification {
    val channelId = "s2aim_channel"
    val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val channel = NotificationChannel(
            channelId,
            "S2Aim",
            NotificationManager.IMPORTANCE_LOW
        )
        manager.createNotificationChannel(channel)
    }
    return Notification.Builder(this, channelId)
        .setContentTitle("S2Aim")
        .setContentText("Auto-aim running")
        .setSmallIcon(android.R.drawable.ic_menu_info_details)
        .build()
}
    override fun onBind(intent: Intent?): IBinder? = null
}
