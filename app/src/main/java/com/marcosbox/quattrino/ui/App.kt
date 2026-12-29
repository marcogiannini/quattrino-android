package com.marcosbox.quattrino.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.activity.compose.BackHandler
import com.marcosbox.quattrino.data.Transfer
import com.marcosbox.quattrino.data.Tx
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.YearMonth

private val TABS = listOf("home" to "house", "tx" to "receipt-euro", "stats" to "chart-column", "budget" to "target", "settings" to "settings")

/** `tx` nullo = nuovo movimento. */
class EditorRequest(val tx: Tx?, val draft: BillDraft? = null, val copy: Tx? = null, val transfer: Transfer? = null)

@Composable
fun App(app: AppState) {
    if (app.locked) {
        LockScreen(app)
        return
    }
    var tab by rememberSaveable { mutableStateOf("home") }
    var month by remember { mutableStateOf(YearMonth.now()) }
    var editor by remember { mutableStateOf<EditorRequest?>(null) }
    // Sezione aperta nelle impostazioni (null = il menu) e, al suo interno, il riquadro su cui fermarsi ("people").
    var section by rememberSaveable { mutableStateOf<String?>(null) }
    var focus by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(app.newRequested) {
        if (app.newRequested) {
            editor = EditorRequest(null)
            app.newRequested = false
        }
    }
    var bill by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(app.splitRequested) {
        if (app.splitRequested) {
            bill = true
            app.splitRequested = false
        }
    }
    LaunchedEffect(app.toast) {
        if (app.toast != null) {
            delay(6000)
            app.toast = null
        }
    }
    // Al cambio di giorno si creano le ricorrenze scadute anche con l'app aperta.
    LaunchedEffect(Unit) {
        while (true) {
            delay(60 * 60 * 1000L)
            app.recurring()
        }
    }
    // Con l'app aperta si controlla ogni minuto se altri dispositivi hanno scritto qualcosa.
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000L)
            app.sync.schedule(0)
        }
    }
    fun openSettings(id: String?) {
        section = id
        tab = "settings"
    }
    BackHandler(tab != "home") { tab = "home" }
    BackHandler(tab == "settings" && section != null) { section = null }

    Column(Modifier.fillMaxSize().background(C.bg).statusBarsPadding()) {
        Box(Modifier.weight(1f)) {
            key(tab, section) {
                val scroll = rememberScrollState()
                val scope = rememberCoroutineScope()
                Column(
                    Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = 16.dp).padding(top = 8.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    if (app.sync.provider != "off") Row(
                        Modifier.fillMaxWidth().clickable { openSettings("sync") },
                        horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Lucide("cloud", 14.dp, C.muted)
                        Spacer(Modifier.width(6.dp))
                        Text(syncLabel(app), color = C.muted, fontSize = 13.sp)
                    }
                    if (app.saveError) ErrorText(app.t("app.saveError"))
                    if (app.storage.unreadable) ErrorText(app.tr("I dati salvati non si leggono. Ne ho conservata una copia: importa un backup.", "The saved data can’t be read. A copy was kept: restore a backup."))
                    when (tab) {
                        "home" -> Overview(
                            app, month, { month = it }, { editor = EditorRequest(it) }, { editor = EditorRequest(null, transfer = it) },
                            openBudget = { tab = "budget" }, openTransactions = { tab = "tx" },
                            openSettings = { openSettings(if (it == "backup") "data" else it) },
                            openBill = { bill = true },
                            onNew = { editor = EditorRequest(null) },
                        )
                        "tx" -> Transactions(app, month, { month = it }, { editor = EditorRequest(null, transfer = it) }) { editor = EditorRequest(it) }
                        "stats" -> Stats(app, month, { scope.launch { scroll.scrollTo(0) } }) { month = it }
                        "budget" -> Budgets(app, month) { month = it }
                        else -> Settings(app, section, { section = it }, focus) { focus = null }
                    }
                }
            }
            Box(
                Modifier.align(Alignment.BottomEnd).padding(16.dp).size(60.dp).clip(RoundedCornerShape(18.dp)).background(C.accent)
                    .clickable { editor = EditorRequest(null) },
                contentAlignment = Alignment.Center,
            ) { Lucide("plus", 28.dp, Color.Black, app.t("app.add")) }
            app.toast?.let { toast ->
                Row(
                    Modifier.align(Alignment.BottomCenter).padding(start = 16.dp, end = 88.dp, bottom = 20.dp).fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp)).background(C.text).padding(start = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(toast.message, color = C.bg, fontSize = 14.sp, modifier = Modifier.weight(1f).padding(vertical = 14.dp))
                    toast.undo?.let { undo ->
                        Text(app.t("common.undo"), color = C.bg, fontWeight = FontWeight.ExtraBold, modifier = Modifier.clickable { undo(); app.toast = null }.padding(14.dp))
                    }
                }
            }
        }
        Divider1()
        Row(Modifier.fillMaxWidth().background(C.bg).navigationBarsPadding().height(68.dp)) {
            for ((id, icon) in TABS) {
                val on = tab == id
                Column(Modifier.weight(1f).fillMaxHeight().clickable { if (id == "settings") openSettings(null) else tab = id }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(36.dp, 3.dp).background(if (on) C.accent else Color.Transparent))
                    Spacer(Modifier.height(9.dp))
                    Lucide(icon, 24.dp, if (on) C.text else C.muted)
                    Text(app.t("nav.$id"), fontSize = 11.sp, color = if (on) C.text else C.muted, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
    editor?.let { req -> key(req) { TransactionSheet(app, req.tx, req.draft, req.copy, req.transfer, { editor = EditorRequest(null, copy = it) }, { editor = null; openSettings("accounts") }) { editor = null } } }
    if (bill) BillSheet(app, onClose = { bill = false }) { draft ->
        bill = false
        editor = EditorRequest(null, draft)
    }
    if (app.tutorial && editor == null) Tutorial(app) { app.closeTutorial() }
    else app.news.firstOrNull()?.takeIf { editor == null && !bill }?.let { news ->
        key(news) {
            News(app, news) { open ->
                app.closeNews()
                if (open && news == "newsScan") editor = EditorRequest(null)
                else if (open) {
                    focus = "people"
                    openSettings("accounts")
                }
            }
        }
    }
}

@Composable
private fun LockScreen(app: AppState) {
    var pass by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var fails by rememberSaveable { mutableIntStateOf(0) }
    var wait by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(wait) {
        if (wait > 0) {
            delay(1000)
            wait--
        }
    }
    Column(
        Modifier.fillMaxSize().background(C.bg).safeDrawingPadding().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
    ) {
        H1(app.t("lock.title"))
        Muted(app.t("lock.help"))
        Field(app.t("lock.pass"), pass, { pass = it }, password = true)
        ErrorText(if (wait > 0) app.t("lock.wait", "s" to wait) else error)
        Btn(app.t("lock.unlock"), Modifier.fillMaxWidth(), primary = true, enabled = !busy && wait == 0 && pass.isNotEmpty()) {
            busy = true
            scope.launch {
                val result = withContext(Dispatchers.Default) { runCatching { app.unlock(pass) } }
                busy = false
                result.onSuccess { app.unlocked(it) }.onFailure {
                    fails++
                    // Dopo cinque errori si aspetta sempre di più.
                    if (fails >= 5) wait = minOf(300, 5 shl (fails - 5).coerceAtMost(6))
                    error = app.t("lock.wrong")
                }
            }
        }
    }
}
