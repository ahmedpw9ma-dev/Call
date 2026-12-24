package com.aboshehab.callrecorder.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import com.aboshehab.callrecorder.CallRecorderApp
import com.aboshehab.callrecorder.util.AppUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class PhoneCallReceiver : BroadcastReceiver() {

    companion object {
        private var lastState = TelephonyManager.CALL_STATE_IDLE
        private var lastNumber = "غير معروف"
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return
        val stateStr = intent.getStringExtra(TelephonyManager.EXTRA_STATE) ?: return
        val number = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER)
        if (!number.isNullOrBlank()) {
            lastNumber = number
        }

        val state = when (stateStr) {
            TelephonyManager.EXTRA_STATE_RINGING -> TelephonyManager.CALL_STATE_RINGING
            TelephonyManager.EXTRA_STATE_OFFHOOK -> TelephonyManager.CALL_STATE_OFFHOOK
            else -> TelephonyManager.CALL_STATE_IDLE
        }

        if (state == lastState) return
        val previous = lastState
        lastState = state

        val app = context.applicationContext as CallRecorderApp
        CoroutineScope(Dispatchers.IO).launch {
            val masterEnabled = app.settings.autoRecordMaster.first()
            val gsmEnabled = app.settings.autoRecordGsm.first()
            if (!masterEnabled || !gsmEnabled) return@launch

            when (state) {
                TelephonyManager.CALL_STATE_OFFHOOK -> {
                    val callType = if (previous == TelephonyManager.CALL_STATE_RINGING) "واردة" else "صادرة"
                    val contact = AppUtils.lookupContactName(context, lastNumber) ?: lastNumber
                    val startIntent = Intent(context, CallRecordingService::class.java).apply {
                        action = CallRecordingService.ACTION_START
                        putExtra(CallRecordingService.EXTRA_CONTACT, contact)
                        putExtra(CallRecordingService.EXTRA_NUMBER, lastNumber)
                        putExtra(CallRecordingService.EXTRA_SOURCE, "خط")
                        putExtra(CallRecordingService.EXTRA_CALL_TYPE, callType)
                    }
                    ContextCompat.startForegroundService(context, startIntent)
                }
                TelephonyManager.CALL_STATE_IDLE -> {
                    if (previous == TelephonyManager.CALL_STATE_OFFHOOK) {
                        val stopIntent = Intent(context, CallRecordingService::class.java).apply {
                            action = CallRecordingService.ACTION_STOP
                        }
                        context.startService(stopIntent)
                    }
                }
            }
        }
    }
}
