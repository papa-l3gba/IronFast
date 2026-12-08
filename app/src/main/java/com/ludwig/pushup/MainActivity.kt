package com.ludwig.pushup

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ludwig.pushup.data.Migration
import com.ludwig.pushup.ui.screens.AppRoot
import com.ludwig.pushup.ui.theme.C
import com.ludwig.pushup.ui.theme.IronTheme

class MainActivity : ComponentActivity() {
    private var ctl by mutableStateOf<AppCtl?>(null)
    private var askedNotify = false
    private var permDone: ((Boolean) -> Unit)? = null
    private var pendingExport: String? = null

    private lateinit var permLauncher: ActivityResultLauncher<Array<String>>
    private lateinit var authLauncher: ActivityResultLauncher<IntentSenderRequest>
    private lateinit var exportLauncher: ActivityResultLauncher<String>
    private lateinit var restoreLauncher: ActivityResultLauncher<Array<String>>

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        permLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
            val cb = permDone
            permDone = null
            cb?.invoke(r.values.all { it })
        }
        authLauncher = registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
            ctl?.drive?.onAuthResult(r.resultCode, r.data)
        }
        exportLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
            val json = pendingExport
            pendingExport = null
            val c = ctl ?: return@registerForActivityResult
            if (uri == null || json == null) { c.backupMsg = "Cancelled"; return@registerForActivityResult }
            c.backupMsg = try {
                contentResolver.openOutputStream(uri, "wt")?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                "Saved where you chose · " + com.ludwig.pushup.data.Fmt.time(System.currentTimeMillis())
            } catch (_: Exception) { "Backup failed" }
        }
        restoreLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            val c = ctl ?: return@registerForActivityResult
            if (uri == null) return@registerForActivityResult
            val text = try { contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) } } catch (_: Exception) { null }
            c.restore(text)
        }

        AlertReceiver.ensureChannel(this)
        WorkoutService.ensureChannel(this)
        ReminderReceiver.schedule(this)

        setContent {
            IronTheme {
                val c = ctl
                if (c == null) Splash() else AppRoot(c) { leave() }
            }
        }

        val existing = IronApp.ctl
        if (existing != null) attach(existing)
        else if (Migration.needed(this)) Migration.run(this) { start() }
        else start()
    }

    private fun start() {
        val c = IronApp.ctl ?: AppCtl(applicationContext).also { IronApp.ctl = it }
        attach(c)
    }

    /** Connect the app's brain to this screen: permission prompts, Google sign-in and file pickers. */
    private fun attach(c: AppCtl) {
        c.permissionAsk = { perms, done ->
            val missing = perms.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
            if (missing.isEmpty()) done(true) else { permDone = done; permLauncher.launch(missing.toTypedArray()) }
        }
        c.notifyAsk = {
            if (Build.VERSION.SDK_INT >= 33 && !askedNotify && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                askedNotify = true
                permDone = null
                permLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
            }
        }
        c.drive.launchAuth = { sender -> authLauncher.launch(IntentSenderRequest.Builder(sender).build()) }
        c.exportAsk = { json -> pendingExport = json; exportLauncher.launch("PumpItUp-backup.json") }
        c.restoreAsk = { restoreLauncher.launch(arrayOf("*/*")) }
        ctl = c
        if (lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) onShown(c)
        if (c.drive.on) window.decorView.postDelayed({ c.cloudSync() }, 1500)
    }

    private fun onShown(c: AppCtl) {
        AlertReceiver.cancel(this)
        c.onVisible()
    }

    override fun onStart() {
        super.onStart()
        ctl?.let { onShown(it) }
    }

    override fun onStop() {
        ctl?.let { c ->
            c.onHidden()
            // A rest timer is running: let the system ring when it ends, even with the screen off.
            if (c.engine.running && !c.engine.paused && c.alertAt > System.currentTimeMillis() + 300) AlertReceiver.schedule(this, c.alertAt, c.alertTitle, c.alertText)
        }
        super.onStop()
    }

    /** Back on Home: during a workout keep it running in the background, otherwise close as usual. */
    private fun leave() {
        if (ctl?.engine?.running == true) moveTaskToBack(true) else finish()
    }

    override fun onDestroy() {
        ctl?.let { c ->
            if (c.permissionAsk != null && isFinishing) {
                c.permissionAsk = null; c.notifyAsk = null; c.exportAsk = null; c.restoreAsk = null; c.drive.launchAuth = null
            }
        }
        super.onDestroy()
    }
}

@androidx.compose.runtime.Composable
private fun Splash() {
    Box(Modifier.fillMaxSize().background(C.Bg), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(color = C.Green)
            Text("Getting your workouts ready…", Modifier.padding(top = 16.dp), color = C.Dim, fontSize = 14.sp)
        }
    }
}
