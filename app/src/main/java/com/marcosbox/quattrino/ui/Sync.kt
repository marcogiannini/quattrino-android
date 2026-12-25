package com.marcosbox.quattrino.ui

import androidx.compose.foundation.clickable
import androidx.compose.material3.Text
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.sp
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.marcosbox.quattrino.data.*
import com.marcosbox.quattrino.sync.GoogleDrive
import com.marcosbox.quattrino.sync.LoginResult
import com.marcosbox.quattrino.sync.SyncError
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private fun time(app: AppState, at: Long) = if (at == 0L) "" else Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HH:mm", app.locale))

private const val GUIDE_URL = "https://github.com/marcogiannini/quattrino/blob/main/docs/INSTALLAZIONE"
private fun guideUrl(lang: String) = GUIDE_URL + (if (lang == "it") "" else ".$lang") + ".md"

/** La riga in cima a ogni schermata. */
fun syncLabel(app: AppState): String = when (app.sync.status) {
    "syncing" -> app.t("app.sync.syncing")
    "offline" -> app.t("app.sync.offline")
    "idle" -> app.t(if (app.sync.direct) "app.sync.saved" else "app.sync.idle") + time(app, app.sync.lastAt).let { if (it.isEmpty()) "" else " · $it" }
    "passphrase", "wrong", "auth" -> app.t("app.sync.stopped")
    else -> app.t("app.sync.check")
}

@Composable
fun SyncPanel(app: AppState) {
    val sync = app.sync
    Card {
        H2(app.t("sy.title"))
        // Sessione del sito scaduta: si rientra senza perdere lo stato della sincronizzazione.
        if (sync.provider == "off" || (sync.direct && sync.status == "auth")) Connect(app) else Connected(app)
    }
}

@Composable
private fun Connect(app: AppState) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var kind by remember { mutableStateOf("server") }
    var url by remember { mutableStateOf(app.sync.url) }
    // null = non ancora controllato; true = sito con email e password; false = chiave di accesso.
    var login by remember { mutableStateOf<Boolean?>(if (app.sync.direct) true else null) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var needCode by remember { mutableStateOf(false) }
    var key by remember { mutableStateOf("") }
    var phrase by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    fun explain(e: Throwable) = if (e is SyncError && e.kind == "offline") app.t("sy.offline") else e.message ?: app.t("common.unexpected")
    fun attempt(block: suspend () -> Unit) {
        busy = true
        error = ""
        scope.launch {
            try {
                block()
            } catch (e: Exception) {
                error = explain(e)
            }
            busy = false
        }
    }
    fun outcome(r: LoginResult) = when (r) {
        LoginResult.DONE -> Unit
        LoginResult.CODE -> needCode = true
        LoginResult.WRONG -> error = app.tr(if (needCode) "Codice non corretto." else "Email o password non corrette.", if (needCode) "Wrong code." else "Wrong email or password.")
        LoginResult.BLOCKED -> error = app.tr("Troppi tentativi: riprova tra qualche minuto.", "Too many attempts: try again in a few minutes.")
        LoginResult.ERROR -> error = app.t("common.unexpected")
    }

    var account by rememberSaveable { mutableStateOf("") }
    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        if (GoogleDrive.tokenFromConsent(context, result.data) != null) app.sync.connectDrive(phrase, account)
        else error = app.tr("Accesso a Google non concesso.", "Google access not granted.")
    }
    val chooser = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        account = GoogleDrive.chosenAccount(result.data)
        if (account.isNotEmpty()) attempt {
            val access = withContext(Dispatchers.IO) { GoogleDrive.authorize(context, account) }
            val window = access.consent
            if (window != null) consent.launch(IntentSenderRequest.Builder(window.intentSender).build())
            else app.sync.connectDrive(phrase, account)
        }
    }

    if (app.sync.provider == "off") Muted(app.tr("Facoltativa. Senza, i dati restano solo su questo telefono.", "Optional. Without it, the data stays only on this phone."))
    else {
        H3(app.tr("L’accesso al sito è scaduto: accedi di nuovo.", "Your site sign-in expired: sign in again."))
        Btn(app.t("sy.disconnect"), small = true) { app.sync.disconnect() }
    }
    if (app.sync.provider == "off") Segmented(listOf("server" to app.t("sy.p.server"), "drive" to app.t("sy.p.google")), kind) { kind = it; error = "" }
    if (kind == "server") {
        Muted(app.tr("L’indirizzo dove hai installato la tua web app di Quattrino.", "The address where you installed your own Quattrino web app."))
        if (app.sync.provider == "off") {
            val links = LocalUriHandler.current
            Text(
                app.tr("Non hai un server? Scopri come installare la web app", "No server yet? See how to install the web app"),
                color = C.accentInk, fontSize = 14.sp, fontWeight = FontWeight.Bold, textDecoration = TextDecoration.Underline,
                modifier = Modifier.clickable { runCatching { links.openUri(guideUrl(app.lang)) } }.padding(vertical = 8.dp),
            )
            Muted(app.tr("Per utenti un po’ esperti. Se preferisci una strada più semplice, usa Google Drive.", "For fairly experienced users. For something simpler, use Google Drive."))
        }
        Field(app.tr("Indirizzo del tuo server", "Your server address"), url, { url = it; login = null; needCode = false }, placeholder = "https://…")
        when (login) {
            null -> Btn(app.tr("Continua", "Continue"), primary = true, enabled = !busy && url.isNotBlank()) { attempt { login = app.sync.hasLogin(url) } }
            true -> if (needCode) {
                Muted(app.tr("Telefono nuovo: scrivi il codice arrivato via email.", "New phone: enter the code sent by email."))
                Field(app.tr("Codice", "Code"), code, { code = it }, number = true, max = 8)
                Btn("OK", primary = true, enabled = !busy) { attempt { outcome(app.sync.confirmCode(code)) } }
            } else {
                Field("Email", email, { email = it })
                Field("Password", password, { password = it }, password = true)
                Btn(app.tr("Accedi", "Sign in"), primary = true, enabled = !busy && email.isNotBlank() && password.isNotEmpty()) { attempt { outcome(app.sync.login(url, email, password)) } }
                Muted(app.tr(
                    "La password non viene salvata. I dati sul server non sono cifrati con una passphrase: li protegge l’accesso al sito.",
                    "The password is not saved. Data on the server isn’t encrypted with a passphrase: the site sign-in protects it.",
                ))
            }
            false -> {
                Field(app.t("sy.accessKey"), key, { key = it }, password = true)
                Field(app.t("sy.passphrase"), phrase, { phrase = it }, password = true)
                Btn(app.t("sy.connectServer"), primary = true) {
                    if (key.trim().length < 32) error = app.t("sy.needKey")
                    else if (phrase.length < 8) error = app.t("sy.passShort")
                    else app.sync.connectKey(url, key, phrase)
                }
            }
        }
    } else {
        Muted(app.tr(
            "I dati vengono cifrati con la tua passphrase e salvati nella cartella nascosta dell’app sul tuo Google Drive. Se perdi la passphrase non si recuperano.",
            "Data is encrypted with your passphrase and stored in the app’s hidden folder on your Google Drive. If you lose the passphrase it can’t be recovered.",
        ))
        Field(app.t("sy.passphrase"), phrase, { phrase = it }, password = true)
        Btn(app.tr("Scegli l’account Google", "Choose Google account"), primary = true, enabled = !busy) {
            if (phrase.length < 8) error = app.t("sy.passShort")
            else chooser.launch(GoogleDrive.chooseAccount())
        }
    }
    ErrorText(error)
}

@Composable
private fun Connected(app: AppState) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sync = app.sync
    var phrase by remember { mutableStateOf("") }
    var next by remember { mutableStateOf("") }
    var next2 by remember { mutableStateOf("") }
    var changing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf<String?>(null) }
    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        if (GoogleDrive.tokenFromConsent(context, result.data) != null) sync.schedule(0)
    }

    Small(if (sync.provider == "drive") app.t("sy.p.google") + " · " + sync.account else sync.url)
    val state = when (sync.status) {
        "idle" -> app.t("sy.synced")
        "syncing" -> app.t("sy.running")
        "offline" -> app.t("sy.offline")
        "passphrase" -> app.t("sy.resume")
        "wrong" -> app.t("sy.wrongPass")
        "auth" -> app.tr("L’accesso è scaduto: disconnetti e ricollega.", "Your sign-in expired: disconnect and reconnect.")
        else -> if (sync.message.startsWith("sy.")) app.t(sync.message) else sync.message
    }
    H3(state)
    if (sync.lastAt != 0L) Muted(app.t("sy.lastUpdate", "time" to time(app, sync.lastAt)))
    if (sync.dirty && sync.status != "syncing") Muted(app.t("sy.pending"))

    if (sync.status == "passphrase" || sync.status == "wrong") {
        Field(app.t("sy.passphrase"), phrase, { phrase = it }, password = true)
        Btn("OK", primary = true, enabled = phrase.length >= 8) {
            sync.setPassphrase(phrase)
            sync.schedule(0)
        }
        if (sync.status == "wrong") {
            Muted(app.t("sy.resetHelp"))
            Btn(app.t("sy.reset"), danger = true, enabled = phrase.length >= 8) { confirm = "reset" }
        }
    }
    if (sync.status == "auth" && sync.provider == "drive") Btn(app.t("sy.connect"), primary = true) {
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { GoogleDrive.authorize(context, sync.account) } }.onSuccess { access ->
                val window = access.consent
                if (window != null) consent.launch(IntentSenderRequest.Builder(window.intentSender).build()) else sync.schedule(0)
            }.onFailure { error = it.message ?: "" }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Btn(app.t("sy.now"), primary = true, enabled = sync.status != "syncing") { sync.schedule(0) }
        Btn(app.t("sy.disconnect")) { sync.disconnect() }
    }
    if (!sync.direct) {
        Btn(app.t("sy.change"), small = true) { changing = !changing }
        if (changing) {
            Muted(app.t("sy.changeHelp"))
            Field(app.t("sy.newPass"), next, { next = it }, password = true)
            Field(app.t("sec.pass2"), next2, { next2 = it }, password = true)
            Btn(app.t("sy.change"), primary = true) {
                if (next.length < 8) error = app.t("sy.passShort")
                else if (next != next2) error = app.t("sec.mismatch")
                else confirm = "change"
            }
        }
    }
    ErrorText(error)

    if (sync.conflicts.isNotEmpty()) {
        H3(app.t("sy.conflicts"))
        Muted(app.t("sy.conflictsHelp"))
        for (c in sync.conflicts.take(10)) {
            Small(app.t("sy.t.${c.table}") + " · " + app.t(if (c.remoteWon) "sy.won.remote" else "sy.won.local"))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Btn(app.t("sy.restoreOther"), small = true) {
                    app.edit { it.restoreRecord(c.table, c.loser) }
                    sync.dismiss(c)
                }
                Btn(app.t("sy.ignore"), small = true) { sync.dismiss(c) }
            }
        }
    }

    confirm?.let { what ->
        Confirm(app, app.t(if (what == "reset") "sy.resetConfirm" else "sy.changeConfirm"), { confirm = null }) {
            confirm = null
            scope.launch {
                if (sync.reset(if (what == "reset") phrase else next, collectFirst = what == "change")) {
                    changing = false
                    next = ""
                    next2 = ""
                }
            }
        }
    }
}

/** Copie giornaliere del server personale, con ripristino annullabile. */
@Composable
fun HistoryPanel(app: AppState) {
    if (app.sync.provider != "server") return
    val scope = rememberCoroutineScope()
    var copies by remember { mutableStateOf<List<Pair<String, String>>?>(null) }
    var message by remember { mutableStateOf("") }
    var before by remember { mutableStateOf<String?>(null) }
    var ask by remember { mutableStateOf<Pair<String, String>?>(null) }
    var ready by remember { mutableStateOf<String?>(null) }
    var readyInfo by remember { mutableStateOf("" to 0) }

    fun label(day: String) = app.dateLabel(LocalDate.parse(day))
    fun attempt(block: suspend () -> Unit) {
        message = ""
        scope.launch {
            try {
                block()
            } catch (e: Exception) {
                message = e.message ?: app.t("common.unexpected")
            }
        }
    }
    fun replace(text: String) {
        app.edit { it.replaceAll(text) }
    }

    Card {
        H2(app.t("hi.title"))
        Muted(app.t("hi.help"))
        Btn(app.t("hi.show")) { attempt { copies = app.sync.copies() } }
        if (copies?.isEmpty() == true) Muted(app.t("hi.empty"))
        for ((day, name) in copies.orEmpty().take(60)) Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { Small(app.t("hi.item", "date" to label(day), "id" to name.removePrefix("snap-").take(8))) }
            Btn(app.t("hi.restore"), small = true) {
                attempt {
                    val snapshot = app.sync.readCopy(day, name)
                    val t = snapshot.getJSONObject("transactions")
                    val count = t.keys().asSequence().count { !t.getJSONObject(it).optBoolean("deleted") }
                    ready = org.json.JSONObject().put("app", "quattrino").put("format", 1).put("snapshot", snapshot).toString()
                    readyInfo = day to count
                    ask = day to name
                }
            }
        }
        if (message.isNotEmpty()) Small(message, C.accentInk)
        before?.let { old ->
            Btn(app.t("hi.undo")) {
                replace(old)
                before = null
                message = ""
            }
        }
    }
    if (ask != null) Confirm(app, app.t("hi.confirm", "date" to label(readyInfo.first), "n" to readyInfo.second), { ask = null }) {
        ask = null
        before = app.book?.exportBackup()
        ready?.let(::replace)
        message = app.t("hi.done")
    }
}
