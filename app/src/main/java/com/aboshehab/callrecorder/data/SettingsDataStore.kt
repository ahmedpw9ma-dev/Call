package com.aboshehab.callrecorder.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "call_recorder_prefs")

class SettingsDataStore(private val context: Context) {
    companion object {
        val KEY_AUTO_MASTER = booleanPreferencesKey("auto_record_master")
        val KEY_AUTO_GSM = booleanPreferencesKey("auto_record_gsm")
        val KEY_AUTO_WHATSAPP = booleanPreferencesKey("auto_record_whatsapp")
        val KEY_THEME_ID = intPreferencesKey("theme_id")
        val KEY_FONT_ID = intPreferencesKey("font_id")
        val KEY_ICON_ALIAS = stringPreferencesKey("icon_alias")
    }

    val autoRecordMaster: Flow<Boolean> = context.dataStore.data.map { it[KEY_AUTO_MASTER] ?: false }
    val autoRecordGsm: Flow<Boolean> = context.dataStore.data.map { it[KEY_AUTO_GSM] ?: true }
    val autoRecordWhatsapp: Flow<Boolean> = context.dataStore.data.map { it[KEY_AUTO_WHATSAPP] ?: true }
    val themeId: Flow<Int> = context.dataStore.data.map { it[KEY_THEME_ID] ?: 0 }
    val fontId: Flow<Int> = context.dataStore.data.map { it[KEY_FONT_ID] ?: 0 }
    val iconAlias: Flow<String> = context.dataStore.data.map { it[KEY_ICON_ALIAS] ?: "LauncherGold" }

    suspend fun setAutoMaster(enabled: Boolean) {
        context.dataStore.edit { it[KEY_AUTO_MASTER] = enabled }
    }

    suspend fun setAutoGsm(enabled: Boolean) {
        context.dataStore.edit { it[KEY_AUTO_GSM] = enabled }
    }

    suspend fun setAutoWhatsapp(enabled: Boolean) {
        context.dataStore.edit { it[KEY_AUTO_WHATSAPP] = enabled }
    }

    suspend fun setThemeId(id: Int) {
        context.dataStore.edit { it[KEY_THEME_ID] = id }
    }

    suspend fun setFontId(id: Int) {
        context.dataStore.edit { it[KEY_FONT_ID] = id }
    }

    suspend fun setIconAlias(alias: String) {
        context.dataStore.edit { it[KEY_ICON_ALIAS] = alias }
    }
}
