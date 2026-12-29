package io.github.lin8x.fluidlauncher

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.Contacts
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.concurrent.Executors

/** Names from the phone's contacts, for search. They are only kept in memory. */
object People {
    class Person(val id: Long, val key: String, val name: String, val phone: Boolean)
    var all by mutableStateOf<List<Person>>(emptyList()); private set
    private val work = Executors.newSingleThreadExecutor { Thread(it, "people") }; private var at = 0L

    /** Reads them when search opens, at most once a minute. */
    fun load() {
        val c = Launcher.act ?: return; val now = System.currentTimeMillis()
        if (Locks.decoy || !Store.on("sPeople") || !Perms.has(c, Perms.CONTACTS)) { all = emptyList(); at = 0; return }
        if (now - at < 60_000) return; at = now
        work.execute { val l = read(c.applicationContext); Launcher.main.post { if (!Locks.decoy) all = l } }
    }
    private fun read(c: Context): List<Person> = try {
        c.contentResolver.query(Contacts.CONTENT_URI, arrayOf(Contacts._ID, Contacts.LOOKUP_KEY, Contacts.DISPLAY_NAME_PRIMARY, Contacts.HAS_PHONE_NUMBER), null, null, Contacts.TIMES_CONTACTED + " DESC")?.use { q ->
            val out = ArrayList<Person>(); while (q.moveToNext() && out.size < 20_000) { val n = q.getString(2); if (!n.isNullOrBlank()) out += Person(q.getLong(0), q.getString(1).orEmpty(), n, q.getInt(3) > 0) }; out
        }.orEmpty()
    } catch (e: Exception) { Log.w(TAG, "contacts can't be read", e); emptyList() }

    fun open(p: Person) = go(Intent(Intent.ACTION_VIEW, Contacts.getLookupUri(p.id, p.key)))
    /** Puts the number in the phone app. You still press call yourself. */
    fun call(p: Person) { val c = Launcher.act ?: return; work.execute {
        val n = runCatching { c.contentResolver.query(Phone.CONTENT_URI, arrayOf(Phone.NUMBER), Phone.CONTACT_ID + "=?", arrayOf(p.id.toString()), Phone.IS_SUPER_PRIMARY + " DESC, " + Phone.IS_PRIMARY + " DESC")?.use { if (it.moveToFirst()) it.getString(0) else null } }.getOrNull()
        Launcher.main.post { if (n == null) open(p) else go(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", n, null))) }
    } }
    private fun go(i: Intent) { runCatching { Launcher.act?.startActivity(i) }.onFailure { Launcher.toast(t("No app for this on your phone")) } }
}
