package com.ludwig.pushup

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import com.ludwig.pushup.data.AppData
import com.ludwig.pushup.data.BwEntry
import com.ludwig.pushup.data.CustomEx
import com.ludwig.pushup.data.Day
import com.ludwig.pushup.data.ExDef
import com.ludwig.pushup.data.Fmt
import com.ludwig.pushup.data.Lim
import com.ludwig.pushup.data.Plan
import com.ludwig.pushup.data.Repo
import com.ludwig.pushup.data.Sync
import com.ludwig.pushup.data.Water
import com.ludwig.pushup.data.repsFor
import com.ludwig.pushup.logic.Badge
import com.ludwig.pushup.logic.Badges
import com.ludwig.pushup.logic.Stats
import com.ludwig.pushup.logic.Weeks
import com.ludwig.pushup.system.BackupFile
import com.ludwig.pushup.system.DriveSync
import com.ludwig.pushup.system.HcRead
import com.ludwig.pushup.system.HcWorkout
import com.ludwig.pushup.system.HealthBridge
import com.ludwig.pushup.system.Updater
import com.ludwig.pushup.workout.MediaState
import com.ludwig.pushup.workout.Phase
import com.ludwig.pushup.workout.Sounds
import com.ludwig.pushup.workout.WorkoutEngine
import com.ludwig.pushup.workout.WorkoutHost
import java.util.concurrent.Executors
import kotlin.math.roundToInt

/** The sections of the app. */
enum class Screen { Home, Workout, Progress, History, Badges, Settings, Fasting, Walking }

/** Pop-ups shown over everything. */
data class Celebration(val ex: ExDef, val sum: Int, val sets: Int, val time: Double, val ask: Boolean, val title: String, val msg: String)
data class Confetti(val colors: List<Color>, val count: Int, val key: Int)

/**
 * The app's brain: data, the workout, Samsung Health, Drive, and which screen / pop-up is showing.
 * Lives as long as the app process (not the screen), so the workout keeps going behind the lock screen.
 */
class AppCtl(val ctx: Context) : WorkoutHost {
    val repo = Repo(ctx)
    override val sounds = Sounds(ctx)
    val engine = WorkoutEngine(this)
    val drive = DriveSync(ctx)
    val updater = Updater(ctx)
    val health = HealthBridge(ctx, ::onHealthRead) { ok -> if (ok) toast("Saved to Samsung Health ✓") }
    private val main = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()

    override val data: AppData get() = repo.data
    override fun updateData(f: (AppData) -> AppData) = repo.update(true, f)

    // ---------- navigation and pop-ups ----------
    var screen by mutableStateOf(Screen.Home)
    var celebration by mutableStateOf<Celebration?>(null)
    var records by mutableStateOf<Pair<String, List<Triple<String, String, String>>>?>(null)
    var badgeShown by mutableStateOf<Badge?>(null)
    private val badgeQueue = mutableStateListOf<Badge>()
    val badgesWaiting: Int get() = badgeQueue.size
    var levelUp by mutableStateOf<String?>(null)
    var weekShown by mutableStateOf(false)
    /** exercise dialog: null = closed, "" = new exercise, else the id being edited */
    var exDialog by mutableStateOf<String?>(null)
    var toastText by mutableStateOf<String?>(null)
    var toastKey by mutableIntStateOf(0)
    var confetti by mutableStateOf<Confetti?>(null)
    var driveMsg by mutableStateOf("")
    var backupMsg by mutableStateOf("")
    /** Progress screen: History list filter and length */
    var permissionAsk: ((Array<String>, (Boolean) -> Unit) -> Unit)? = null
    var notifyAsk: (() -> Unit)? = null
    /** Save the backup where the user chooses (Android file picker) / pick a file to restore. Set by the activity. */
    var exportAsk: ((String) -> Unit)? = null
    var restoreAsk: (() -> Unit)? = null
    var visible = false
        private set

    fun go(s: Screen) {
        sounds.vib(6)
        screen = s
    }

    fun toast(t: String) { toastText = t; toastKey++ }

    fun confetti(colors: List<Color>, n: Int) { confetti = Confetti(colors, n, (confetti?.key ?: 0) + 1) }

    // ---------- visibility ----------

    fun onVisible() {
        visible = true
        engine.step()
        health.refreshStatus()
        health.start()
        if (health.on) health.refresh()
        main.postDelayed(::weekCheck, 1500)
        if (pendingInstall != null && updater.canInstall()) installUpdate()
        else if (System.currentTimeMillis() - updater.lastCheck > 12 * 3_600_000L) main.postDelayed({ checkUpdate(quiet = true) }, 3000)
    }

    fun onHidden() {
        visible = false
        health.stop()
        repo.flush()
    }

    // ---------- the workout ----------

    val ex: ExDef get() = data.currentEx

    /** Open on the first planned exercise not done yet today. */
    private fun openOnPlanned() {
        val tk = Day.todayKey()
        val p = data.planFor(tk).filter { data.entry(it, tk)?.done != true }
        if (p.isNotEmpty() && data.current !in p) repo.update(false) { it.copy(current = p[0]) }
    }

    fun setEx(id: String) {
        if (engine.running || data.ex(id) == null || id == data.current) return
        repo.update(false) { it.copy(current = id) }
        engine.reset()
        sounds.vib(8)
    }

    /** k: "first" (level or reps), "sets", "rest", "kg"; d = step direction */
    fun step(k: String, d: Int) {
        val e = ex
        val s = data.settingsOf(e)
        val key = if (k == "first") (if (e.isPush) "level" else "reps") else k
        if (engine.running && key != "rest" && key != "kg") return
        val n = when (key) {
            "level" -> s.copy(level = (s.level + d).coerceIn(Lim.level))
            "reps" -> s.copy(reps = (s.reps + d).coerceIn(Lim.reps))
            "sets" -> s.copy(sets = (s.sets + d).coerceIn(Lim.sets))
            "rest" -> s.copy(rest = (s.rest + d * 5).coerceIn(Lim.rest))
            "kg" -> s.copy(kg = (Math.round((s.kg + d * e.kgStep) * 10) / 10.0).coerceIn(0.0, Lim.KG_MAX))
            else -> s
        }
        sounds.vib(8)
        repo.update { it.withSettings(e.id, n) }
        engine.settingsChanged()
    }

    fun setOneArm(one: Int) {
        if (engine.running) return
        sounds.vib(8)
        repo.update { it.withSettings(ex.id, it.settingsOf(ex).copy(one = one)) }
    }

    override fun askNotify() { notifyAsk?.invoke() }

    override fun onFinished(ex: ExDef, startMs: Long, endMs: Long, reps: Int, sets: Int, lbs: Double) {
        health.writeWorkout(HcWorkout(ex.id, ex.name, startMs, endMs, reps, sets, lbs, Fmt.kg(lbs)))
        autoBackup()
    }

    override fun showCelebration() {
        main.postDelayed({
            if (engine.ph != Phase.Done) return@postDelayed
            val e = data.ex(engine.fx) ?: ex
            val day = engine.dk
            val logged = day != null && (data.entry(e.id, day)?.r ?: 0) > 0
            val c = CHEER.random()
            celebration = Celebration(e, engine.sum, data.settingsOf(e).sets, engine.wt, logged, c.first, c.second)
            confetti(listOf(e.acc, Color(0xFFFFD84F), Color(0xFF31E6FF), Color.White, Color(0xFFFF4FD8), Color(0xFF2EE6A6)), 60)
            sounds.run(listOf(523.0, 659.0, 784.0, 1047.0, 1319.0), .2, .16, 110, 300)
            main.postDelayed({ sounds.vib(40, 40, 40, 40, 120) }, 1150)
        }, 350)
    }

    /** f = 0 skip, 1 easy, 2 normal, 3 hard */
    fun closeCelebration(f: Int) {
        val c = celebration ?: return
        celebration = null
        val fx = engine.fx
        val day = engine.dk
        if (f > 0 && fx != null && day != null) {
            val e = data.entry(fx, day)
            if (e != null) {
                repo.update { it.withLog(fx, day, e.copy(f = f, m = System.currentTimeMillis())) }
                autoBackup()
            }
        }
        if (engine.ph == Phase.Done && fx == data.current) {
            val m = engine.takeRecords()
            if (m.isNotEmpty()) main.postDelayed({ showRecords(c.ex, m) }, 700)
        }
        checkBadgesSoon()
        if (f == 1 && fx != null) levelUpCheck(fx)
    }

    private fun showRecords(e: ExDef, m: List<Triple<String, String, String>>) {
        records = e.name to m
        confetti(listOf(e.acc, Color(0xFFFFD84F), Color(0xFF31E6FF), Color.White, Color(0xFFFF4FD8)), 40)
        sounds.run(listOf(523.0, 659.0, 784.0, 1047.0), .18, .18, 120)
        sounds.vib(60, 40, 60, 40, 160)
        main.postDelayed({ if (records?.second == m) records = null }, 5000)
    }

    override fun alertChanged(at: Long, title: String, text: String) {
        alertAt = at; alertTitle = title; alertText = text
        // Changed from the lock screen while the app is hidden: update the system alarm right away.
        if (!visible) {
            if (at > System.currentTimeMillis() + 300) AlertReceiver.schedule(ctx, at, title, text) else AlertReceiver.cancel(ctx)
        }
    }

    var alertAt = 0L; private set
    var alertTitle = ""; private set
    var alertText = ""; private set

    override fun mediaChanged(m: MediaState?) = WorkoutService.update(ctx, m)

    // ---------- level up after 3 "Easy" in a row ----------

    private fun levelUpCheck(x: String) {
        val l = data.logOf(x)
        val ks = l.keys.filter { (l[it]?.r ?: 0) > 0 && l[it]?.f != null }.sorted().takeLast(3)
        if (ks.size < 3 || !ks.all { l[it]?.f == 1 }) return
        if (data.levelSeen[x] == ks[2]) return
        repo.update(false) { it.copy(levelSeen = it.levelSeen + (x to ks[2])) }
        val e = data.ex(x) ?: return
        val o = data.settingsOf(e)
        if (if (e.isPush) o.level >= Lim.level.last else o.reps >= Lim.reps.last) return
        fun show() {
            if (celebration != null || badgeShown != null) { main.postDelayed(::show, 1500); return }
            levelUp = x
            sounds.vib(20)
        }
        main.postDelayed(::show, 1600)
    }

    fun levelUpAnswer(yes: Boolean) {
        val x = levelUp ?: return
        levelUp = null
        if (!yes) return
        val e = data.ex(x) ?: return
        val o = data.settingsOf(e)
        val n = if (e.isPush) o.copy(level = minOf(Lim.level.last, o.level + 1)) else o.copy(reps = minOf(Lim.reps.last, o.reps + 1))
        repo.update { it.withSettings(x, n) }
        sounds.vib(30, 40, 80)
        toast("Level up! Now " + n.repsFor(e) + " reps per set")
    }

    // ---------- badges ----------

    private val badgeCheck = Runnable { if (!engine.running) checkBadges() }
    fun checkBadgesSoon() { main.removeCallbacks(badgeCheck); main.postDelayed(badgeCheck, 900) }

    private fun checkBadges() {
        val nw = Badges.newlyEarned(data)
        if (nw.isEmpty()) return
        val now = System.currentTimeMillis()
        repo.update { d -> d.copy(badges = d.badges + nw.associate { it.id to now }, badgesKnown = true) }
        badgeQueue.addAll(nw)
        showNextBadge()
    }

    fun replayBadge(b: Badge) { badgeQueue.add(0, b); showNextBadge() }

    private fun showNextBadge() {
        if (badgeShown != null || badgeQueue.isEmpty()) return
        if (celebration != null || records != null) { main.postDelayed(::showNextBadge, 1200); return }
        val b = badgeQueue.removeAt(0)
        badgeShown = b
        sounds.vib(30, 40, 30, 40, 120)
        sounds.beep(784.0, .18, .25); sounds.beep(1175.0, .35, .25, 160)
        confetti(listOf(b.tier.light, Color.White, b.tier.dark, Color(0xFF31E6FF)), 60)
    }

    fun closeBadge() {
        badgeShown = null
        main.postDelayed(::showNextBadge, 350)
    }

    // ---------- weekly summary on Sundays ----------

    fun weekCheck() {
        val d = Day.today()
        if (d.dayOfWeek != java.time.DayOfWeek.SUNDAY) return
        val k = Day.key(d)
        if (data.weekSeen == k) return
        val o = Weeks.data(data, 0)
        if (o.reps == 0 && o.fasts == 0) return
        if (engine.running || celebration != null || badgeShown != null) { main.postDelayed(::weekCheck, 5000); return }
        repo.update(false) { it.copy(weekSeen = k) }
        weekShown = true
        sounds.vib(20, 30, 20)
        if (o.days >= 3) confetti(listOf(ex.acc, Color(0xFF22C55E), Color(0xFFFFD84F), Color.White), 50)
    }

    // ---------- your own exercises ----------

    fun saveExercise(id: String?, name: String, color: String, weighted: Boolean) {
        val now = System.currentTimeMillis()
        val nid = id ?: ("c" + java.lang.Long.toString(now, 36))
        repo.update { d ->
            val list = d.custom.toMutableList()
            val i = list.indexOfFirst { it.id == nid }
            val c = CustomEx(nid, name, color, weighted, now, false)
            if (i < 0) list += c else list[i] = c
            d.copy(custom = list, current = nid)
        }
        engine.reset()
        exDialog = null
    }

    fun deleteExercise(id: String) {
        repo.update { d ->
            val list = d.custom.map { if (it.id == id) it.copy(del = true, m = System.currentTimeMillis()) else it }
            var plan = d.plan
            if (plan.days != null) {
                val days = plan.days!!.map { day -> day.filter { it != id } }
                plan = if (days.none { it.isNotEmpty() }) Plan(null, plan.since, System.currentTimeMillis()) else plan.copy(days = days, m = System.currentTimeMillis())
            }
            d.copy(custom = list, plan = plan, current = "push")
        }
        engine.reset()
        exDialog = null
    }

    // ---------- weekly plan ----------

    fun setPlan(days: List<List<String>>?) {
        val now = System.currentTimeMillis()
        repo.update { d ->
            val keep = days?.takeIf { dd -> dd.any { it.isNotEmpty() } }
            d.copy(plan = Plan(keep, Day.todayKey(), now))
        }
        sounds.vib(10)
    }

    fun togglePlan(day: Int, x: String) {
        val now = System.currentTimeMillis()
        repo.update { d ->
            val p = if (d.plan.on) d.plan else Plan(List(7) { emptyList() }, Day.todayKey())
            val days = p.days!!.mapIndexed { i, a ->
                if (i != day) a else if (x in a) a - x else (a + x).sortedBy { d.order.indexOf(it) }
            }
            val keep = days.takeIf { dd -> dd.any { it.isNotEmpty() } }
            d.copy(plan = p.copy(days = keep, m = now))
        }
        sounds.vib(8)
    }

    // ---------- water and body weight ----------

    fun setWater(n: Int) {
        val k = Day.todayKey()
        val v = n.coerceIn(0, 30)
        repo.update { d -> d.copy(fast = d.fast.copy(wt = d.fast.wt + (k to Water(v, System.currentTimeMillis())))) }
        health.writeWater(k, v)
        if (n == WATER_GOAL) { confetti(listOf(Color(0xFF38BDF8), Color(0xFF7DD3FC), Color.White), 40); toast("Water goal done! 💧") }
    }

    fun saveWeight(day: String, w: Double) {
        repo.update { d -> d.copy(bw = d.bw + (day to BwEntry((w * 10).roundToInt() / 10.0, System.currentTimeMillis()))) }
        sounds.vib(10)
    }

    fun deleteWeight(day: String) {
        repo.update { d -> d.copy(bw = d.bw + (day to BwEntry(0.0, System.currentTimeMillis()))) }
    }

    // ---------- fasting: tell the alarms and the widget ----------

    fun fastPush(started: Boolean) {
        val f = data.fast
        val json = "{\"cur\":${f.cur},\"g\":${f.g},\"notify\":${f.notify}}"
        val endTxt = if (f.cur > 0) Fmt.dayName(f.cur + (f.g * 3_600_000).toLong()) + " at " + Fmt.time(f.cur + (f.g * 3_600_000).toLong()) else ""
        FastReceiver.save(ctx, json, started, f.g, endTxt)
    }

    // ---------- walking ----------

    fun setWalkGoal(g: Int) {
        repo.update { d -> d.copy(walk = d.walk.copy(goal = g, gm = System.currentTimeMillis())) }
        toast("Step goal: " + Fmt.n(g))
    }

    // ---------- fasting actions ----------

    private fun newFastId(now: Long) = "f" + java.lang.Long.toString(now, 36)

    fun fastStart(ms: Long) {
        if (data.fast.notify) askNotify()
        val now = System.currentTimeMillis()
        repo.update { d -> d.copy(fast = d.fast.copy(cur = ms, cm = now)) }
        sounds.vib(40, 30, 40)
        toast("Fast started · goal " + Fmt.goalText(data.fast.g))
        fastPush(true)
    }

    fun fastChangeStart(ms: Long) {
        repo.update { d -> d.copy(fast = d.fast.copy(cur = ms, cm = System.currentTimeMillis())) }
        toast("Start time changed")
    }

    fun fastDiscard() {
        repo.update { d -> d.copy(fast = d.fast.copy(cur = 0, cm = System.currentTimeMillis())) }
        toast("Fast discarded")
    }

    /** Ends the running fast and saves it (fasts under a minute are just cancelled). */
    fun fastSaveEnd(s: Long, e: Long) {
        val now = System.currentTimeMillis()
        val el = e - s
        val g = data.fast.g
        repo.update { d ->
            val list = if (el >= 60000) d.fast.list + com.ludwig.pushup.data.Fast(newFastId(now), s, e, g, now) else d.fast.list
            d.copy(fast = d.fast.copy(cur = 0, cm = now, list = list))
        }
        if (el >= g * 3_600_000) { confetti(listOf(Color(0xFF22C55E), Color(0xFF4ADE80), Color(0xFFBBF7D0), Color.White), 70); toast("Great job! " + Fmt.dur(el) + " fast saved") }
        else toast(if (el >= 60000) "Fast saved · " + Fmt.dur(el) else "Fast cancelled")
        sounds.vib(60, 40, 120)
    }

    fun setFastGoal(g: Double) {
        if (g == data.fast.g) return
        repo.update { d -> d.copy(fast = d.fast.copy(g = g, cm = System.currentTimeMillis())) }
        sounds.vib(10)
        toast("Goal: " + Fmt.goalLong(g))
    }

    fun toggleFastNotify() {
        val on = !data.fast.notify
        repo.update { d -> d.copy(fast = d.fast.copy(nt = on, cm = System.currentTimeMillis())) }
        sounds.vib(8)
        if (on) askNotify()
        toast(if (on) "Notifications on" else "Notifications off")
    }

    /** Add (id = null) or change a finished fast. */
    fun saveFast(id: String?, s: Long, e: Long, g: Double) {
        val now = System.currentTimeMillis()
        repo.update { d ->
            val list = if (id == null) d.fast.list + com.ludwig.pushup.data.Fast(newFastId(now), s, e, g, now)
            else d.fast.list.map { if (it.id == id) it.copy(s = s, e = e, g = g, m = now) else it }
            d.copy(fast = d.fast.copy(list = list))
        }
    }

    fun deleteFast(id: String) {
        val now = System.currentTimeMillis()
        repo.update { d -> d.copy(fast = d.fast.copy(list = d.fast.list.map { if (it.id == id) it.copy(del = true, m = now) else it })) }
    }

    // ---------- data changed: widget, Drive, badges ----------

    private fun onDataChanged(before: AppData, after: AppData, sync: Boolean) {
        if (before.logs != after.logs || before.plan != after.plan || before.custom != after.custom) pushStats(after)
        if (before.fast.cur != after.fast.cur || before.fast.g != after.fast.g || before.fast.nt != after.fast.nt) fastPush(false)
        if (sync) syncSoon()
        if (before.logs != after.logs || before.fast.list != after.fast.list) checkBadgesSoon()
    }

    private fun pushStats(d: AppData) {
        val s = Stats.widgetStats(d)
        Prefs.of(ctx).edit().putString("stats", s).apply()
        WidgetProvider.updateAll(ctx)
    }

    // ---------- Samsung Health results ----------

    private fun onHealthRead(r: HcRead) {
        val tk = Day.todayKey()
        repo.update(false) { d ->
            var x = d
            if (r.steps != null) {
                val old = d.hc
                x = x.copy(hc = com.ludwig.pushup.data.HcCache(r.steps, r.dist ?: old?.dist ?: emptyMap(), r.walks ?: old?.walks ?: emptyList(), tk, r.hr, System.currentTimeMillis(), r.err ?: ""))
            } else if (d.hc != null) {
                x = x.copy(hc = d.hc.copy(hr = r.hr ?: d.hc.hr, err = r.err ?: ""))
            }
            // Weight from Samsung Health fills the body weight chart; your own entries always win.
            r.weight?.let { w ->
                val bw = x.bw.toMutableMap()
                for ((k, v) in w) {
                    if (v <= 0) continue
                    val e = bw[k]
                    if (e == null || (e.hc && e.w != v)) bw[k] = BwEntry(v, 1, true)
                }
                x = x.copy(bw = bw)
            }
            x
        }
        health.refreshStatus()
    }

    // ---------- Samsung Health connect / other apps ----------

    /** Ask for the Health Connect permissions, then live steps; both answers lead to [HealthBridge.afterPermissions]. */
    fun connectHealth() {
        health.tried = true
        val ask = permissionAsk ?: return
        val act = {
            if (android.os.Build.VERSION.SDK_INT >= 29 && ctx.checkSelfPermission(HealthBridge.P_ACT) != android.content.pm.PackageManager.PERMISSION_GRANTED)
                ask(arrayOf(HealthBridge.P_ACT)) { health.afterPermissions() }
            else health.afterPermissions()
        }
        if (HealthBridge.supported()) ask(HealthBridge.HEALTH) { act() } else act()
    }

    fun openIntent(i: android.content.Intent): Boolean = try {
        ctx.startActivity(i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)); true
    } catch (_: Exception) { false }

    fun openHealthSettings() { openIntent(health.openSettings()) }

    /** Opens Samsung Health; false when it is not installed. */
    fun openSamsungHealth(): Boolean {
        val i = ctx.packageManager.getLaunchIntentForPackage("com.sec.android.app.shealth") ?: return false
        return openIntent(i)
    }

    fun refreshHealth() { health.refresh(); sounds.vib(10) }

    // ---------- daily reminder ----------

    var remOn by mutableStateOf(Prefs.of(ctx).getBoolean("rem_on", false))
        private set
    var remH by mutableIntStateOf(Prefs.of(ctx).getInt("rem_h", 18))
        private set
    var remM by mutableIntStateOf(Prefs.of(ctx).getInt("rem_m", 0))
        private set

    fun setReminder(on: Boolean, h: Int, m: Int) {
        if (on) askNotify()
        Prefs.of(ctx).edit().putBoolean("rem_on", on).putInt("rem_h", h).putInt("rem_m", m).apply()
        remOn = on; remH = h; remM = m
        ReminderReceiver.schedule(ctx)
        sounds.vib(8)
    }

    fun setAutoBackup(on: Boolean) {
        repo.update(false) { it.copy(autoBackup = on) }
        backupMsg = ""
    }

    fun exportFile() { exportAsk?.invoke(Sync.backupPayload(data)) }

    // ---------- backup file ----------

    fun autoBackup() { if (data.autoBackup) backup(false) }

    fun backup(force: Boolean) {
        val json = Sync.backupPayload(data)
        io.execute {
            val r = BackupFile.write(ctx, json, force)
            main.post {
                backupMsg = when (r) {
                    BackupFile.Result.Saved -> "Backed up to Downloads · " + Fmt.time(System.currentTimeMillis())
                    BackupFile.Result.Skipped -> "Existing backup has more reps — tap Restore first"
                    BackupFile.Result.Failed -> "Backup failed"
                }
            }
        }
    }

    fun restore(text: String?) {
        val r = text?.let { Sync.restore(data, it) }
        if (r == null) { backupMsg = "Not an IronFast backup file"; return }
        repo.update { r.first }
        backupMsg = "Restored · ${r.second} day" + (if (r.second == 1) "" else "s") + " updated"
    }

    // ---------- Google Drive sync: download, merge (newest change wins), upload ----------

    private var syncing = false
    private var again = false
    private val syncRun = Runnable { cloudSync() }

    fun syncSoon() {
        if (!drive.on) return
        main.removeCallbacks(syncRun)
        main.postDelayed(syncRun, 2500)
    }

    fun driveStatusText(): String {
        if (!drive.on) return "Sign in to save every workout to your Google Drive right away and keep your phones in sync."
        val t = if (drive.last > 0) Fmt.pattern(Day.ofMillis(drive.last), "MMM d") + ", " + Fmt.time(drive.last) else "not yet"
        return "On" + (if (drive.email.isNotEmpty()) " · " + drive.email else "") + " · last saved " + t
    }

    fun driveSignIn() {
        driveMsg = "Opening Google sign-in…"
        drive.signIn { ok, msg ->
            if (ok) { driveMsg = "Signed in. Syncing…"; syncing = false; cloudSync() } else driveMsg = msg
        }
    }

    fun driveSignOut() {
        drive.signOut()
        driveMsg = "Signed out. Your workouts stay on this phone."
    }

    fun cloudSync() {
        if (!drive.on) return
        if (syncing) { again = true; return }
        syncing = true
        driveMsg = "Syncing…"
        drive.download { text, err, needSignIn ->
            if (text == null) {
                syncing = false
                if (needSignIn) { drive.signOut(); driveMsg = "Google needs you to sign in again" } else driveMsg = err ?: "Sync failed, will try again later"
                return@download
            }
            if (text.isNotEmpty()) {
                val (d, n) = Sync.mergeDrive(data, text)
                if (n > 0) repo.update(false) { d }
            }
            drive.upload(Sync.syncPayload(data)) { _, e2, need2 ->
                syncing = false
                when {
                    e2 == null -> { driveMsg = ""; if (again) { again = false; cloudSync() } }
                    need2 -> { drive.signOut(); driveMsg = "Google needs you to sign in again" }
                    else -> driveMsg = e2
                }
            }
        }
    }

    // ---------- app updates from GitHub ----------
    /** A newer version found on GitHub, or null. */
    var update by mutableStateOf<Updater.Release?>(null)
    /** Show the "New version" pop-up. */
    var updatePopup by mutableStateOf(false)
    var updateMsg by mutableStateOf("")
    var updateBusy by mutableStateOf(false)
    /** Download progress 0..1, or null when not downloading. */
    var updateProgress by mutableStateOf<Float?>(null)
    private var pendingInstall: java.io.File? = null

    /** Looks on GitHub. quiet = the automatic check when the app opens: says nothing unless there is an update. */
    fun checkUpdate(quiet: Boolean = false) {
        if (updateBusy) return
        if (quiet && engine.running) return
        updateBusy = true
        if (!quiet) updateMsg = "Checking…"
        io.execute {
            val r = try { Result.success(updater.check()) } catch (e: Exception) { Result.failure(e) }
            main.post {
                updateBusy = false
                val rel = r.getOrNull()
                when {
                    r.isFailure -> if (!quiet) updateMsg = "Couldn't reach GitHub. Check your internet and try again."
                    rel == null -> { update = null; if (!quiet) updateMsg = "You have the latest version ✓" }
                    else -> {
                        update = rel
                        updateMsg = "Version ${rel.version} is ready to install"
                        if (!quiet || updater.skipped != rel.version) updatePopup = true
                    }
                }
            }
        }
    }

    fun updateLater() {
        update?.let { updater.skipped = it.version }
        updatePopup = false
    }

    /** Downloads the new APK, then opens Android's installer. */
    fun downloadUpdate() {
        val rel = update ?: return
        if (updateBusy) return
        if (rel.apkUrl.isEmpty()) { updater.openPage(rel.pageUrl); return }
        updateBusy = true
        updateProgress = 0f
        updateMsg = "Downloading ${rel.version}…"
        io.execute {
            val r = try { Result.success(updater.download(rel) { p -> main.post { updateProgress = p } }) } catch (e: Exception) { Result.failure(e) }
            main.post {
                updateBusy = false
                updateProgress = null
                val f = r.getOrNull()
                if (f == null) { updateMsg = "Download failed. Try again, or tap Open GitHub."; return@post }
                pendingInstall = f
                installUpdate()
            }
        }
    }

    private fun installUpdate() {
        val f = pendingInstall ?: return
        if (!updater.canInstall()) {
            updateMsg = "Allow IronFast to install updates, then come back"
            toast("Turn on \"Allow from this source\", then go back")
            updater.openInstallPermission()
            return
        }
        pendingInstall = null
        updatePopup = false
        updateMsg = "Tap Update on the next screen"
        try { updater.install(f) } catch (_: Exception) { updateMsg = "Couldn't open the installer"; updater.openPage(update?.pageUrl ?: Updater.PAGE) }
    }

    init {
        repo.onChange = ::onDataChanged
        // First time: badges already earned from past workouts are given quietly, with one note.
        if (!repo.data.badgesKnown) {
            val earned = Badges.newlyEarned(repo.data)
            val now = System.currentTimeMillis()
            repo.update { d -> d.copy(badges = d.badges + earned.associate { it.id to now }, badgesKnown = true) }
            if (earned.isNotEmpty()) main.postDelayed({ toast("You already earned ${earned.size} badge" + (if (earned.size == 1) "" else "s") + "! See them in Progress") }, 1800)
        }
        pushStats(repo.data)
        fastPush(false)
        if (repo.data.plan.on) openOnPlanned()
    }

    companion object {
        const val WATER_GOAL = 8
        val CHEER = listOf(
            "NICE WORK!" to "You showed up and got it done.", "GOOD JOB!" to "Stronger than yesterday!",
            "WAY TO GO!" to "Another one in the bank.", "BEAST MODE!" to "That was a solid workout.",
            "YOU CRUSHED IT!" to "Keep that streak going!", "WELL DONE!" to "Every rep counts. Proud of you!",
        )
    }
}
