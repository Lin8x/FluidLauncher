package io.github.lin8x.fluidlauncher

import io.github.lin8x.fluidlauncher.core.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlin.random.Random

class VaultTest {
    private val pass get() = "correct horse".toCharArray()
    private fun seal(b: ByteArray) = ByteArrayOutputStream().also { o -> Vault.seal(o, pass, 1000).use { it.write(b) } }.toByteArray()
    private fun open(b: ByteArray, p: CharArray = pass) = Vault.open(b.inputStream(), p).use { it.readBytes() }

    @Test fun `what goes in comes out, at every awkward size`() { for (n in listOf(0, 1, 65_535, 65_536, 65_537, 131_072, 200_000)) { val b = Random(n).nextBytes(n); assertArrayEquals("$n", b, open(seal(b))) } }
    @Test fun `the same backup never looks the same twice`() { val b = ByteArray(100); assertFalse(seal(b).contentEquals(seal(b))) }
    @Test fun `a wrong password says so`() { assertThrows(Vault.WrongPassword::class.java) { open(seal(ByteArray(10)), "wrong".toCharArray()) } }
    @Test fun `a changed, cut, swapped or longer file is refused`() {
        val b = Random(1).nextBytes(200_000); val s = seal(b); val piece = 65_536 + 16; val head = 31
        for (at in listOf(5, 10, 26, head, head + piece + 9, s.size - 1)) assertThrows("$at", IOException::class.java) { open(s.copyOf().also { it[at] = (it[at].toInt() xor 1).toByte() }) }
        assertThrows(IOException::class.java) { open(s.copyOf(head + piece * 2)) }; assertThrows(IOException::class.java) { open(s.copyOf(s.size - 20)) }; assertThrows(IOException::class.java) { open(s + ByteArray(40)) }
        val w = s.copyOf(); s.copyInto(w, head + piece, head, head + piece); s.copyInto(w, head, head + piece, head + 2 * piece); assertThrows(IOException::class.java) { open(w) }
        assertThrows(IOException::class.java) { open(ByteArray(3)) }; assertThrows(IOException::class.java) { open(ByteArray(80)) }
    }
}

class ReleaseTest {
    private val repo = "Lin8x/FluidLauncher"
    private fun asset(n: String, size: Long = 5_000_000, url: String = "https://github.com/$repo/releases/download/v1.2.0/$n") = JSONObject().put("name", n).put("size", size).put("browser_download_url", url).put("digest", "sha256:" + "ab".repeat(32))
    private fun rel(vararg a: JSONObject) = JSONObject().put("tag_name", "v1.2.0").put("body", "notes").put("assets", JSONArray(a.toList()))

    @Test fun `newer versions`() {
        for ((a, b) in listOf("1.2.10" to "1.2.9", "2.0.0" to "1.9.9", "1.3.0" to "1.3.0-beta.2", "1.3.0-beta.10" to "1.3.0-beta.9", "v0.1.1" to "0.1.0")) { assertTrue(a, Release.newer(a, b)); assertFalse(b, Release.newer(b, a)) }
        assertFalse(Release.newer("1.0.0", "1.0.0")); assertFalse(Release.newer("junk", "0.0.0"))
    }
    @Test fun `only takes files from the project's own release`() {
        val sums = asset("SHA256SUMS", 100); val r = Release.of(rel(asset(Release.APK), sums), repo)!!; assertEquals("1.2.0", r.version); assertEquals("ab".repeat(32), r.digest)
        assertNull("no checksums", Release.of(rel(asset(Release.APK)), repo)); assertNull("draft", Release.of(rel(asset(Release.APK), sums).put("draft", true), repo)); assertNull("too big", Release.of(rel(asset(Release.APK, Release.MAX + 1), sums), repo))
        for (u in listOf("http://github.com/$repo/releases/download/v1.2.0/${Release.APK}", "https://example.com/$repo/releases/download/v1.2.0/${Release.APK}", "https://github.com/other/repo/releases/download/v1.2.0/${Release.APK}", "https://github.com/$repo/releases/download/v1.1.0/${Release.APK}")) assertNull(u, Release.of(rel(asset(Release.APK, url = u), sums), repo))
    }
    @Test fun `checksum lists`() { val h = "0f".repeat(32); assertEquals(h, Release.sum("${"11".repeat(32)}  other.apk\n$h *${Release.APK}\n", Release.APK)); assertNull(Release.sum("$h  x${Release.APK}", Release.APK)); assertNull(Release.sum("short  ${Release.APK}", Release.APK)) }
    @Test fun `notes read as plain text`() { assertEquals("Added\n• A new page\n• See docs", Release.plain("<!-- x -->\n### Added\n\n- A **new** page (abcdef1)\n* See [docs](https://a.b)")) }
}
