package com.ludwig.pushup.system

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Looks on GitHub for a newer IronFast and installs it.
 * The repo is public, so no sign-in is needed. Test builds (pre-releases) are never offered.
 */
class Updater(private val ctx: Context) {
    data class Release(val version: String, val apkUrl: String, val pageUrl: String, val notes: String)

    private val prefs = ctx.getSharedPreferences("updates", Context.MODE_PRIVATE)

    /** The version installed on this phone, e.g. "6.2". */
    val current: String = try {
        ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "?"
    } catch (_: Exception) { "?" }

    /** Last time we looked (ms), for the quiet check when the app opens. */
    var lastCheck: Long
        get() = prefs.getLong("last", 0)
        set(v) { prefs.edit().putLong("last", v).apply() }

    /** A version the user said "Later" to: don't pop up for it again on launch. */
    var skipped: String
        get() = prefs.getString("skip", "") ?: ""
        set(v) { prefs.edit().putString("skip", v).apply() }

    /** Asks GitHub for the latest release. Returns it only if it is newer than this phone's version. Runs on a background thread. */
    fun check(): Release? {
        val c = URL(API).openConnection() as HttpURLConnection
        c.setRequestProperty("Accept", "application/vnd.github+json")
        c.setRequestProperty("User-Agent", "IronFast-app")
        c.connectTimeout = 15000
        c.readTimeout = 20000
        val code = c.responseCode
        val body = (if (code < 400) c.inputStream else c.errorStream)?.use { it.readBytes().toString(Charsets.UTF_8) } ?: ""
        c.disconnect()
        if (code == 404) return null
        if (code >= 400) throw Exception("GitHub said $code")
        lastCheck = System.currentTimeMillis()
        val o = Json.parseToJsonElement(body).jsonObject
        val tag = o.str("tag_name")
        if (o.str("prerelease") == "true" || tag.endsWith("-test")) return null
        val ver = tag.removePrefix("v").removePrefix("V")
        if (!isNewer(ver, current)) return null
        val apk = o["assets"]?.jsonArray?.map { it.jsonObject }?.firstOrNull { it.str("name").endsWith(".apk", true) }
            ?.str("browser_download_url").orEmpty()
        val notes = o.str("body").substringBefore("(Built by GitHub").substringBefore("Built by GitHub from commit").trim()
        return Release(ver, apk, o.str("html_url").ifEmpty { PAGE }, notes)
    }

    /** Downloads the new APK into the app's cache. [progress] gets 0..1 (or -1 if size unknown). Background thread. */
    fun download(r: Release, progress: (Float) -> Unit): File {
        val dir = File(ctx.cacheDir, "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val out = File(dir, "IronFast-${r.version}.apk")
        val c = URL(r.apkUrl).openConnection() as HttpURLConnection
        c.instanceFollowRedirects = true
        c.setRequestProperty("User-Agent", "IronFast-app")
        c.connectTimeout = 15000
        c.readTimeout = 30000
        if (c.responseCode >= 400) { c.disconnect(); throw Exception("Download failed (${c.responseCode})") }
        val total = c.contentLengthLong
        var got = 0L
        c.inputStream.use { inp ->
            out.outputStream().use { o ->
                val buf = ByteArray(64 * 1024)
                var last = 0L
                while (true) {
                    val n = inp.read(buf)
                    if (n < 0) break
                    o.write(buf, 0, n)
                    got += n
                    if (got - last > 128 * 1024) { last = got; progress(if (total > 0) got.toFloat() / total else -1f) }
                }
            }
        }
        c.disconnect()
        if (got < 100_000) { out.delete(); throw Exception("Download was incomplete") }
        progress(1f)
        return out
    }

    /** Android 8+: the app needs "Install unknown apps" allowed once. */
    fun canInstall(): Boolean = Build.VERSION.SDK_INT < 26 || ctx.packageManager.canRequestPackageInstalls()

    fun openInstallPermission() {
        ctx.startActivity(
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + ctx.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    /** Opens Android's installer for the downloaded APK. */
    fun install(apk: File) {
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", apk)
        ctx.startActivity(
            Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    fun openPage(url: String = PAGE) {
        try { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {}
    }

    companion object {
        private const val API = "https://api.github.com/repos/papa-l3gba/IronFast/releases/latest"
        const val PAGE = "https://github.com/papa-l3gba/IronFast/releases/latest"

        private fun JsonObject.str(k: String): String = try { this[k]?.jsonPrimitive?.content ?: "" } catch (_: Exception) { "" }

        /** "6.10" is newer than "6.9"; compares each number in turn. */
        fun isNewer(a: String, b: String): Boolean {
            val x = a.split('.', '-').map { it.toIntOrNull() ?: 0 }
            val y = b.split('.', '-').map { it.toIntOrNull() ?: 0 }
            for (i in 0 until maxOf(x.size, y.size)) {
                val p = x.getOrElse(i) { 0 }
                val q = y.getOrElse(i) { 0 }
                if (p != q) return p > q
            }
            return false
        }
    }
}
