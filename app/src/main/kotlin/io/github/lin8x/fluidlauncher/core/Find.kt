package io.github.lin8x.fluidlauncher.core

import java.text.Normalizer

private val MARKS = Regex("\\p{Mn}+")
/** Lower case without accents, so "cafe" finds "Café". */
fun plain(s: String): String = Normalizer.normalize(s.trim().lowercase(), Normalizer.Form.NFD).replace(MARKS, "")

/** How well a name matches what was typed: 5 starts with it, 4 a word starts with it, 3 has it somewhere, 1 is a typo away, 0 no match. */
fun score(query: String, name: String, fuzzy: Boolean): Int {
    val q = plain(query); val s = plain(name)
    if (q.isEmpty()) return 0
    if (s.startsWith(q)) return 5
    if (s.split(' ', '-', '.', '_').any { it.startsWith(q) }) return 4
    if (q in s) return 3
    if (fuzzy && q.length > 2) {
        val w = s.take(q.length + 1); var d = IntArray(q.length + 1) { it }
        for (i in 1..w.length) { val p = d.copyOf(); d[0] = i; for (j in 1..q.length) d[j] = minOf(p[j] + 1, d[j - 1] + 1, p[j - 1] + if (w[i - 1] == q[j - 1]) 0 else 1) }
        if (d[q.length] <= if (q.length > 5) 2 else 1) return 1
    }
    return 0
}

private val SUM = Regex("^[\\d\\s+\\-*/().,%x×÷]+$")
private val HAS = Regex("\\d%?\\)?\\s*[+\\-*/x×÷]\\s*\\(?-?\\d")

/** Works out "12*4" and the like: numbers and + - * / ( ) % only. Null when it isn't a sum. */
fun calc(text: String): Double? {
    if (text.length > 200 || !SUM.matches(text) || !HAS.containsMatchIn(text)) return null
    val s = text.replace('x', '*').replace('×', '*').replace('÷', '/').replace(',', '.').filter { !it.isWhitespace() }
    var i = 0
    fun more(vararg c: Char) = i < s.length && s[i] in c
    fun sum(): Double {
        fun num(): Double {
            if (more('(')) { i++; val v = sum(); if (!more(')')) error("open"); i++; return v }
            if (more('-')) { i++; return -num() }
            val a = i; while (i < s.length && (s[i].isDigit() || s[i] == '.')) i++
            var v = s.substring(a, i).toDouble()
            if (more('%')) { i++; v /= 100 }
            return v
        }
        fun mul(): Double { var v = num(); while (more('*', '/')) v = if (s[i++] == '*') v * num() else v / num(); return v }
        var v = mul(); while (more('+', '-')) v = if (s[i++] == '+') v + mul() else v - mul(); return v
    }
    return try { sum().takeIf { i >= s.length && it.isFinite() } } catch (_: RuntimeException) { null }
}

/** 48 instead of 48.0, and at most six decimals. */
fun number(v: Double): String = java.math.BigDecimal(v).setScale(6, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
