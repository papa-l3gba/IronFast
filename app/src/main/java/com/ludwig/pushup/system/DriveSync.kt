package com.ludwig.pushup.system

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.os.Handler
import android.os.Looper
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.ludwig.pushup.Prefs
import com.ludwig.pushup.data.arr
import com.ludwig.pushup.data.obj
import com.ludwig.pushup.data.parseJson
import com.ludwig.pushup.data.str
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.Executors

/**
 * Instant sync to your own Google Drive, in the hidden app folder (appDataFolder) only this app can see.
 * One file, pumpitup-sync.json (same as the old app, so both versions share it).
 */
class DriveSync(private val ctx: Context) {
    private val bg = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    @Volatile private var token: String? = null
    @Volatile private var tokenAt = 0L
    private var pending: ((String?, String?) -> Unit)? = null

    /** The activity shows Google's sign-in screen with this. */
    var launchAuth: ((IntentSender) -> Unit)? = null

    private val p get() = Prefs.of(ctx)
    val on: Boolean get() = p.getBoolean("drive_on", false)
    val email: String get() = p.getString("drive_email", "") ?: ""
    val last: Long get() = p.getLong("drive_last", 0)

    /** ok(email) or fail(message), on the main thread. */
    fun signIn(done: (ok: Boolean, msg: String) -> Unit) {
        getToken(true) { t, why ->
            if (t == null) { done(false, nice(why)); return@getToken }
            p.edit().putBoolean("drive_on", true).apply()
            bg.execute {
                val email = runCatching { parseJson(http("GET", "${API}about?fields=user(emailAddress)", t, null, null)).obj?.get("user").obj?.str("emailAddress") ?: "" }.getOrDefault("")
                p.edit().putString("drive_email", email).apply()
                main.post { done(true, email) }
            }
        }
    }

    fun signOut() {
        token = null
        p.edit().putBoolean("drive_on", false).remove("drive_email").remove("drive_id").apply()
    }

    /** Download the Drive copy (empty text if there is none yet). result: text, or null + error. needSignIn = true when Google wants a new sign-in. */
    fun download(done: (text: String?, err: String?, needSignIn: Boolean) -> Unit) {
        getToken(false) { t, why ->
            if (t == null) { done(null, nice(why), true); return@getToken }
            bg.execute {
                try {
                    val id = fileId(t)
                    val text = if (id == null) "" else http("GET", "${API}files/$id?alt=media", t, null, null)
                    main.post { done(text, null, false) }
                } catch (e: Exception) { main.post { done(null, failed(e), false) } }
            }
        }
    }

    fun upload(json: String, done: (savedAt: Long?, err: String?, needSignIn: Boolean) -> Unit) {
        getToken(false) { t, why ->
            if (t == null) { done(null, nice(why), true); return@getToken }
            bg.execute {
                try {
                    val data = json.toByteArray(Charsets.UTF_8)
                    val id = fileId(t)
                    if (id != null) {
                        http("PATCH", "$UP/$id?uploadType=media", t, "application/json", data)
                    } else {
                        val b = "pumpitup_part"
                        val body = ByteArrayOutputStream()
                        body.write(("--$b\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n{\"name\":\"$FILE\",\"parents\":[\"appDataFolder\"]}\r\n--$b\r\nContent-Type: application/json\r\n\r\n").toByteArray())
                        body.write(data)
                        body.write("\r\n--$b--".toByteArray())
                        val r = http("POST", "$UP?uploadType=multipart&fields=id", t, "multipart/related; boundary=$b", body.toByteArray())
                        p.edit().putString("drive_id", parseJson(r).obj?.str("id") ?: "").apply()
                    }
                    val now = System.currentTimeMillis()
                    p.edit().putLong("drive_last", now).apply()
                    main.post { done(now, null, false) }
                } catch (e: Exception) { main.post { done(null, failed(e), false) } }
            }
        }
    }

    /** Google's sign-in screen closed. */
    fun onAuthResult(resultCode: Int, data: Intent?) {
        val cb = pending ?: return
        pending = null
        if (resultCode != Activity.RESULT_OK) { cb(null, "cancelled"); return }
        try {
            val r = Identity.getAuthorizationClient(ctx).getAuthorizationResultFromIntent(data)
            val t = r.accessToken ?: run { cb(null, "no access"); return }
            token = t; tokenAt = System.currentTimeMillis()
            cb(t, null)
        } catch (e: Exception) { cb(null, e.message) }
    }

    private fun getToken(interactive: Boolean, cb: (String?, String?) -> Unit) {
        token?.let { if (System.currentTimeMillis() - tokenAt < 40 * 60 * 1000L) { cb(it, null); return } }
        main.post {
            try {
                val req = AuthorizationRequest.builder().setRequestedScopes(listOf(Scope(SCOPE))).build()
                Identity.getAuthorizationClient(ctx).authorize(req)
                    .addOnSuccessListener { r ->
                        if (r.hasResolution()) {
                            val pi = r.pendingIntent
                            val launch = launchAuth
                            if (!interactive || pi == null || launch == null) { cb(null, "signin"); return@addOnSuccessListener }
                            pending = cb
                            try { launch(pi.intentSender) } catch (e: Exception) { pending = null; cb(null, e.message) }
                        } else {
                            val t = r.accessToken
                            if (t != null) { token = t; tokenAt = System.currentTimeMillis(); cb(t, null) } else cb(null, "no access")
                        }
                    }
                    .addOnFailureListener { e -> cb(null, e.message) }
            } catch (e: Exception) { cb(null, e.message) }
        }
    }

    private fun fileId(t: String): String? {
        val q = URLEncoder.encode("name='$FILE'", "UTF-8")
        val f = parseJson(http("GET", "${API}files?spaces=appDataFolder&orderBy=modifiedTime%20desc&fields=files(id)&q=$q", t, null, null)).obj?.get("files").arr
        return f?.firstOrNull().obj?.str("id")
    }

    private fun failed(e: Exception): String {
        if (e is AuthError) { token = null; return "Google sign-in expired, trying again next time" }
        return nice(e.message)
    }

    private class AuthError : Exception()

    private fun http(method: String, url: String, token: String, ctype: String?, body: ByteArray?): String {
        val c = URL(url).openConnection() as HttpURLConnection
        if (method == "PATCH") { c.requestMethod = "POST"; c.setRequestProperty("X-HTTP-Method-Override", "PATCH") } else c.requestMethod = method
        c.setRequestProperty("Authorization", "Bearer $token")
        c.connectTimeout = 15000
        c.readTimeout = 20000
        if (body != null) {
            c.doOutput = true
            c.setRequestProperty("Content-Type", ctype)
            c.outputStream.use { it.write(body) }
        }
        val code = c.responseCode
        val s = (if (code < 400) c.inputStream else c.errorStream)?.use { it.readBytes().toString(Charsets.UTF_8) } ?: ""
        c.disconnect()
        if (code == 401) throw AuthError()
        if (code >= 400) throw Exception("Drive error $code")
        return s
    }

    companion object {
        private const val SCOPE = "https://www.googleapis.com/auth/drive.appdata"
        private const val FILE = "pumpitup-sync.json"
        private const val API = "https://www.googleapis.com/drive/v3/"
        private const val UP = "https://www.googleapis.com/upload/drive/v3/files"

        fun nice(why: String?): String = when {
            why == null -> "Sync failed"
            why.contains("cancelled") -> "Sign-in cancelled"
            why.contains("signin") -> "Tap Sign in with Google again"
            why.contains("10:") || why.contains("DEVELOPER_ERROR") -> "Google setup not finished (check the SHA-1 and package name)"
            why.contains("Unable to resolve host") || why.contains("timeout") -> "No internet, will sync later"
            why.length > 120 -> why.substring(0, 120)
            else -> why
        }
    }
}
