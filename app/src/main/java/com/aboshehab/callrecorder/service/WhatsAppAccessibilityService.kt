package com.aboshehab.callrecorder.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent
import androidx.core.content.ContextCompat
import com.aboshehab.callrecorder.CallRecorderApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class WhatsAppAccessibilityService : AccessibilityService() {

    private var inWhatsAppCall = false
    private val scope = CoroutineScope(Dispatchers.IO)

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event ?: return
        val pkg = event.packageName?.toString() ?: return
        if (pkg != "com.whatsapp" && pkg != "com.whatsapp.w4b") return

        val textJoined = event.text.joinToString(" ")
        val isCallScreen = textJoined.contains("Ongoing voice call", ignoreCase = true) ||
            textJoined.contains("مكالمة صوتية جارية") ||
            textJoined.contains("Calling", ignoreCase = true) ||
            textJoined.contains("جاري الاتصال") ||
            textJoined.contains("End call", ignoreCase = true) ||
            textJoined.contains("إنهاء المكالمة")

        val isCallEnded = textJoined.contains("Call ended", ignoreCase = true) ||
            textJoined.contains("انتهت المكالمة")

        val app = applicationContext as CallRecorderApp
        scope.launch {
            val master = app.settings.autoRecordMaster.first()
            val waEnabled = app.settings.autoRecordWhatsapp.first()
            if (!master || !waEnabled) return@launch

            if (isCallScreen && !inWhatsAppCall) {
                inWhatsAppCall = true
                val contactName = extractCallerName(textJoined)
                val startIntent = Intent(applicationContext, CallRecordingService::class.java).apply {
                    action = CallRecordingService.ACTION_START
                    putExtra(CallRecordingService.EXTRA_CONTACT, contactName)
                    putExtra(CallRecordingService.EXTRA_NUMBER, "WhatsApp")
                    putExtra(CallRecordingService.EXTRA_SOURCE, "واتساب")
                    putExtra(CallRecordingService.EXTRA_CALL_TYPE, "صوتية")
                }
                ContextCompat.startForegroundService(applicationContext, startIntent)
            } else if (isCallEnded && inWhatsAppCall) {
                inWhatsAppCall = false
                val stopIntent = Intent(applicationContext, CallRecordingService::class.java).apply {
                    action = CallRecordingService.ACTION_STOP
                }
                startService(stopIntent)
            }
        }
    }

    private fun extractCallerName(raw: String): String {
        val cleaned = raw.replace("Ongoing voice call", "")
            .replace("مكالمة صوتية جارية", "")
            .replace("End call", "")
            .replace("إنهاء المكالمة", "")
            .trim()
        return if (cleaned.length in 2..40) cleaned else "مكالمة واتساب"
    }

    override fun onInterrupt() {
        inWhatsAppCall = false
    }
}
