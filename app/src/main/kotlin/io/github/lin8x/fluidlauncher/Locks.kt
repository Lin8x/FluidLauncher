package io.github.lin8x.fluidlauncher

import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.lin8x.fluidlauncher.core.*
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.Executors

/** The key locks use for the launcher's own settings. */
const val SELF = "settings"

/**
 * App locks and decoy mode. There are two sets of PINs and locked apps: yours, and what someone sets up inside decoy mode.
 * Inside it nothing shows that the other one exists, and the pad takes as long for a wrong PIN as for a right one.
 */
object Locks {
    class Sec(var pin: Pins.Hash? = null, var other: Pins.Hash? = null, val locked: MutableSet<String> = LinkedHashSet()) {
        fun json(): JSONObject = JSONObject().put("pin", pin?.toString()).put("other", other?.toString()).put("locked", JSONArray(locked))
        companion object { fun of(o: JSONObject?) = Sec(Pins.Hash.of(o?.optString("pin")), Pins.Hash.of(o?.optString("other")), LinkedHashSet(o?.optJSONArray("locked").strings())) }
    }
    enum class Try { OK, DECOY, EXIT, NO }

    private var mine = Sec(); private var fake = Sec()
    private val sec get() = if (decoy) fake else mine
    var decoy by mutableStateOf(false); private set
    /** Goes up when a lock changes, so icons and pages are drawn again. */
    var version by mutableIntStateOf(0); private set
    /** The apps decoy mode shows. Null until someone chooses: then it's a few ordinary ones. */
    private var chosen: MutableSet<String>? = null
    private val main = Handler(Looper.getMainLooper())
    private val work = Executors.newSingleThreadExecutor { Thread(it, "pin") }

    val hasPin: Boolean get() { version; return sec.pin != null }
    val hasDecoy: Boolean get() { version; return sec.other != null }
    val locked: Set<String> get() { version; return sec.locked }
    /** True when there is a PIN of yours, also while decoy mode is on. */
    val guarded get() = mine.pin != null

    // ---------- keeping it ----------
    private var misses = 0; private var until = 0L
    fun load(boot: Boolean) {
        val o = Disk.read("locks"); mine = Sec.of(o.optJSONObject("a")); fake = Sec.of(o.optJSONObject("b")); chosen = if (o.has("show")) LinkedHashSet(o.optJSONArray("show").strings()) else null
        misses = o.optInt("misses"); if (misses >= 5) until = SystemClock.elapsedRealtime() + Pins.waitMs(misses)
        decoy = mine.other != null && (o.optBoolean("in") || boot && Disk.read("settings").optJSONObject("set")?.optBoolean("decoyStart") == true)
    }
    private fun save() = Disk.write("locks", JSONObject().put("a", mine.json()).put("b", fake.json()).put("misses", misses).put("in", decoy).apply { chosen?.let { put("show", JSONArray(it)) } })
    private fun bump() { version++; save() }
    /** Every app named in here, and the same after an app's entry got a new name. A locked app stays locked. */
    fun keys(): List<String> = listOf(mine, fake).flatMap { it.locked } + chosen.orEmpty()
    fun rename(m: Map<String, String>) {
        if (keys().none { it in m }) return
        for (l in listOfNotNull(mine.locked, fake.locked, chosen)) { val now = l.map { m[it] ?: it }.distinct(); l.clear(); l.addAll(now) }; bump()
    }

    // ---------- checking a PIN ----------
    /** Seconds left to wait after too many wrong tries. */
    fun wait(): Int = ((until - SystemClock.elapsedRealtime() + 999) / 1000).toInt().coerceAtLeast(0)

    fun check(pin: String, then: (Try) -> Unit) = look(pin, then) {
        if (decoy) when (Pins.match(pin, mine.pin, fake.pin)) { 1 -> Try.EXIT; 2 -> Try.OK; else -> Try.NO } else when (Pins.match(pin, mine.pin, mine.other)) { 1 -> Try.OK; 2 -> Try.DECOY; else -> Try.NO }
    }
    /** At the front door both of your PINs work, whichever home is showing. */
    fun homeCheck(pin: String, then: (Try) -> Unit) = look(pin, then) { when (Pins.match(pin, mine.pin, mine.other)) { 1 -> if (decoy) Try.EXIT else Try.OK; 2 -> if (decoy) Try.OK else Try.DECOY; else -> Try.NO } }
    private fun look(pin: String, then: (Try) -> Unit, f: () -> Try) = work.execute {
        val r = f()
        main.post { if (r == Try.NO) { misses++; until = SystemClock.elapsedRealtime() + Pins.waitMs(misses); save() } else if (misses > 0) { misses = 0; save() }; then(r) }
    }

    /** Typing a PIN into search switches between the two homes. After ten wrong numbers it stops looking for ten minutes. */
    private var typedAt = 0L; private var typedN = 0; private var last = ""
    fun typed(q: String) {
        if (!Pins.ok(q) || mine.other == null || q == last || wait() > 0) return
        val now = SystemClock.elapsedRealtime(); if (now - typedAt > 600_000) { typedAt = now; typedN = 0 }; if (typedN >= 10) return
        last = q; val d = decoy
        work.execute { val r = Pins.match(q, if (d) mine.pin else null, if (d) null else mine.other); main.post { if (d != decoy) return@post; if (r == 0) typedN++ else { last = ""; Launcher.closeSearch(true); if (d) leave() else enter() } } }
    }

    fun choose(decoyPin: Boolean, pin: String, then: () -> Unit) = work.execute { val h = Pins.make(pin); main.post { if (decoyPin) sec.other = h else sec.pin = h; allowed = true; bump(); then() } }
    /** True when the other PIN is the same one, so it can't be used twice. */
    fun taken(decoyPin: Boolean, pin: String, then: (Boolean) -> Unit) = work.execute { val r = Pins.match(pin, if (decoyPin) sec.pin else sec.other, null); main.post { then(r == 1) } }
    fun off() { if (decoy) fake = Sec() else { mine = Sec(); chosen = null }; open.clear(); bump() }

    /** Only the second PIN goes. The home screen it opened is kept. */
    fun offDecoy() { sec.other = null; bump() }

    // ---------- locked apps ----------
    private val open = HashMap<String, Long>()
    /** Pages about locks were opened with the PIN and may stay open until you leave the settings. */
    var allowed by mutableStateOf(false)

    fun isLocked(k: String): Boolean { version; return k in sec.locked }
    fun needs(k: String): Boolean { if (sec.pin == null || !(if (k == SELF) Store.on("lockSettings") else k in sec.locked)) return false; val t = open[k] ?: return true; return t <= SystemClock.elapsedRealtime() }
    fun opened(k: String) { open[k] = Long.MAX_VALUE }
    fun left(k: String) {
        if (k == SELF) allowed = false; if (k !in open) return
        when (Store.str("relock")) { "Every time" -> open.remove(k); "When the screen turns off" -> {}; "After 5 minutes" -> open[k] = SystemClock.elapsedRealtime() + 300_000; else -> open[k] = SystemClock.elapsedRealtime() + 60_000 }
    }
    fun screenOff() { open.clear(); allowed = false }
    fun marked(k: String) = Store.on("lockMark") && hasPin && isLocked(k)
    fun quiet(k: String) = Store.on("lockCount") && hasPin && isLocked(k)
    fun toggle(k: String) { if (!sec.locked.remove(k)) sec.locked += k; open.remove(k); bump() }
    fun setLocked(l: Set<String>) { sec.locked.clear(); sec.locked += l; bump() }
    /** Pages that show what is locked or hidden ask first. */
    fun asks(page: String) = hasPin && !allowed && (page in listOf("locks", "lockapps", "decoy", "decoyapps") || page == "privacy" && Store.on("lockHidden") && Store.world.hidden.isNotEmpty())
    val homeLocked get() = guarded && Store.mineGet("homeLock") == true

    // ---------- decoy mode ----------
    private val PLAIN = listOf("phone", "browser", "camera", "music", "clock", "maps", "calculator", "store", "settings")
    val show: Set<String> get() { version; return chosen ?: PLAIN.mapNotNull { Apps.forUse(it)?.key }.toSet() }
    fun setShow(l: Set<String>) { chosen = LinkedHashSet(l); bump() }
    fun sees(k: String) = !decoy || k in show

    fun enter() {
        if (decoy) return; if (mine.other == null) { Launcher.openSettings("decoy"); Launcher.toast(t("Set a decoy PIN first")); return }
        Launcher.closeAll(); val wall = Store.str("decoyWall"); screenOff(); Store.flush()
        Store.swap(true) { now -> // Nothing in here may hint at the other home screen: locks, decoy settings and gestures read as never set up.
            now.filter { (k, v) -> val r = ROWS.getValue(k); r.sec.id !in listOf("locks", "decoy") && !(r.sec.id == "gestures" && (v == "Decoy mode" || v.toString().startsWith("Open "))) && k != "free" }
        }
        decoy = true; save(); if (wall != "Same as now") { for (k in WALL_KEYS) Store.put(k, null); Store.put("wallpaper", wall) }
        val w = Store.decoy; if (w.home.apps().isEmpty()) w.home = Launcher.firstHome(show.mapNotNull { Apps.by[it] }.filter { it.key !in Store.mine.hidden }, true) else tidy(w.home)
        for ((k, v) in Store.mine.custom) if (k in show) w.custom.putIfAbsent(k, v)
        Store.changed(); Launcher.arriveNew(); Badges.sift()
    }
    private fun tidy(h: Home) { h.keep { !it.isApp || it.app in show }; val has = h.apps().map { it.app }.toSet(); for (k in show) if (k !in has && k in Apps.by) h.pages.last { !it.hide }.items += Item.app(k) }

    fun leave() { if (!decoy) return; Launcher.closeAll(); screenOff(); Store.flush(); Store.changed(); Store.flush(); decoy = false; Store.swap(false) { it }; save(); Launcher.arriveNew() }

    // ---------- fingerprint and face ----------
    fun canBio(c: Context): Boolean { val m = c.getSystemService(BiometricManager::class.java) ?: return false; @Suppress("DEPRECATION") return (if (Build.VERSION.SDK_INT >= 30) m.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) else m.canAuthenticate()) == BiometricManager.BIOMETRIC_SUCCESS }
    fun bio(c: Context, title: String, yes: () -> Unit): CancellationSignal? = runCatching {
        val stop = CancellationSignal(); val b = BiometricPrompt.Builder(c).setTitle(title).setNegativeButton(t("Use PIN"), c.mainExecutor) { _, _ -> }; if (Build.VERSION.SDK_INT >= 30) b.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
        b.build().authenticate(stop, c.mainExecutor, object : BiometricPrompt.AuthenticationCallback() { override fun onAuthenticationSucceeded(r: BiometricPrompt.AuthenticationResult) = yes() }); stop
    }.getOrNull()
}
