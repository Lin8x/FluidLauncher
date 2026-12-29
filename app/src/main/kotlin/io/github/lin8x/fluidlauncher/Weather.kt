package io.github.lin8x.fluidlauncher

import android.content.Context
import android.location.Geocoder
import android.location.LocationManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.roundToInt

/** The weather from open-meteo.com, which needs no account. It gets a rough spot (about 10 km) and nothing else. */
object Weather {
    class Hour(val hour: Int, val temp: Double, val icon: String)
    class Day(val date: String, val low: Double, val high: Double, val icon: String)
    class Now(val temp: Double, val code: Int, val icon: String, val low: Double, val high: Double, val hours: List<Hour>, val days: List<Day>, val at: Long)
    class Place(val name: String, val lat: Double, val lon: Double)

    var now by mutableStateOf<Now?>(null); private set
    var failed by mutableStateOf(false); private set
    private val main = Handler(Looper.getMainLooper()); private val work = Executors.newSingleThreadExecutor { Thread(it, "weather") }
    private var busy = false; private var tried = 0L

    val city get() = Store.memo["city"]
    val fahrenheit get() = when (Store.str("weatherUnit")) { "Celsius" -> false; "Fahrenheit" -> true; else -> Locale.getDefault().country in listOf("US", "LR", "KY", "BS", "BZ", "PW", "FM", "MH") }
    fun deg(c: Double) = "${(if (fahrenheit) c * 9 / 5 + 32 else c).roundToInt()}°"

    fun load() { Store.memo["weather"]?.let { runCatching { now = parse(JSONObject(it), Store.memo["weatherAt"]?.toLong() ?: 0) } } }

    /** Called when a weather widget comes on screen. Asks again after 45 minutes, or 5 after a failure. */
    fun wanted(c: Context, force: Boolean = false) {
        val t = System.currentTimeMillis(); if (busy || !force && (t - (now?.at ?: 0) < 45 * 60_000 || t - tried < 5 * 60_000)) return
        val p = place(c) ?: return; busy = true; tried = t
        work.execute {
            val r = runCatching { JSONObject(get("https://api.open-meteo.com/v1/forecast?latitude=${p.lat}&longitude=${p.lon}&current=temperature_2m,weather_code,is_day&hourly=temperature_2m,weather_code,is_day&daily=weather_code,temperature_2m_max,temperature_2m_min&timezone=auto&forecast_days=6")) }
            val n = r.mapCatching { parse(it, t) }.onFailure { Log.w(TAG, "no weather", it) }.getOrNull()
            main.post { busy = false; failed = n == null; if (n != null) { now = n; Store.remember("weather", r.getOrNull().toString()); Store.remember("weatherAt", t.toString()) } }
        }
    }

    private fun r1(x: Double) = (x * 10).roundToInt() / 10.0
    private fun place(c: Context): Place? {
        Store.memo["cityAt"]?.split(',')?.takeIf { it.size == 2 }?.let { return Place(city ?: "", it[0].toDouble(), it[1].toDouble()) }
        if (!Perms.has(c, Perms.LOCATION)) return null
        val lm = c.getSystemService(LocationManager::class.java)
        val l = try { lm.getProviders(true).mapNotNull { @Suppress("MissingPermission") lm.getLastKnownLocation(it) }.maxByOrNull { it.time } } catch (e: SecurityException) { null }
        if (l == null) { ask(c, lm); return null }
        val p = Place("", r1(l.latitude), r1(l.longitude)); if (Store.memo["hereFor"] != "${p.lat},${p.lon}") name(c, p); return p
    }
    @Suppress("MissingPermission") private fun ask(c: Context, lm: LocationManager) { if (android.os.Build.VERSION.SDK_INT >= 30) runCatching { lm.getCurrentLocation(LocationManager.NETWORK_PROVIDER, null, c.mainExecutor) { if (it != null) wanted(c, true) } } }
    private fun name(c: Context, p: Place) = work.execute { @Suppress("DEPRECATION") val n = runCatching { Geocoder(c).getFromLocation(p.lat, p.lon, 1)?.firstOrNull()?.let { it.locality ?: it.subAdminArea ?: it.adminArea } }.getOrNull(); main.post { Store.remember("here", n); Store.remember("hereFor", "${p.lat},${p.lon}") } }
    val shownPlace get() = city ?: Store.memo["here"] ?: t("Weather")

    /** Looks up a typed city. */
    fun find(q: String, then: (List<Place>?) -> Unit) = work.execute {
        val r = runCatching { JSONObject(get("https://geocoding-api.open-meteo.com/v1/search?count=5&format=json&language=${Locale.getDefault().language}&name=" + URLEncoder.encode(q.trim().take(60), "UTF-8"))).optJSONArray("results").let { a -> (0 until (a?.length() ?: 0)).map { a!!.getJSONObject(it) }.map { Place(listOf(it.getString("name"), it.optString("admin1"), it.optString("country_code")).filter { s -> s.isNotEmpty() }.distinct().joinToString(", "), r1(it.getDouble("latitude")), r1(it.getDouble("longitude"))) } } }
        main.post { then(r.getOrNull()) }
    }
    fun use(p: Place?, c: Context) { Store.remember("city", p?.name?.substringBefore(',')); Store.remember("cityAt", p?.let { "${it.lat},${it.lon}" }); now = null; tried = 0; wanted(c, true) }

    private fun get(u: String): String { val c = URL(u).openConnection() as HttpURLConnection; try { c.connectTimeout = 10_000; c.readTimeout = 10_000; c.setRequestProperty("User-Agent", "FluidLauncher"); if (c.responseCode != 200) error("HTTP ${c.responseCode}"); return c.inputStream.bufferedReader().use { it.readText().take(500_000) } } finally { c.disconnect() } }

    private fun JSONArray.nums() = (0 until length()).map { optDouble(it, 0.0) }
    fun parse(o: JSONObject, at: Long): Now {
        val c = o.getJSONObject("current"); val h = o.getJSONObject("hourly"); val d = o.getJSONObject("daily"); val times = h.getJSONArray("time").strings(); val ht = h.getJSONArray("temperature_2m").nums(); val hc = h.getJSONArray("weather_code").nums(); val hd = h.getJSONArray("is_day").nums()
        val start = times.indexOfFirst { it >= c.getString("time").take(13) }.coerceAtLeast(0); val hi = d.getJSONArray("temperature_2m_max").nums(); val lo = d.getJSONArray("temperature_2m_min").nums(); val dc = d.getJSONArray("weather_code").nums(); val dt = d.getJSONArray("time").strings()
        val code = c.getInt("weather_code"); val day = c.optInt("is_day", 1) == 1
        return Now(c.getDouble("temperature_2m"), code, icon(code, day), lo[0], hi[0], (start until minOf(start + 6, times.size)).map { Hour(times[it].substring(11, 13).toInt(), ht[it], icon(hc[it].toInt(), hd[it] > 0)) }, dt.indices.drop(1).map { Day(dt[it], lo[it], hi[it], icon(dc[it].toInt(), true)) }, at)
    }
    private fun icon(code: Int, day: Boolean) = when (code) { 0, 1 -> if (day) "sun" else "moon"; in 95..99 -> "zap"; else -> "cloud" }
    fun words(code: Int) = t(when (code) { 0 -> "Clear"; 1 -> "Mostly clear"; 2 -> "Partly cloudy"; 3 -> "Cloudy"; 45, 48 -> "Fog"; in 51..57 -> "Drizzle"; in 61..67 -> "Rain"; in 71..77 -> "Snow"; in 80..82 -> "Showers"; 85, 86 -> "Snow showers"; in 95..99 -> "Thunderstorm"; else -> "Weather" })
}
