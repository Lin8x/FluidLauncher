package io.github.lin8x.fluidlauncher

import android.content.Context
import android.util.AtomicFile
import android.util.Log
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

const val TAG = "FluidLauncher"

/** Small JSON files in the app's private folder. A file is either the old one or the new one, never half of each. */
object Disk {
    lateinit var dir: File
    private val io: ExecutorService = Executors.newSingleThreadExecutor { r -> Thread(r, "disk").apply { priority = Thread.MIN_PRIORITY } }

    fun open(c: Context) { dir = c.filesDir }

    fun read(name: String): JSONObject {
        val f = File(dir, "$name.json"); if (!f.exists() && !File(dir, "$name.json.bak").exists()) return JSONObject()
        return try { JSONObject(String(AtomicFile(f).readFully())) } catch (e: Exception) {
            // Never start over silently on top of a damaged file: keep it for a look.
            Log.w(TAG, "$name.json could not be read", e); f.renameTo(File(dir, "$name.damaged.json")); JSONObject()
        }
    }

    fun write(name: String, o: JSONObject) { val s = o.toString(); io.execute { put(File(dir, "$name.json"), s.toByteArray()) } }

    fun put(f: File, b: ByteArray): Boolean {
        val a = AtomicFile(f); val out = try { a.startWrite() } catch (e: Exception) { Log.w(TAG, "can't write ${f.name}", e); return false }
        return try { out.write(b); a.finishWrite(out); true } catch (e: Exception) { a.failWrite(out); Log.w(TAG, "can't write ${f.name}", e); false }
    }

    /** Waits for what is still being written. */
    fun flush() { runCatching { io.submit {}.get(3, TimeUnit.SECONDS) } }
}
