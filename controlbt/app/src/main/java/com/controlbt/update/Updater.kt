package com.controlbt.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import com.controlbt.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Actualizador propio. Cada build de GitHub Actions publica en la release "controlbt-latest":
 *   - version.json  {"versionCode": 12, "versionName": "1.0.12", "notes": "...", "apk": "<url>"}
 *   - controlbt.apk
 * Todas las versiones van firmadas con la misma llave, así que se instalan encima sin borrar la app.
 */
object Updater {
    private const val BASE = "https://github.com/juanjorgebm/auto-hotspot-bt/releases/download/controlbt-latest"
    const val VERSION_URL = "$BASE/version.json"
    const val APK_URL = "$BASE/controlbt.apk"

    data class Release(val versionCode: Int, val versionName: String, val notes: String, val apkUrl: String) {
        val isNewer get() = versionCode > BuildConfig.VERSION_CODE
    }

    private fun open(url: String): HttpURLConnection {
        var current = url
        repeat(6) {
            val c = URL(current).openConnection() as HttpURLConnection
            c.instanceFollowRedirects = false
            c.connectTimeout = 15000
            c.readTimeout = 30000
            c.setRequestProperty("Cache-Control", "no-cache")
            c.setRequestProperty("User-Agent", "ControlBT")
            val code = c.responseCode
            if (code in 300..399) {
                current = URL(URL(current), c.getHeaderField("Location")).toString()
                c.disconnect()
            } else {
                if (code !in 200..299) { c.disconnect(); throw IOException("HTTP $code") }
                return c
            }
        }
        throw IOException("Demasiadas redirecciones")
    }

    suspend fun check(): Release = withContext(Dispatchers.IO) {
        val c = open(VERSION_URL + "?t=" + System.currentTimeMillis())
        val text = try { c.inputStream.bufferedReader().readText() } finally { c.disconnect() }
        val o = JSONObject(text)
        Release(
            versionCode = o.optInt("versionCode", 0),
            versionName = o.optString("versionName", "?"),
            notes = o.optString("notes", ""),
            apkUrl = o.optString("apk").ifBlank { APK_URL },
        )
    }

    /** Descarga el APK informando el progreso (0..100, o -1 si no se sabe el tamaño). */
    suspend fun download(context: Context, release: Release, onProgress: (Int) -> Unit): File = withContext(Dispatchers.IO) {
        val dir = File(context.getExternalFilesDir(null) ?: context.cacheDir, "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val file = File(dir, "controlbt-${release.versionCode}.apk")
        val c = open(release.apkUrl)
        try {
            val total = c.contentLengthLong
            c.inputStream.use { input ->
                file.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var done = 0L
                    var last = -2
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        val pct = if (total > 0) (done * 100 / total).toInt() else -1
                        if (pct != last) { last = pct; withContext(Dispatchers.Main) { onProgress(pct) } }
                    }
                }
            }
        } finally { c.disconnect() }
        file
    }

    /** Abre el instalador de Android. Si falta el permiso de "instalar apps desconocidas", abre esa pantalla primero. */
    fun install(context: Context, file: File): Boolean {
        if (!context.packageManager.canRequestPackageInstalls()) {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            return false
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        @Suppress("DEPRECATION")
        val intent = Intent(Intent.ACTION_INSTALL_PACKAGE)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(intent)
        return true
    }
}
