package io.github.lin8x.fluidlauncher.core

/** What an app can do, as far as the phone knows. [Kinds.of] turns it into a group. */
enum class Can { VPN, CALLS, TEXTS, CHATS, BROWSES, BOOKS, CAMERA, PICTURES, PLAYS, CALENDAR, MAIL, MAPS, SUMS, ALARMS, FILES, PAYS, HEALTH, INSTALLS, TYPES, HOME }

/**
 * Works out what an app is for. What it says about itself and what it can do count first, then the words in its name. An app that gives
 * no real hint belongs to no group (""), so it is never put somewhere wrong.
 */
object Kinds {
    /** The group of an app nothing is known about, as it is shown. */
    const val OTHER = "Other"

    private fun words(vararg l: Pair<String, String>) = l.map { (k, v) -> k to Regex("(^|[^a-z])($v)") }
    private val WORDS = words(
        "IT tools" to "vpn|ssh|sftp|ftp|terminal|termu|shell|remote desktop|remote control|rdp|vnc|ping\\b|network|net ?test|wi-?fi|dns|firewall|proxy|server|router|admin|adb\\b|root\\b|packet|port scan|tunnel|console|sysadmin|devops|git\\b",
        "Utilities" to "calculator|clock|alarm|timer|stopwatch|flashlight|torch|scanner|qr\\b|authenticator|password|keyboard|launcher|settings|cleaner|backup|battery|converter|ruler|app store|file manager|browser",
        "Travel" to "booking|maps?\\b|travel|transit|flight|hotel|taxi|metro|navig|bike|rides?\\b|train(s|line)?\\b|compass|airline|parking|bus\\b|translat",
        "Books and news" to "books?\\b|e-?book|audiobook|e-?reader|book ?reader|reader\\b|reading|novel|manga|comic|epub|library|news|magazine|rss\\b|feeds?\\b",
        "Finance" to "bank|wallet|budget|money|finance|crypto|invest|stocks?\\b|pay(ment|ments)?\\b|tax(es)?\\b|expense",
        "Shopping" to "shop|store\\b|market|deliver|mall\\b|sale\\b|coupon", "Health and fitness" to "health|fitness|workout|yoga|medic|sleep|steps?\\b|running|pharmac",
        "Photos and video" to "camera|photo|gallery|video|image|picture", "Entertainment" to "music|podcast|radio|movie|audio|player|stream|tv\\b",
        "Social" to "messag|messeng|chat|social|contacts?\\b|dialer|phone\\b|mms\\b|sms\\b|calls?\\b|meet\\b", "Productivity" to "e?-?mail|calendar|notes?\\b|office|docs\\b|sheets?\\b|tasks?\\b|to-?do|files?\\b|document|drive\\b|remind",
        "Information" to "weather|dictionary|wiki|learn|recipe|encyclop", "Games" to "game|puzzle|chess|arcade|solitaire|sudoku",
    )
    /** What a name says. "FluidNettest" is read as two words. */
    internal fun named(s: String): String { val l = s.replace(Regex("(?<=[a-z])(?=[A-Z])"), " ").lowercase(); return WORDS.firstOrNull { it.second.containsMatchIn(l) }?.first.orEmpty() }

    /** [says] is the group the app gives itself, or "". */
    fun of(says: String, can: Set<Can>, label: String, pkg: String): String {
        fun has(vararg c: Can) = c.any { it in can }
        // "Productivity" is what many apps say when nothing else fits, so it only counts when there is no better hint.
        if (says.isNotEmpty() && says != "Productivity") return says
        when {
            has(Can.TEXTS) -> return "Social"
            has(Can.BROWSES, Can.SUMS, Can.ALARMS) -> return "Utilities"
            has(Can.VPN) -> return "IT tools"
            has(Can.FILES, Can.CALENDAR) -> return "Productivity"
            has(Can.BOOKS) -> return "Books and news"
            has(Can.CAMERA, Can.PICTURES) -> return "Photos and video"
        }
        // A store that installs apps is a tool, not a shop.
        named(label).let { if (it.isNotEmpty()) return if (it == "Shopping" && has(Can.INSTALLS)) "Utilities" else it }
        if (has(Can.CALLS, Can.CHATS)) return "Social"
        named(pkg.replace('_', '.')).let { if (it.isNotEmpty()) return it }
        return when {
            has(Can.HEALTH) -> "Health and fitness"; has(Can.MAPS) -> "Travel"; has(Can.PLAYS) -> "Entertainment"; has(Can.MAIL) -> "Productivity"; has(Can.PAYS) -> "Finance"; has(Can.TYPES, Can.HOME) -> "Utilities"
            else -> says
        }
    }

    /** The first word or words of a group, short enough for a folder: "Photos" and "IT tools". */
    fun short(group: String) = group.substringBefore(" and ")
}
