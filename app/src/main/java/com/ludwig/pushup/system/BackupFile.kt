package com.ludwig.pushup.system

import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import com.ludwig.pushup.data.Sync
import java.io.File

/** The backup file in Downloads (PumpItUp-backup.json, same name as before). */
object BackupFile {
    const val NAME = "PumpItUp-backup.json"

    enum class Result { Saved, Skipped, Failed }

    private fun canWrite(r: ContentResolver, u: Uri): Boolean = runCatching { r.openFileDescriptor(u, "rw")?.use { true } ?: false }.getOrDefault(false)

    private fun readText(r: ContentResolver, u: Uri): String? = runCatching { r.openInputStream(u)?.use { it.readBytes().toString(Charsets.UTF_8) } }.getOrNull()

    /** Remove extra copies this app made, but only ones that hold no more reps than the backup just saved. */
    private fun cleanUp(r: ContentResolver, extras: List<Uri>, keptTotal: Long) {
        for (u in extras) runCatching { val t = readText(r, u) ?: return@runCatching; if (Sync.totalOf(t) <= keptTotal) r.delete(u, null, null) }
    }

    /** force = false: skip when the file already there has more reps (it may be from another phone). Runs on a background thread. */
    fun write(c: Context, json: String, force: Boolean): Result = try { writeOrThrow(c, json, force) } catch (_: Exception) { Result.Failed }

    private fun writeOrThrow(c: Context, json: String, force: Boolean): Result {
        val data = json.toByteArray(Charsets.UTF_8)
        val newTotal = Sync.totalOf(json)
        val r = c.contentResolver
        val col = MediaStore.Downloads.EXTERNAL_CONTENT_URI
        var target: Uri? = null
        val extras = ArrayList<Uri>()
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            // "PumpItUp-backup.json" and the copies Android names "PumpItUp-backup (1).json"; newest first.
            r.query(col, arrayOf(MediaStore.MediaColumns._ID), MediaStore.MediaColumns.DISPLAY_NAME + " LIKE ?", arrayOf("PumpItUp-backup%.json"), MediaStore.MediaColumns.DATE_MODIFIED + " DESC")?.use { cur ->
                while (cur.moveToNext()) {
                    val u = ContentUris.withAppendedId(col, cur.getLong(0))
                    if (target == null && canWrite(r, u)) target = u else extras += u
                }
            }
            val t = target
            if (t != null) {
                if (!force && Sync.totalOf(readText(r, t) ?: "") > newTotal) return Result.Skipped
                r.openOutputStream(t, "wt")?.use { it.write(data) } ?: return Result.Failed
                cleanUp(r, extras, newTotal)
                return Result.Saved
            }
            val v = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, NAME)
                put(MediaStore.MediaColumns.MIME_TYPE, "application/json")
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            }
            val u = r.insert(col, v) ?: return Result.Failed
            r.openOutputStream(u, "wt")?.use { it.write(data) } ?: return Result.Failed
            cleanUp(r, extras, newTotal)
            return Result.Saved
        } else {
            @Suppress("DEPRECATION")
            val d = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            d.mkdirs()
            val f = File(d, NAME)
            if (!force && f.exists() && Sync.totalOf(f.readText()) > newTotal) return Result.Skipped
            f.writeBytes(data)
            return Result.Saved
        }
    }
}
