package com.maith.assistant

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast

/**
 * Trampoline activity: receives MediaProjection result and starts ScreenRecordService.
 * Must be an Activity because createScreenCaptureIntent() requires startActivityForResult.
 */
class ScreenRecordActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val mpm = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        // If launched directly without the capture intent, request it
        if (intent?.action != "CITILA_RECORD_RESULT") {
            try {
                startActivityForResult(mpm.createScreenCaptureIntent(), 401)
            } catch (e: Exception) {
                Toast.makeText(this, "Screen record tidak bisa dimulai", Toast.LENGTH_SHORT).show()
                finish()
            }
        } else {
            finish()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 401 && resultCode == RESULT_OK && data != null) {
            val svc = Intent(this, ScreenRecordService::class.java).apply {
                action = ScreenRecordService.ACTION_START
                putExtra(ScreenRecordService.EXTRA_RESULT_CODE, resultCode)
                putExtra(ScreenRecordService.EXTRA_DATA, data)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(svc)
            } else {
                startService(svc)
            }
            Toast.makeText(this, "Rekaman layar dimulai", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(this, "Izin rekaman ditolak", Toast.LENGTH_SHORT).show()
        }
        finish()
    }
}
