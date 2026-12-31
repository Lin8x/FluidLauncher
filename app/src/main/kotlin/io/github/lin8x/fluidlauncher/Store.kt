package io.github.lin8x.fluidlauncher

import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.lin8x.fluidlauncher.core.*
import org.json.JSONArray
import org.json.JSONObject

/** A home screen with everything that belongs to it. There are two: yours, and the one in decoy mode. */
class World(var home: Home = Home()) {
    val hidden = LinkedHashSet<String>()
    /** What was changed about single apps: a name, a picture, icon settings. Keys are settings ids and a few of its own. */
    val custom = HashMap<String, Map<String, Any>>()
    /** The group someone gave an app themselves, or "" for none. */
    val groups = HashMap<String, String>()
    val recent = ArrayList<String>()
    val used = HashMap<String, Int>()

    /** Every app that is named somewhere in here. */
    fun keys(): List<String> = home.apps().map { it.app } + hidden + custom.keys + groups.keys + recent + used.keys
    fun rename(m: Map<String, String>) {
        for (x in home.apps()) m[x.app]?.let { x.app = it }
        for (l in listOf(hidden, recent)) { val now = l.map { m[it] ?: it }.distinct(); l.clear(); l.addAll(now) }
        for ((a, b) in m) { custom.remove(a)?.let { custom.putIfAbsent(b, it) }; groups.remove(a)?.let { groups.putIfAbsent(b, it) }; used.remove(a)?.let { used[b] = (used[b] ?: 0) + it } }
    }

    fun json(): JSONObject = JSONObject().put("home", home.json()).put("hidden", JSONArray(hidden)).put("recent", JSONArray(recent))
        .put("used", JSONObject(used as Map<*, *>)).put("groups", JSONObject(groups as Map<*, *>)).put("custom", JSONObject(custom.filterKeys { !it.startsWith("f:") || home.where(it.drop(2)) != null }.mapValues { JSONObject(it.value) } as Map<*, *>))

    companion object {
        private val OWN_LOOK = listOf("pack", "look", "tintHue", "tintSat", "iconShadow")
        val OWN = listOf("name", "glyph", "photo", "pack", "look", "noLabel", "noBadge", "up", "anim")
        fun of(o: JSONObject) = World(o.optJSONObject("home")?.let { Home.of(it) } ?: Home()).also { w ->
            w.hidden += o.optJSONArray("hidden").strings(); w.recent += o.optJSONArray("recent").strings().take(20)
            o.optJSONObject("used")?.let { u -> u.keys().forEach { k -> w.used[k] = u.optInt(k).coerceAtLeast(0) } }
            o.optJSONObject("groups")?.let { u -> u.keys().forEach { k -> w.groups[k] = u.optString(k).take(24) } }
            o.optJSONObject("custom")?.let { u -> u.keys().forEach { k -> change(u.optJSONObject(k)).takeIf { it.isNotEmpty() }?.let { w.custom[k] = it } } }
        }
        private fun change(o: JSONObject?): Map<String, Any> = o?.keys()?.asSequence()?.mapNotNull { k ->
            val v = o.get(k)
            when {
                k == "size" -> (v as? Number)?.toInt()?.coerceIn(50, 150)?.let { k to it }
                k in ICON_KEYS || k in OWN_LOOK || k in FOLD_KEYS -> clean(k, v)?.let { k to it }
                k == "noLabel" || k == "noBadge" -> (v as? Boolean)?.let { k to it }
                k in OWN -> (v as? String)?.takeIf { it.length <= 300 }?.let { k to it }
                else -> null
            }
        }?.toMap().orEmpty()
    }
}

fun JSONArray?.strings(): List<String> = if (this == null) emptyList() else (0 until length()).mapNotNull { (opt(it) as? String) }

/** Someone's own ready-made style. */
class Saved(val name: String, val set: Map<String, Any>, val anim: Map<String, Anim>)

/** Settings, both home screens, and what the launcher remembers. Only the main thread changes any of it. */
object Store {
    /** Only what differs from the defaults. */
    val set = mutableStateMapOf<String, Any>()
    var anim by mutableStateOf<Map<String, Anim>>(emptyMap())
    var styles by mutableStateOf<List<Saved>>(emptyList())
    var mine = World(); private set
    var decoy = World(); private set
    /** Goes up when something in a [World] changed, so the screen draws it again. */
    var rev by mutableIntStateOf(0)
    /** Small things to remember: setup done, the weather's place, notes. */
    val memo = mutableStateMapOf<String, String>()

    val get: Get = { k -> set[k] ?: DEFAULTS.getValue(k) }
    /** Your real settings while decoy mode has its own in [set]. */
    private var real: JSONObject? = null
    fun mineGet(k: String): Any = real?.optJSONObject("set")?.let { clean(k, it.opt(k)) ?: DEFAULTS.getValue(k) } ?: get(k)
    fun on(k: String) = get(k) as Boolean
    fun int(k: String) = get(k) as Int
    fun str(k: String) = get(k).toString()
    val world get() = if (Locks.decoy) decoy else mine

    fun load() {
        val o = Disk.read("settings"); if (Locks.decoy) { real = o; apply(Disk.read("dsettings")) } else apply(o)
        o.optJSONArray("styles").list().forEach { s -> styles = styles + Saved(s.optString("name").take(40), settings(s.optJSONObject("set")), anims(s.optJSONObject("anim"))) }
        mine = World.of(Disk.read("home")); decoy = World.of(Disk.read("decoy"))
        Disk.read("memo").let { m -> m.keys().forEach { k -> memo[k] = m.optString(k) } }
    }

    /** Trades your settings for the ones of decoy mode, or back. [first] makes them the first time. */
    fun swap(toDecoy: Boolean, first: (Map<String, Any>) -> Map<String, Any>) {
        flush()
        if (toDecoy) { val now = settingsJson(); real = now; val d = Disk.read("dsettings"); if (d.has("set")) apply(d) else { val m = first(set.toMap()); set.clear(); set.putAll(m) } }
        else { apply(real ?: Disk.read("settings")); real = null }
        rev++; touch("settings")
    }

    fun settings(o: JSONObject?): Map<String, Any> {
        val m = o?.keys()?.asSequence()?.mapNotNull { k -> clean(k, o.get(k))?.let { k to it } }?.toMap().orEmpty()
        // Tidying up had one style before, and now several things can be ticked.
        return (TIDY_DO.firstOrNull { it.way == o?.optString("tidyStyle") }?.let { m + (it.id to true) } ?: m) + Backs.moved(o?.optString("wallpaper"))
    }
    fun apply(o: JSONObject) { set.clear(); set.putAll(settings(o.optJSONObject("set")).filter { DEFAULTS[it.key] != it.value }); anim = anims(o.optJSONObject("anim")) }

    fun settingsJson(): JSONObject = JSONObject().put("v", 1).put("set", JSONObject(set.toMap())).put("anim", animJson(anim))
        .put("styles", JSONArray(styles.map { JSONObject().put("name", it.name).put("set", JSONObject(it.set)).put("anim", animJson(it.anim)) }))

    // Writes settle for a moment first, so dragging a slider is one write and not sixty.
    private val main = Handler(Looper.getMainLooper()); private val dirty = HashSet<String>(); private val save = Runnable { flush() }
    private fun touch(what: String) { dirty += if (what == "settings" && Locks.decoy) "dsettings" else what; main.removeCallbacks(save); main.postDelayed(save, 500) }
    fun flush() {
        main.removeCallbacks(save)
        for (d in dirty) Disk.write(d, when (d) { "settings" -> settingsJson(); "dsettings" -> settingsJson(); "home" -> mine.json(); "decoy" -> decoy.json(); else -> JSONObject(memo.toMap()) })
        dirty.clear()
    }

    fun put(k: String, v: Any?) { val c = if (v == null) null else clean(k, v); if (c == null || c == DEFAULTS[k]) set.remove(k) else set[k] = c; touch("settings") }
    fun assign(s: Map<String, Any>, a: Map<String, Anim>) { val m = s.mapNotNull { (k, v) -> clean(k, v)?.let { k to it } }.filter { DEFAULTS[it.first] != it.second }.toMap(); set.clear(); set.putAll(m); anim = a; touch("settings") }
    fun setAnim(cat: String, a: Anim) { anim = if (a == Anim()) anim - cat else anim + (cat to a); touch("settings") }
    fun setAnims(a: Map<String, Anim>) { anim = a; touch("settings") }
    fun saveStyles(l: List<Saved>) { styles = l; touch("settings") }
    fun remember(k: String, v: String?) { if (v == null) memo.remove(k) else memo[k] = v; touch("memo") }
    /** Call after changing anything in [world]. */
    fun changed() { rev++; touch(if (Locks.decoy) "decoy" else "home") }
    /** Counts and recents change a lot and nothing on the home screen depends on them. */
    fun counted() = touch(if (Locks.decoy) "decoy" else "home")
    fun replace(home: World?, dec: World?) { if (home != null) { mine = home; touch("home") }; if (dec != null) { decoy = dec; touch("decoy") }; rev++ }

    fun animJson(m: Map<String, Anim>) = JSONObject().also { o ->
        for ((k, a) in m) o.put(k, JSONObject().apply {
            if (!a.on) put("on", false); a.style?.let { put("style", it) }; if (a.speed != 100) put("speed", a.speed); if (a.bounce != 0) put("bounce", a.bounce); if (a.size != 100) put("size", a.size)
            if (a.delay != 0) put("delay", a.delay); a.stagger?.let { put("stagger", it) }; a.order?.let { put("order", it) }; if (a.exact) put("exact", true); a.ms?.let { put("ms", it) }; a.damp?.let { put("damp", it) }
            a.curve?.let { put("curve", JSONArray(it)) }
        })
    }
    fun anims(o: JSONObject?): Map<String, Anim> = o?.keys()?.asSequence()?.mapNotNull { k ->
        val c = CAT[k] ?: return@mapNotNull null; val a = o.optJSONObject(k) ?: return@mapNotNull null
        fun n(key: String, lo: Int, hi: Int): Int? = if (a.has(key)) a.optInt(key, lo).coerceIn(lo, hi) else null
        k to Anim(a.optBoolean("on", true), a.optString("style").takeIf { it in c.styles }, n("speed", 20, 400) ?: 100, n("bounce", -100, 100) ?: 0, n("size", 0, 250) ?: 100, n("delay", 0, 1000) ?: 0,
            n("stagger", 0, 120), a.optString("order").takeIf { it in ORDERS }, a.optBoolean("exact"), n("ms", 50, 3000), n("damp", 15, 200),
            a.optJSONArray("curve")?.takeIf { it.length() == 4 }?.let { j -> List(4) { i -> j.optDouble(i, .5).coerceIn(if (i % 2 == 0) 0.0 else -1.0, if (i % 2 == 0) 1.0 else 2.0) } })
    }?.toMap().orEmpty()
}
