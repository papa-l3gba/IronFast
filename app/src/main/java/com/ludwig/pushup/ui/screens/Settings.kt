package com.ludwig.pushup.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ludwig.pushup.AppCtl
import com.ludwig.pushup.data.Day
import com.ludwig.pushup.data.Fmt
import com.ludwig.pushup.ui.components.ButtonRow
import com.ludwig.pushup.ui.components.CardHead
import com.ludwig.pushup.ui.components.Glass
import com.ludwig.pushup.ui.components.GroupLabel
import com.ludwig.pushup.ui.components.Ic
import com.ludwig.pushup.ui.components.Mini
import com.ludwig.pushup.ui.components.Note
import com.ludwig.pushup.ui.components.TimeField
import com.ludwig.pushup.ui.components.press
import com.ludwig.pushup.ui.theme.C

private val DAYS = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

/** Ready-made weekly plans (index 0 = Monday). */
private val PRESETS: List<Pair<String, List<List<String>>?>> = listOf(
    "Push-ups daily" to List(7) { listOf("push") },
    "Upper body 3×" to listOf(listOf("push", "bench", "db"), listOf(), listOf("push", "bench", "db"), listOf(), listOf("push", "bench", "db"), listOf(), listOf()),
    "Mix" to listOf(listOf("push", "db"), listOf("push", "bench"), listOf("push", "db"), listOf("push", "bench"), listOf("push", "db"), listOf("push"), listOf("push")),
    "Rest weekends" to listOf(listOf("push", "bench"), listOf("push", "db"), listOf("push", "bench"), listOf("push", "db"), listOf("push", "bench"), listOf(), listOf()),
    "No plan" to null,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(ctl: AppCtl) {
    val acc = ctl.ex.acc
    val d = ctl.data
    ScreenColumn(topGlow(acc, .18f)) {
        PageTitle("SET", "TINGS", acc)

        GroupLabel("Training")
        Glass {
            CardHead("Weekly plan", Ic.calendar)
            FlowRow(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                PRESETS.forEach { (name, days) -> Mini(name, { ctl.setPlan(days) }, primary = d.plan.days == days, acc = acc, small = true) }
            }
            val tw = Day.wd(Day.today())
            for (i in 0 until 7) {
                val on = d.plan.days?.getOrNull(i) ?: emptyList()
                FlowRow(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(DAYS[i], Modifier.width(40.dp), color = if (i == tw) C.Txt else C.Dim, fontSize = 12.sp, fontWeight = if (i == tw) FontWeight.ExtraBold else FontWeight.Normal, letterSpacing = 1.sp)
                    d.exercises.forEach { x ->
                        val sel = x.id in on
                        Box(
                            Modifier.weight(1f).height(32.dp).clip(RoundedCornerShape(10.dp)).background(if (sel) x.acc else Color(0xFF101014))
                                .border(1.dp, if (sel) x.acc else Color(0xFF23232A), RoundedCornerShape(10.dp)).press({ ctl.togglePlan(i, x.id) }).padding(horizontal = 6.dp),
                            contentAlignment = Alignment.Center,
                        ) { Text(x.shortName, color = if (sel) Color.Black else C.Dim, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    }
                }
            }
        }

        GroupLabel("Notifications")
        Glass {
            CardHead("Daily reminder", Ic.bell)
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                TimeField(ctl.remH, ctl.remM, { h, m -> ctl.setReminder(ctl.remOn, h, m) })
                Mini("Off", { ctl.setReminder(false, ctl.remH, ctl.remM) }, primary = !ctl.remOn, acc = acc)
                Mini("On", { ctl.setReminder(true, ctl.remH, ctl.remM) }, primary = ctl.remOn, acc = acc)
            }
            val t = Fmt.pad(ctl.remH) + ":" + Fmt.pad(ctl.remM)
            Note(if (ctl.remOn) "Every day at $t, skipped if you already trained that day" else "Off")
        }

        GroupLabel("Backup & sync")
        Glass {
            CardHead("Google Drive sync", Ic.cloud)
            Note(ctl.driveMsg.ifEmpty { ctl.driveStatusText() }, top = 0.dp)
            ButtonRow {
                if (!ctl.drive.on) Mini("Sign in with Google", { ctl.driveSignIn() }, primary = true, acc = acc)
                else {
                    Mini("Sync now", { ctl.cloudSync() }, primary = true, acc = acc)
                    Mini("Sign out", { ctl.driveSignOut() })
                }
            }
        }
        Glass {
            CardHead("Backup file", Ic.save)
            ButtonRow(top = 0.dp) {
                Mini("Back up now", { ctl.backup(true) }, primary = true, acc = acc)
                Mini("Save to Drive", { ctl.exportFile() }, primary = true, acc = acc)
                Mini("Restore", { ctl.restoreAsk?.invoke() })
            }
            Note("Auto backup")
            ButtonRow(top = 4.dp) {
                Mini("Off", { ctl.setAutoBackup(false) }, primary = !d.autoBackup, acc = acc)
                Mini("On", { ctl.setAutoBackup(true) }, primary = d.autoBackup, acc = acc)
            }
            Note(
                ctl.backupMsg.ifEmpty {
                    if (!d.autoBackup) "Off: tap Back up now to save to Downloads/PumpItUp-backup.json (all exercises)"
                    else "On: after each workout it updates the same backup file in Downloads"
                },
            )
        }
        GroupLabel("App")
        Glass {
            CardHead("Updates", Ic.down)
            Note("Installed: version " + ctl.updater.current, top = 0.dp, color = C.Soft)
            if (ctl.updateMsg.isNotEmpty()) Note(ctl.updateMsg, top = 4.dp)
            ctl.updateProgress?.let { UpdateBar(it, acc) }
            ButtonRow {
                val u = ctl.update
                if (u != null) {
                    Mini(if (ctl.updateBusy) "Downloading…" else "Install ${u.version}", { ctl.downloadUpdate() }, primary = true, acc = acc)
                    Mini("Open GitHub", { ctl.updater.openPage(u.pageUrl) })
                } else Mini(if (ctl.updateBusy) "Checking…" else "Check for updates", { ctl.checkUpdate() }, primary = true, acc = acc)
            }
        }
    }
}

/** Thin download bar; p < 0 means size unknown. */
@Composable
fun UpdateBar(p: Float, acc: Color) {
    Box(Modifier.fillMaxWidth().padding(top = 10.dp).height(6.dp).clip(RoundedCornerShape(3.dp)).background(Color.White.copy(alpha = .08f))) {
        Box(Modifier.fillMaxWidth(if (p < 0) 1f else p.coerceIn(0.02f, 1f)).height(6.dp).clip(RoundedCornerShape(3.dp)).background(if (p < 0) acc.copy(alpha = .5f) else acc))
    }
}
