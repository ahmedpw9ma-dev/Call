package com.aboshehab.callrecorder.audio

import android.util.Log

object NativeAudioEngine {
    private const val TAG = "NativeAudioEngine"
    var isLoaded: Boolean = false
        private set

    init {
        try {
            System.loadLibrary("nativeaudio")
            isLoaded = true
        } catch (e: UnsatisfiedLinkError) {
            Log.e(TAG, "Failed to load nativeaudio library", e)
            isLoaded = false
        }
    }

    external fun nativeOpenWav(filePath: String, sampleRate: Int, channels: Int): Boolean
    external fun nativeProcessAndWrite(pcmBuffer: ShortArray, sampleCount: Int): Int
    external fun nativeCloseWav(): Boolean
}
