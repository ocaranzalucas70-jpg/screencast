package com.screencast.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import androidx.core.app.NotificationCompat

class ScreenCaptureService : Service() {

    companion object {
        const val ACTION_START = "com.screencast.app.ACTION_START"
        const val ACTION_STOP = "com.screencast.app.ACTION_STOP"

        const val EXTRA_RESULT_CODE = "result_code"
        const val EXTRA_RESULT_DATA = "result_data"

        private const val CHANNEL_ID = "screencast_capture"
        private const val NOTIFICATION_ID = 1001
        private const val TAG = "ScreenCast"

        var onProjectionReady: ((MediaProjection) -> Unit)? = null
        var onProjectionStopped: (() -> Unit)? = null
    }

    private var mediaProjection: MediaProjection? = null
    private var isRunning = false
    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> startCapture(intent)
            ACTION_STOP -> stopCapture()
        }
        return START_NOT_STICKY
    }

    private fun startCapture(intent: Intent) {
        if (isRunning) return

        val notification = createNotification()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            )
        } else {
            startForeground(
                NOTIFICATION_ID,
                notification
            )
        }

        val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, 0)
        val resultData = getResultData(intent)

        if (resultData == null) {
            Log.e(TAG, "No se recibió el permiso de captura")
            stopCapture()
            return
        }

        try {
            val manager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val projection = manager.getMediaProjection(resultCode, resultData)

            if (projection == null) {
                Log.e(TAG, "MediaProjection devolvió null")
                stopCapture()
                return
            }

            projection.registerCallback(
                object : MediaProjection.Callback() {
                    override fun onStop() {
                        mainHandler.post {
                            stopCapture()
                        }
                    }
                },
                mainHandler
            )

            mediaProjection = projection
            isRunning = true

            Log.d(TAG, "Captura de pantalla autorizada")
            onProjectionReady?.invoke(projection)
        } catch (e: Exception) {
            Log.e(TAG, "Error iniciando captura", e)
            stopCapture()
        }
    }

    @Suppress("DEPRECATION")
    private fun getResultData(intent: Intent): Intent? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
        } else {
            intent.getParcelableExtra(EXTRA_RESULT_DATA)
        }
    }

    private fun createNotification(): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("ScreenCast")
            .setContentText("Transmisión de pantalla activa")
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Transmisión de pantalla",
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    private fun stopCapture() {
        if (!isRunning && mediaProjection == null) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }

        isRunning = false
        onProjectionStopped?.invoke()

        try {
            mediaProjection?.stop()
        } catch (e: Exception) {
            Log.e(TAG, "Error deteniendo MediaProjection", e)
        }

        mediaProjection = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()

        Log.d(TAG, "Transmisión detenida")
    }

    override fun onDestroy() {
        stopCapture()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? {
        return null
    }
}
