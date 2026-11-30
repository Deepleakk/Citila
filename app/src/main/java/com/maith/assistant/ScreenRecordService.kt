package com.maith.assistant

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Environment
import android.os.IBinder
import android.util.DisplayMetrics
import android.widget.Toast
import androidx.core.app.NotificationCompat
import java.io.File

/**
 * Records the screen using MediaProjection + MediaRecorder.
 * Videos saved to /sdcard/Movies/Citila/ with timestamp filename.
 */
class ScreenRecordService : Service() {

    companion object {
        const val ACTION_START = "citila.action.START_RECORD"
        const val ACTION_STOP = "citila.action.STOP_RECORD"
        const val EXTRA_RESULT_CODE = "result_code"
        const val EXTRA_DATA = "data"
    }

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var mediaRecorder: MediaRecorder? = null
    private var isRecording = false

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> startRecording(
                intent.getIntExtra(EXTRA_RESULT_CODE, 0),
                intent.getParcelableExtra(EXTRA_DATA)
            )
            ACTION_STOP -> stopRecording()
        }
        return START_NOT_STICKY
    }

    private fun startForegroundNotification() {
        val channelId = "citila_record_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(channelId, "Screen Recording", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        }
        val n: Notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("Citila")
            .setContentText("Merekam layar…")
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .build()
        startForeground(202, n)
    }

    private fun startRecording(resultCode: Int, data: Intent?) {
        if (isRecording || data == null) return
        startForegroundNotification()

        val mpm = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        mediaProjection = mpm.getMediaProjection(resultCode, data)

        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        val wm = getSystemService(Context.WINDOW_SERVICE) as android.view.WindowManager
        @Suppress("DEPRECATION")
        wm.defaultDisplay.getRealMetrics(metrics)
        val density = metrics.densityDpi

        // Output file
        val dir = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES),
            "Citila"
        )
        dir.mkdirs()
        val file = File(dir, "REC_${System.currentTimeMillis()}.mp4")

        mediaRecorder = (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(this)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }).apply {
            setVideoSource(MediaRecorder.VideoSource.SURFACE)
            setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            setOutputFile(file.absolutePath)
            setVideoSize(metrics.widthPixels, metrics.heightPixels)
            setVideoEncoder(MediaRecorder.VideoEncoder.H264)
            setVideoEncodingBitRate(8 * 1024 * 1024)
            setVideoFrameRate(30)
            prepare()
        }

        virtualDisplay = mediaProjection?.createVirtualDisplay(
            "CitilaRecord",
            metrics.widthPixels, metrics.heightPixels, density,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            mediaRecorder!!.surface, null, null
        )

        mediaRecorder?.start()
        isRecording = true
        Toast.makeText(this, "Rekam: ${file.name}", Toast.LENGTH_LONG).show()
    }

    private fun stopRecording() {
        if (!isRecording) return
        try { mediaRecorder?.stop() } catch (_: Exception) {}
        try { mediaRecorder?.release() } catch (_: Exception) {}
        mediaRecorder = null
        virtualDisplay?.release()
        virtualDisplay = null
        mediaProjection?.stop()
        mediaProjection = null
        isRecording = false
        Toast.makeText(this, "Rekaman disimpan di Movies/Citila", Toast.LENGTH_LONG).show()
        stopForeground(true)
        stopSelf()
    }

    override fun onDestroy() {
        super.onDestroy()
        if (isRecording) stopRecording()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
