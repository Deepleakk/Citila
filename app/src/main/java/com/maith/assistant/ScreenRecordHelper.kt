package com.maith.assistant

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Build

/**
 * Helper to request screen recording via MediaProjection.
 * The actual capture must be started from an Activity (needs startActivityForResult),
 * so we launch a transparent trampoline activity.
 */
object ScreenRecordHelper {

    fun requestRecord(context: Context) {
        val mpm = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val intent = mpm.createScreenCaptureIntent()
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }
}
