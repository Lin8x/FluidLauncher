package io.github.lin8x.fluidlauncher.core

import org.json.JSONObject
import java.net.URL
import java.util.Locale

/** A version on the releases page. [digest] is the SHA-256 the page itself lists for the APK, or empty. */
class Release(val version: String, val notes: String, val test: Boolean, val apk: String, val sums: String, val size: Long, val digest: String) {
    companion object {
        const val APK = "FluidLauncher.apk"
        const val MAX = 100L * 1024 * 1024

        /** 1.2.10 is newer than 1.2.9, and 1.3.0 is newer than 1.3.0-beta.2. */
        fun newer(a: String, b: String): Boolean {
            fun parts(v: String) = v.removePrefix("v").substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }.let { l -> List(3) { l.getOrElse(it) { 0 } } }
            val x = parts(a); val y = parts(b); for (i in 0..2) if (x[i] != y[i]) return x[i] > y[i]
            val s = a.substringAfter('-', ""); val t = b.substringAfter('-', ""); if (s.isEmpty() || t.isEmpty()) return s.isEmpty() && t.isNotEmpty()
            val p = s.split('.'); val q = t.split('.')
            for (i in 0 until maxOf(p.size, q.size)) { val m = p.getOrNull(i) ?: return false; val n = q.getOrNull(i) ?: return true; if (m == n) continue; val mi = m.toIntOrNull(); val ni = n.toIntOrNull(); return if (mi != null && ni != null) mi > ni else m > n }
            return false
        }

        /** Only takes files from [repo]'s own release page, over HTTPS, at a sensible size, and never without checksums. */
        fun of(o: JSONObject, repo: String): Release? {
            if (o.optBoolean("draft")) return null; val tag = o.optString("tag_name").ifEmpty { return null }; val l = o.optJSONArray("assets") ?: return null
            val by = (0 until l.length()).mapNotNull { l.optJSONObject(it) }.associateBy { it.optString("name") }
            fun url(n: String) = by[n]?.optString("browser_download_url")?.takeIf { runCatching { URL(it) }.getOrNull()?.let { u -> u.protocol == "https" && u.host == "github.com" && u.query == null && u.path.equals("/$repo/releases/download/$tag/$n", true) } == true }
            val apk = url(APK) ?: return null; val sums = url("SHA256SUMS") ?: return null; val size = by.getValue(APK).optLong("size", -1); if (size !in 1..MAX) return null
            val d = by.getValue(APK).optString("digest").removePrefix("sha256:").lowercase(Locale.ROOT).takeIf { it.matches(Regex("[0-9a-f]{64}")) }.orEmpty()
            return Release(tag.removePrefix("v"), o.optString("body"), o.optBoolean("prerelease"), apk, sums, size, d)
        }

        /** The hash of a file in a list as sha256sum writes it. */
        fun sum(list: String, name: String): String? = list.lineSequence().map { it.trim().split(Regex("\\s+\\*?"), 2) }.firstOrNull { it.size == 2 && it[1] == name }?.get(0)?.lowercase(Locale.ROOT)?.takeIf { it.matches(Regex("[0-9a-f]{64}")) }

        /** Release notes as plain text: no links, no signatures, no headings of the kind only the web page needs. */
        fun plain(notes: String) = notes.lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("<!--") && !it.startsWith("```") && !it.startsWith("**Verify") && !it.startsWith("gpg ") && !it.startsWith("sha256sum ") }
            .joinToString("\n") { it.replace(Regex("^#+\\s*"), "").replace(Regex("^[-*] "), "• ").replace(Regex("\\[([^]]+)]\\([^)]*\\)"), "$1").replace(Regex("\\s*\\([0-9a-f]{7,40}\\)$"), "").replace("**", "").replace("`", "") }.take(6000)
    }
}
