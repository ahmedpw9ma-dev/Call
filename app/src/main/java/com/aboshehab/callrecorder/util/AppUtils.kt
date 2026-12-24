package com.aboshehab.callrecorder.util

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.ContactsContract
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object AppUtils {

    fun sanitizeFileName(name: String): String {
        return name.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().ifEmpty { "غير معروف" }
    }

    fun buildRecordingFile(context: Context, contactOrNumber: String): File {
        val cleanName = sanitizeFileName(contactOrNumber)
        val stamp = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).format(Date())
        val fileName = "مع $cleanName - $stamp.wav"

        val baseDir = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            File(context.getExternalFilesDir(Environment.DIRECTORY_MUSIC), "CallRecordings")
        } else {
            File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), "CallRecordings")
        }
        if (!baseDir.exists()) {
            baseDir.mkdirs()
        }
        return File(baseDir, fileName)
    }

    fun lookupContactName(context: Context, phoneNumber: String?): String? {
        if (phoneNumber.isNullOrBlank()) return null
        return try {
            val uri = Uri.withAppendedPath(
                ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
                Uri.encode(phoneNumber)
            )
            val projection = arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME)
            context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        } catch (_: SecurityException) {
            null
        } catch (_: Exception) {
            null
        }
    }

    fun getLocalIpAddress(): String {
        return try {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return "غير متاح"
            for (intf in interfaces) {
                for (addr in intf.inetAddresses) {
                    if (!addr.isLoopbackAddress && addr is Inet4Address) {
                        return addr.hostAddress ?: continue
                    }
                }
            }
            "غير متاح"
        } catch (_: Exception) {
            "غير متاح"
        }
    }

    fun getPublicIpAddressSync(): String {
        return try {
            val url = URL("https://api.ipify.org")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 2500
                readTimeout = 2500
            }
            BufferedReader(InputStreamReader(conn.inputStream)).use {
                it.readLine()?.trim() ?: "غير متاح"
            }
        } catch (_: Exception) {
            "غير متاح"
        }
    }

    fun getNetworkType(context: Context): String {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return "غير معروف"
        val network = cm.activeNetwork ?: return "غير متصل"
        val caps = cm.getNetworkCapabilities(network) ?: return "غير متصل"
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "بيانات الهاتف (Mobile Data)"
            else -> "شبكة أخرى"
        }
    }

    fun formatDuration(seconds: Long): String {
        val mins = seconds / 60
        val secs = seconds % 60
        return String.format(Locale.US, "%02d:%02d", mins, secs)
    }

    fun formatSize(bytes: Long): String {
        if (bytes <= 0) return "0 KB"
        val kb = bytes / 1024.0
        return if (kb >= 1024.0) {
            String.format(Locale.US, "%.2f MB", kb / 1024.0)
        } else {
            String.format(Locale.US, "%.1f KB", kb)
        }
    }

    fun formatDateTime(timestamp: Long): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd  hh:mm a", Locale("ar"))
        return fmt.format(Date(timestamp))
    }

    fun switchLauncherIcon(context: Context, activeAliasName: String) {
        val allAliases = listOf("LauncherGold", "LauncherCrimson", "LauncherBlue", "LauncherPurple")
        val pm = context.packageManager
        val pkg = context.packageName
        allAliases.forEach { alias ->
            val state = if (alias == activeAliasName) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            } else {
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            }
            pm.setComponentEnabledSetting(
                ComponentName(pkg, "$pkg.$alias"),
                state,
                PackageManager.DONT_KILL_APP
            )
        }
    }
}
