package io.github.lin8x.fluidlauncher.ui

import android.text.format.Formatter
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import io.github.lin8x.fluidlauncher.*
import io.github.lin8x.fluidlauncher.core.Release

private val L = Launcher
@Composable private fun Body(f: @Composable ColumnScope.() -> Unit) = Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp, 4.dp, 20.dp, 22.dp), Arrangement.spacedBy(12.dp), content = f)

/** A new version: what changed, then its download, then Android's own question. */
@Composable fun UpdateSheet() = Body {
    val c = LocalContext.current; val r = UpdateFlow.release ?: return@Body; val p = UpdateFlow.phase; val notes = remember(r) { Release.plain(r.notes) }; val bar = Pal.acc; val bg = Pal.fill
    when (p) {
        is UpdateFlow.Phase.Loading -> { Tx(t("%s of %s", Formatter.formatShortFileSize(c, (r.size * p.part).toLong()), Formatter.formatShortFileSize(c, r.size)), 15f, Modifier.semantics { progressBarRangeInfo = ProgressBarRangeInfo(p.part, 0f..1f) }, c = Pal.t2); Box(Modifier.fillMaxWidth().height(8.dp).drawBehind { val k = CornerRadius(size.height / 2); drawRoundRect(bg, cornerRadius = k); drawRoundRect(bar, size = Size(size.width * p.part, size.height), cornerRadius = k) }) }
        is UpdateFlow.Phase.Failed -> Tx(p.why, 16f, Modifier.semantics { liveRegion = LiveRegionMode.Assertive }, 600, Pal.red)
        UpdateFlow.Phase.Ready -> Tx(t("Downloaded and checked. Android asks you to confirm."), 16f)
        else -> { Tx(notes.ifEmpty { t("Fixes and improvements.") }, 15.5f); Tx(t("%s to download. A copy of your setup is kept first.", Formatter.formatShortFileSize(c, r.size)), 13.5f, c = Pal.t2) }
    }
    if (p !is UpdateFlow.Phase.Loading) { Big(when (p) { is UpdateFlow.Phase.Failed -> t("Try again"); UpdateFlow.Phase.Ready -> t("Install"); else -> t("Update") }) { L.act?.let { UpdateFlow.update(it) } }; Quiet(t("Later"), Modifier.fillMaxWidth()) { L.closeSheet() } }
}

/** What this version brought. It opens by itself once after an update. */
@Composable fun NewsSheet() = Body { Tx(t("Version %s", BuildConfig.VERSION_NAME), 14.5f, c = Pal.t2); Tx(remember { Release.plain(BuildConfig.NEWS) }.ifEmpty { t("Fixes and improvements.") }, 16f); Big(t("Done")) { L.closeSheet() } }

/** A password for a new backup. On by default, and it can be turned off. */
@Composable fun SaveSheet() = Body {
    var on by remember { mutableStateOf(true) }; var a by remember { mutableStateOf("") }; var b by remember { mutableStateOf("") }; val ok = !on || a.length >= 8 && a == b
    Tx(t("Your pages, folders, looks, gestures and pictures in one file. PINs, locks and decoy mode are not in it."), 15f, c = Pal.t2)
    ToggleRow(t("Protect it with a password"), t("The file shows which apps you use. Without the password nobody can read it, and it can't be recovered."), on) { on = it }
    if (on) { Field(a, { a = it }, t("Password, 8 or more characters"), Modifier.fillMaxWidth(), bg = Pal.fill, type = androidx.compose.ui.text.input.KeyboardType.Password, secret = true, clear = false); Field(b, { b = it }, t("Type it again"), Modifier.fillMaxWidth(), bg = Pal.fill, type = androidx.compose.ui.text.input.KeyboardType.Password, secret = true, clear = false)
        if (b.isNotEmpty() && a != b) Tx(t("The two aren't the same yet"), 14f, c = Pal.red) }
    Big(t("Choose where to save it"), on = ok) { val p = if (on) a.toCharArray() else null; L.closeSheet(); L.act?.saveTo(p) }
}
@Composable fun PasswordSheet() = Body {
    val c = LocalContext.current; var a by remember { mutableStateOf("") }; var say by remember { mutableStateOf("") }; var busy by remember { mutableStateOf(false) }
    fun go() { if (a.isEmpty() || busy) return; busy = true; say = t("Checking"); Backup.unlock(c, a.toCharArray()) { busy = false; say = t("That password doesn't fit this backup") } }
    Field(a, { a = it }, t("Password"), Modifier.fillMaxWidth(), bg = Pal.fill, type = androidx.compose.ui.text.input.KeyboardType.Password, secret = true, clear = false) { go() }
    if (say.isNotEmpty()) Tx(say, 15f, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, c = Pal.t2); Big(t("Open the backup"), on = a.isNotEmpty() && !busy) { go() }
}
