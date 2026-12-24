package com.aboshehab.callrecorder.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "call_records")
data class CallRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val contactName: String,
    val phoneNumber: String,
    val source: String,         // "خط" or "واتساب"
    val callType: String,       // "واردة" / "صادرة" / "فائتة"
    val timestamp: Long,
    val durationSec: Long,
    val localIp: String,
    val publicIp: String,
    val callerIp: String = "غير متاح (محمي من النظام)",
    val networkType: String,
    val recordingPath: String? = null,
    val fileSizeBytes: Long = 0L
)
