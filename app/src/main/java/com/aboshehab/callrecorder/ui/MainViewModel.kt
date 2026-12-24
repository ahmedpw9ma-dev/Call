package com.aboshehab.callrecorder.ui

import android.app.Application
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.aboshehab.callrecorder.CallRecorderApp
import com.aboshehab.callrecorder.data.CallRecordEntity
import com.aboshehab.callrecorder.util.AppUtils
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as CallRecorderApp
    private val dao = app.database.callRecordDao()
    private val settings = app.settings

    val calls: StateFlow<List<CallRecordEntity>> =
        dao.getAllCalls().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recordings: StateFlow<List<CallRecordEntity>> =
        dao.getAllRecordings().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val autoMaster = settings.autoRecordMaster.stateIn(viewModelScope, SharingStarted.Eagerly, false)
    val autoGsm = settings.autoRecordGsm.stateIn(viewModelScope, SharingStarted.Eagerly, true)
    val autoWhatsapp = settings.autoRecordWhatsapp.stateIn(viewModelScope, SharingStarted.Eagerly, true)
    val themeId = settings.themeId.stateIn(viewModelScope, SharingStarted.Eagerly, 0)
    val fontId = settings.fontId.stateIn(viewModelScope, SharingStarted.Eagerly, 0)
    val iconAlias = settings.iconAlias.stateIn(viewModelScope, SharingStarted.Eagerly, "LauncherGold")

    // Built-in Audio Player state
    private var mediaPlayer: MediaPlayer? = null
    private val _playingId = MutableStateFlow<Long?>(null)
    val playingId = _playingId.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying = _isPlaying.asStateFlow()

    private val _progressMs = MutableStateFlow(0)
    val progressMs = _progressMs.asStateFlow()

    private val _durationMs = MutableStateFlow(1)
    val durationMs = _durationMs.asStateFlow()

    private val _playbackSpeed = MutableStateFlow(1.0f)
    val playbackSpeed = _playbackSpeed.asStateFlow()

    init {
        viewModelScope.launch {
            while (true) {
                if (_isPlaying.value) {
                    _progressMs.value = mediaPlayer?.currentPosition ?: 0
                }
                delay(250)
            }
        }
    }

    fun setAutoMaster(v: Boolean) = viewModelScope.launch { settings.setAutoMaster(v) }
    fun setAutoGsm(v: Boolean) = viewModelScope.launch { settings.setAutoGsm(v) }
    fun setAutoWhatsapp(v: Boolean) = viewModelScope.launch { settings.setAutoWhatsapp(v) }
    fun setThemeId(id: Int) = viewModelScope.launch { settings.setThemeId(id) }
    fun setFontId(id: Int) = viewModelScope.launch { settings.setFontId(id) }

    fun changeAppIcon(alias: String) = viewModelScope.launch {
        settings.setIconAlias(alias)
        AppUtils.switchLauncherIcon(app, alias)
    }

    fun togglePlayRecording(record: CallRecordEntity) {
        val path = record.recordingPath ?: return
        val file = File(path)
        if (!file.exists()) return

        if (_playingId.value == record.id && mediaPlayer != null) {
            if (_isPlaying.value) {
                mediaPlayer?.pause()
                _isPlaying.value = false
            } else {
                mediaPlayer?.start()
                _isPlaying.value = true
            }
            return
        }

        stopPlayer()
        try {
            mediaPlayer = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                prepare()
                _durationMs.value = duration.coerceAtLeast(1)
                setOnCompletionListener {
                    _isPlaying.value = false
                    _progressMs.value = 0
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    playbackParams = PlaybackParams().setSpeed(_playbackSpeed.value)
                }
                start()
            }
            _playingId.value = record.id
            _isPlaying.value = true
        } catch (_: Exception) {
            stopPlayer()
        }
    }

    fun seekTo(ms: Int) {
        mediaPlayer?.seekTo(ms)
        _progressMs.value = ms
    }

    fun cycleSpeed() {
        val next = when (_playbackSpeed.value) {
            1.0f -> 1.25f
            1.25f -> 1.5f
            1.5f -> 2.0f
            else -> 1.0f
        }
        _playbackSpeed.value = next
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && mediaPlayer != null) {
            try {
                mediaPlayer?.playbackParams = PlaybackParams().setSpeed(next)
            } catch (_: Exception) {}
        }
    }

    fun deleteRecording(record: CallRecordEntity) = viewModelScope.launch {
        if (_playingId.value == record.id) stopPlayer()
        record.recordingPath?.let { path ->
            try { File(path).delete() } catch (_: Exception) {}
        }
        dao.clearRecording(record.id)
    }

    fun stopPlayer() {
        try {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        } catch (_: Exception) {}
        mediaPlayer = null
        _playingId.value = null
        _isPlaying.value = false
        _progressMs.value = 0
    }

    override fun onCleared() {
        stopPlayer()
        super.onCleared()
    }
}
