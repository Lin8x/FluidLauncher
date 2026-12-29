package io.github.lin8x.fluidlauncher.core

import java.io.DataInputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Backups with a password. AES-256-GCM in pieces of 64 KB, so a big backup never has to fit in memory.
 * The key comes from the password with PBKDF2-HMAC-SHA256 and a new random salt for every file, so no key is ever used twice.
 *
 * File: "FLB" 1 | rounds (4 bytes) | salt (16) | nonce start (7) | pieces. Each piece is its text plus a 16-byte tag.
 * The nonce of a piece is nonce start | piece number (4) | 1 for the last piece, else 0. So pieces can't be swapped, dropped or cut off unnoticed.
 * The header is checked together with every piece.
 */
object Vault {
    const val ROUNDS = 600_000
    private const val PIECE = 65_536
    val MAGIC = byteArrayOf('F'.code.toByte(), 'L'.code.toByte(), 'B'.code.toByte(), 1)

    class WrongPassword : IOException()

    private fun key(pass: CharArray, salt: ByteArray, rounds: Int): SecretKey { val s = PBEKeySpec(pass, salt, rounds, 256); return try { SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(s).encoded, "AES") } finally { s.clearPassword() } }
    private fun int(v: Int) = byteArrayOf((v ushr 24).toByte(), (v ushr 16).toByte(), (v ushr 8).toByte(), v.toByte())
    private fun cipher(mode: Int, k: SecretKey, start: ByteArray, n: Int, last: Boolean, head: ByteArray) = Cipher.getInstance("AES/GCM/NoPadding").apply { init(mode, k, GCMParameterSpec(128, start + int(n) + (if (last) 1 else 0).toByte())); updateAAD(head) }

    fun seal(out: OutputStream, pass: CharArray, rounds: Int = ROUNDS): OutputStream {
        val r = SecureRandom(); val salt = ByteArray(16).also { r.nextBytes(it) }; val start = ByteArray(7).also { r.nextBytes(it) }; val head = MAGIC + int(rounds) + salt + start; val k = key(pass, salt, rounds); out.write(head)
        return object : OutputStream() {
            private val b = ByteArray(PIECE); private var at = 0; private var n = 0; private var shut = false
            private fun piece(last: Boolean) { out.write(cipher(Cipher.ENCRYPT_MODE, k, start, n++, last, head).doFinal(b, 0, at)); at = 0 }
            override fun write(x: Int) { if (at == PIECE) piece(false); b[at++] = x.toByte() }
            override fun write(s: ByteArray, off: Int, len: Int) { var o = off; var left = len; while (left > 0) { if (at == PIECE) piece(false); val c = minOf(left, PIECE - at); s.copyInto(b, at, o, o + c); at += c; o += c; left -= c } }
            override fun close() { if (shut) return; shut = true; piece(true); out.close() }
        }
    }

    /** Reads what [seal] wrote. Throws [WrongPassword] when the first piece doesn't open, and IOException when anything later was changed. */
    fun open(source: InputStream, pass: CharArray): InputStream {
        val d = DataInputStream(source); val head = ByteArray(31); try { d.readFully(head) } catch (e: EOFException) { throw IOException("too short") }
        if (!head.copyOf(4).contentEquals(MAGIC)) throw IOException("not a backup with a password")
        val rounds = head.copyOfRange(4, 8).fold(0) { a, x -> a shl 8 or (x.toInt() and 255) }; if (rounds !in 1..5_000_000) throw IOException("bad header")
        val k = key(pass, head.copyOfRange(8, 24), rounds); val start = head.copyOfRange(24, 31)
        return object : InputStream() {
            private var b = ByteArray(0); private var at = 0; private var n = 0; private var done = false; private var next = grab()
            private fun grab(): ByteArray { val x = ByteArray(PIECE + 16); var i = 0; while (i < x.size) { val c = d.read(x, i, x.size - i); if (c < 0) break; i += c }; return x.copyOf(i) }
            private fun more(): Boolean {
                if (done) return false; val now = next; next = if (now.size == PIECE + 16) grab() else ByteArray(0); val last = next.isEmpty()
                b = try { cipher(Cipher.DECRYPT_MODE, k, start, n, last, head).doFinal(now) } catch (e: AEADBadTagException) { if (n == 0) throw WrongPassword() else throw IOException("damaged") }
                n++; at = 0; done = last; return b.isNotEmpty() || more()
            }
            init { more() }
            override fun read(): Int = if (at < b.size || more()) b[at++].toInt() and 255 else -1
            override fun read(o: ByteArray, off: Int, len: Int): Int { if (len == 0) return 0; if (at >= b.size && !more()) return -1; val c = minOf(len, b.size - at); b.copyInto(o, off, at, at + c); at += c; return c }
            override fun close() = source.close()
        }
    }
}
