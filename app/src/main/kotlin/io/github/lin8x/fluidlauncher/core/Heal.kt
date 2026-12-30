package io.github.lin8x.fluidlauncher.core

/**
 * Finds an app again whose entry has a new name. An app is known by "package/activity", and an update can change the second part.
 * Without this its icon would stay behind and say the app isn't there.
 */
object Heal {
    private fun whose(k: String) = k.substringBefore('/') + "@" + k.substringAfterLast('@', "")
    private fun part(k: String) = k.substringAfter('/').substringBeforeLast('@')

    /** The entry of the same app, in the same profile, that is most like [k]. Null when the app really isn't there. */
    fun to(k: String, have: Collection<String>): String? {
        if (k in have) return k; if (k.startsWith("s:") || '/' !in k) return null; val w = whose(k); val p = part(k); val end = p.substringAfterLast('.')
        return have.filter { !it.startsWith("s:") && whose(it) == w }.maxWithOrNull(compareBy({ part(it).substringAfterLast('.') == end }, { part(it).commonPrefixWith(p).length }))
    }
    /** What to change, for every key in [used] that isn't there any more. */
    fun moves(used: Collection<String>, have: Set<String>): Map<String, String> = used.toSet().filter { it !in have }.mapNotNull { k -> to(k, have)?.let { k to it } }.toMap()
}
