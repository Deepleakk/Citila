package com.maith.assistant

import android.content.Context
import android.content.Intent

/**
 * Launches the trampoline activity which requests MediaProjection
 * and starts ScreenRecordService. Must go through an Activity because
 * createScreenCaptureIntent() requires startActivityForResult.
 */
object ScreenRecordHelper {

    fun requestRecord(context: Context) {
        val intent = Intent(context, ScreenRecordActivity::class.java)
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    fun stopRecord(context: Context) {
        context.startService(Intent(context, ScreenRecordService::class.java).apply {
            action = ScreenRecordService.ACTION_STOP
        })
    }
}
