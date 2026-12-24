package com.aboshehab.callrecorder.service

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import com.aboshehab.callrecorder.CallRecorderApp
import com.aboshehab.callrecorder.R
import com.aboshehab.callrecorder.audio.NativeAudioEngine
import com.aboshehab.callrecorder.data.CallRecordEntity
import com.aboshehab.callrecorder.util.AppUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

class CallRecordingService : Service() {

    companion object {
        const val ACTION_START = "com.aboshehab.callrecorder.ACTION_START"
        const val ACTION_STOP = "com.aboshehab.callrecorder.ACTION_STOP"
        const val EXTRA_CONTACT = "extra_contact"
        const val EXTRA_NUMBER = "extra_number"
        const val EXTRA_SOURCE = "extra_source"
        const val EXTRA_CALL_TYPE = "extra_call_type"

        private const val CHANNEL_ID = "silent_call_rec_channel"
        private const val NOTIF_ID = 1001
        private const val SAMPLE_RATE = 16000
        private const val TAG = "CallRecordingService"
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var recordJob: Job? = null
    private var audioRecord: AudioRecord? = null
    private var currentFile: File? = null
    private var isRecording = false
    private var callStartTime = 0L

    private var activeContact = "غير معروف"
    private var activeNumber = "غير متاح"
    private var activeSource = "خط"
    private var activeCallType = "واردة"

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createSilentChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                if (!isRecording) {
                    activeContact = intent.getStringExtra(EXTRA_CONTACT) ?: "غير معروف"
                    activeNumber = intent.getStringExtra(EXTRA_NUMBER) ?: "غير متاح"
                    activeSource = intent.getStringExtra(EXTRA_SOURCE) ?: "خط"
                    activeCallType = intent.getStringExtra(EXTRA_CALL_TYPE) ?: "واردة"
                    startForeground(NOTIF_ID, buildMinimalNotification())
                    startAudioCapture()
                }
            }
            ACTION_STOP -> {
                stopAudioCapture()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    @SuppressLint("MissingPermission")
    private fun startAudioCapture() {
        isRecording = true
        callStartTime = System.currentTimeMillis()
        val displayLabel = if (activeContact.isNotBlank() && activeContact != activeNumber) {
            activeContact
        } else {
            activeNumber
        }
        val outFile = AppUtils.buildRecordingFile(this, displayLabel)
        currentFile = outFile

        recordJob = serviceScope.launch {
            val minBuffer = AudioRecord.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(2048)

            // Fallback chain for best audio capture compatibility across Android devices
            val audioSource = if (activeSource == "واتساب") {
                MediaRecorder.AudioSource.VOICE_COMMUNICATION
            } else {
                MediaRecorder.AudioSource.VOICE_RECOGNITION
            }

            try {
                audioRecord = AudioRecord(
                    audioSource,
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuffer * 2
                )
            } catch (e: Exception) {
                Log.e(TAG, "AudioRecord init failed, falling back to MIC", e)
            }

            if (audioRecord?.state != AudioRecord.STATE_INITIALIZED) {
                try {
                    audioRecord?.release()
                    audioRecord = AudioRecord(
                        MediaRecorder.AudioSource.MIC,
                        SAMPLE_RATE,
                        AudioFormat.CHANNEL_IN_MONO,
                        AudioFormat.ENCODING_PCM_16BIT,
                        minBuffer * 2
                    )
                } catch (e: Exception) {
                    Log.e(TAG, "MIC fallback failed", e)
                }
            }

            val recorder = audioRecord ?: return@launch
            val opened = if (NativeAudioEngine.isLoaded) {
                NativeAudioEngine.nativeOpenWav(outFile.absolutePath, SAMPLE_RATE, 1)
            } else {
                false
            }

            if (!opened) {
                Log.e(TAG, "Native WAV engine failed to open file")
                return@launch
            }

            val buffer = ShortArray(minBuffer)
            try {
                recorder.startRecording()
                while (isActive && isRecording) {
                    val read = recorder.read(buffer, 0, buffer.size)
                    if (read > 0) {
                        NativeAudioEngine.nativeProcessAndWrite(buffer, read)
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Recording loop error", e)
            } finally {
                try {
                    recorder.stop()
                } catch (_: Exception) {}
                recorder.release()
                audioRecord = null
                NativeAudioEngine.nativeCloseWav()
                saveCallMetadata(outFile)
            }
        }
    }

    private fun stopAudioCapture() {
        isRecording = false
    }

    private suspend fun saveCallMetadata(file: File) {
        val durationSec = ((System.currentTimeMillis() - callStartTime) / 1000L).coerceAtLeast(1L)
        val localIp = AppUtils.getLocalIpAddress()
        val publicIp = AppUtils.getPublicIpAddressSync()
        val networkType = AppUtils.getNetworkType(this)
        val exists = file.exists() && file.length() > 44

        val entity = CallRecordEntity(
            contactName = activeContact,
            phoneNumber = activeNumber,
            source = activeSource,
            callType = activeCallType,
            timestamp = callStartTime,
            durationSec = durationSec,
            localIp = localIp,
            publicIp = publicIp,
            callerIp = "غير متاح (محمي من النظام)",
            networkType = networkType,
            recordingPath = if (exists) file.absolutePath else null,
            fileSizeBytes = if (exists) file.length() else 0L
        )
        (application as CallRecorderApp).database.callRecordDao().insert(entity)
    }

    private fun createSilentChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.recording_channel_name),
                NotificationManager.IMPORTANCE_MIN
            ).apply {
                setShowBadge(false)
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = Notification.VISIBILITY_SECRET
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm?.createNotificationChannel(channel)
        }
    }

    private fun buildMinimalNotification(): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_gold)
            .setContentTitle("الخدمة نشطة")
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setSilent(true)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        isRecording = false
        recordJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }
}
