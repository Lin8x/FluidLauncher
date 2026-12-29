package io.github.lin8x.fluidlauncher.core

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * PINs are kept as PBKDF2-HMAC-SHA256 hashes (310,000 rounds, a random 16-byte salt for each), never as they were typed.
 * PBKDF2 is part of Android, so it adds nothing to the app. Argon2id would need a native library.
 */
object Pins {
    const val ROUNDS = 310_000
    val LENGTH = 4..12
    private const val FREE = 5

    class Hash(val salt: ByteArray, val hash: ByteArray) {
        override fun toString() = hex(salt) + ":" + hex(hash)
        companion object {
            fun of(s: String?): Hash? { val p = s?.split(':') ?: return null; return if (p.size == 2) runCatching { Hash(unhex(p[0]), unhex(p[1])) }.getOrNull()?.takeIf { it.salt.size == 16 && it.hash.size == 32 } else null }
        }
    }

    fun make(pin: String, rounds: Int = ROUNDS): Hash { val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }; return Hash(salt, derive(pin, salt, rounds)) }

    /**
     * Compares a PIN with both saved ones. Always works out two hashes and always in constant time,
     * so the wait never tells whether a second PIN exists. 1 is the first, 2 the second, 0 neither.
     */
    fun match(pin: String, first: Hash?, second: Hash?, rounds: Int = ROUNDS): Int {
        val none = ByteArray(16)
        val a = derive(pin, first?.salt ?: none, rounds); val b = derive(pin, second?.salt ?: none, rounds)
        val x = MessageDigest.isEqual(a, first?.hash ?: ByteArray(32)); val y = MessageDigest.isEqual(b, second?.hash ?: ByteArray(32))
        return if (x && first != null) 1 else if (y && second != null) 2 else 0
    }

    /** How long to wait after this many wrong tries: nothing for the first four, then 30 seconds, doubling up to 15 minutes. */
    fun waitMs(misses: Int): Long = if (misses < FREE) 0 else (30_000L shl (misses - FREE).coerceAtMost(5)).coerceAtMost(15 * 60_000L)

    fun ok(pin: String) = pin.length in LENGTH && pin.all { it in '0'..'9' }
    /** True for 1111, 1234, 4321 and the like. They are allowed, with a warning. */
    fun easy(pin: String) = pin.toSet().size == 1 || pin in "01234567890" || pin in "9876543210"

    private fun derive(pin: String, salt: ByteArray, rounds: Int): ByteArray {
        val c = pin.toCharArray(); val spec = PBEKeySpec(c, salt, rounds, 256)
        try { return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded } finally { spec.clearPassword(); c.fill('\u0000') }
    }
    private fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }
    private fun unhex(s: String) = ByteArray(s.length / 2) { s.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
}
