package com.ludwig.pushup.data

import android.app.backup.BackupManager
import android.content.Context
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.File
import java.util.concurrent.Executors

/**
 * All saved data lives in one small file, files/pumpitup-data.json: a JSON object of
 * storage key ("pulog", "pufast", ...) -> saved text. It is the same file the old HTML app kept as its
 * "Google backup copy", so Android's Google backup keeps including it and a restored phone gets everything back.
 */
class Store(private val ctx: Context) {
    private val io = Executors.newSingleThreadExecutor()
    private val file: File get() = File(ctx.filesDir, FILE)

    fun load(): Map<String, String> = read(file)

    fun save(values: Map<String, String>) {
        val snapshot = HashMap(values)
        io.execute { write(ctx, snapshot) }
    }

    /** Wait until everything queued is on disk (used when the app goes to the background). */
    fun flush() {
        runCatching { io.submit {}.get() }
    }

    companion object {
        const val FILE = "pumpitup-data.json"

        fun read(f: File): Map<String, String> {
            if (!f.exists()) return emptyMap()
            val o = parseJson(runCatching { f.readText() }.getOrNull()).obj ?: return emptyMap()
            val out = LinkedHashMap<String, String>()
            for ((k, v) in o) (v as? JsonPrimitive)?.takeIf { it.isString }?.let { out[k] = it.content }
            return out
        }

        @Synchronized
        fun write(ctx: Context, values: Map<String, String>) {
            runCatching {
                val json = JsonObject(values.toSortedMap().mapValues { JsonPrimitive(it.value) }).toString()
                val tmp = File(ctx.filesDir, "$FILE.tmp")
                tmp.writeText(json)
                val dest = File(ctx.filesDir, FILE)
                if (!tmp.renameTo(dest)) {
                    dest.writeText(json)
                    tmp.delete()
                }
                BackupManager(ctx).dataChanged()
            }
        }
    }
}
