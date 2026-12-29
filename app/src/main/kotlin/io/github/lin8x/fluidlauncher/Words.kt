package io.github.lin8x.fluidlauncher

import android.content.Context
import org.json.JSONObject
import java.util.Locale

/** Every text on screen goes through [t]. The English text is the key; assets/i18n/<language>.json has the translations. */
object Words {
    private var map: Map<String, String> = emptyMap()

    fun load(c: Context) {
        val lang = Locale.getDefault().language
        map = if (lang == "en") emptyMap() else runCatching {
            val o = JSONObject(c.assets.open("i18n/$lang.json").bufferedReader().use { it.readText() })
            o.keys().asSequence().associateWith { o.getString(it) }
        }.getOrDefault(emptyMap())
    }

    operator fun get(s: String) = map[s] ?: s
}

fun t(s: String) = Words[s]
fun t(s: String, vararg a: Any): String = String.format(Locale.getDefault(), Words[s], *a)
