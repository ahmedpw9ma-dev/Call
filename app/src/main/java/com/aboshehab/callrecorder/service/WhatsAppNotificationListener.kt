package com.aboshehab.callrecorder.service

import android.content.Intent
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.content.ContextCompat
import com.aboshehab.callrecorder.CallRecorderApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class WhatsAppNotificationListener : NotificationListenerService() {

    private var activeCallKey: String? = null
    private val scope = CoroutineScope(Dispatchers.IO)

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        if (sbn.packageName != "com.whatsapp" && sbn.packageName != "com.whatsapp.w4b") return

        val extras = sbn.notification.extras
        val title = extras.getString("android.title") ?: return
        val text = extras.getCharSequence("android.text")?.toString().orEmpty()

        val looksLikeCall = text.contains("Ongoing voice call", ignoreCase = true) ||
            text.contains("مكالمة صوتية", ignoreCase = true) ||
            text.contains("مكالمة فيديو", ignoreCase = true)

        if (!looksLikeCall || activeCallKey != null) return

        val app = applicationContext as CallRecorderApp
        scope.launch {
            val master = app.settings.autoRecordMaster.first()
            val waEnabled = app.settings.autoRecordWhatsapp.first()
            if (!master || !waEnabled) return@launch

            activeCallKey = sbn.key
            val startIntent = Intent(applicationContext, CallRecordingService::class.java).apply {
                action = CallRecordingService.ACTION_START
                putExtra(CallRecordingService.EXTRA_CONTACT, title)
                putExtra(CallRecordingService.EXTRA_NUMBER, "WhatsApp")
                putExtra(CallRecordingService.EXTRA_SOURCE, "واتساب")
                putExtra(CallRecordingService.EXTRA_CALL_TYPE, "واردة/جارية")
            }
            ContextCompat.startForegroundService(applicationContext, startIntent)
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        sbn ?: return
        if (activeCallKey != null && sbn.key == activeCallKey) {
            activeCallKey = null
            val stopIntent = Intent(applicationContext, CallRecordingService::class.java).apply {
                action = CallRecordingService.ACTION_STOP
            }
            startService(stopIntent)
        }
    }
}
