package com.ludwig.pushup.data

import android.annotation.SuppressLint
import android.app.Activity
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebView
import com.ludwig.pushup.Prefs
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.File

/**
 * Moves your history from the old HTML version of IronFast into the native app, once.
 *
 * The old app kept everything in the web page's storage (localStorage) and also wrote a copy to
 * files/pumpitup-data.json. The native app uses that same file, so normally nothing needs to move.
 * To be safe we still read the web page's storage one last time (it is the original) and merge it in:
 * values from the page win, values only in the file are kept.
 *
 * Nothing is deleted: the old web storage stays on the phone, and a copy of everything found is kept in
 * files/legacy-backup-before-native.json.
 */
object Migration {
    private const val FLAG = "native_moved_v1"

    fun needed(a: Activity): Boolean = !Prefs.of(a).getBoolean(FLAG, false)

    /** Calls done(moved keys count) on the main thread, within about 8 seconds at most. */
    @SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
    fun run(a: Activity, done: (Int) -> Unit) {
        val main = Handler(Looper.getMainLooper())
        var finished = false
        var web: WebView? = null

        fun finish(fromPage: Map<String, String>) {
            if (finished) return
            finished = true
            val n = runCatching { merge(a, fromPage) }.getOrDefault(-1)
            if (n >= 0) Prefs.of(a).edit().putBoolean(FLAG, true).apply()
            runCatching { web?.destroy() }
            web = null
            done(n)
        }

        try {
            val w = WebView(a)
            web = w
            w.settings.javaScriptEnabled = true
            w.settings.domStorageEnabled = true
            w.addJavascriptInterface(object {
                @JavascriptInterface
                fun done(json: String) {
                    val m = LinkedHashMap<String, String>()
                    parseJson(json).obj?.forEach { (k, v) -> (v as? JsonPrimitive)?.takeIf { it.isString }?.let { m[k] = it.content } }
                    main.post { finish(m) }
                }
            }, "IronMove")
            // Same address family as the old page (file:///android_asset/...), so it sees the same storage.
            w.loadUrl("file:///android_asset/migrate.html")
        } catch (_: Throwable) {
            finish(emptyMap())
            return
        }
        main.postDelayed({ finish(emptyMap()) }, 8000)
    }

    /** Merge page storage over the data file, keep a safety copy, save. Returns how many values were found. */
    private fun merge(a: Activity, page: Map<String, String>): Int {
        val file = File(a.filesDir, Store.FILE)
        val mirror = Store.read(file)
        if (page.isEmpty() && mirror.isEmpty()) return 0
        val safety = File(a.filesDir, "legacy-backup-before-native.json")
        if (!safety.exists()) {
            val o = JsonObject(
                mapOf(
                    "page" to JsonObject(page.mapValues { JsonPrimitive(it.value) }),
                    "file" to JsonObject(mirror.mapValues { JsonPrimitive(it.value) }),
                    "saved" to JsonPrimitive(System.currentTimeMillis()),
                ),
            )
            safety.writeText(o.toString())
        }
        val merged = LinkedHashMap(mirror)
        merged.putAll(page)
        // Keep the old file around next to the new one, then write the merged data.
        if (file.exists() && page.isNotEmpty()) runCatching { file.copyTo(File(a.filesDir, "pumpitup-data.before-native.json"), overwrite = false) }
        Store.write(a, merged)
        return merged.size
    }
}
