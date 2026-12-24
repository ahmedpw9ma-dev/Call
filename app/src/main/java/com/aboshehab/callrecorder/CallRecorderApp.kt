package com.aboshehab.callrecorder

import android.app.Application
import com.aboshehab.callrecorder.data.AppDatabase
import com.aboshehab.callrecorder.data.SettingsDataStore

class CallRecorderApp : Application() {
    val database: AppDatabase by lazy { AppDatabase.getInstance(this) }
    val settings: SettingsDataStore by lazy { SettingsDataStore(this) }
}
