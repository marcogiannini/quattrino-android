package com.marcosbox.quattrino.ui

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Checkbox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.marcosbox.quattrino.data.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.time.LocalDate

private const val MAX_BACKUP = 25 * 1024 * 1024

/** Formati in cui si esportano i movimenti: ognuno si può reimportare. */
private val TX_FORMATS = listOf(
    "csv" to "text/csv",
    "xlsx" to "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
    "xls" to "application/vnd.ms-excel",
    "ods" to ODS_MIME,
    "odt" to ODT_MIME,
)

private fun transactionsFile(app: AppState, book: Book, format: String): ByteArray {
    val categories = book.categories().associateBy { it.id }
    val header = app.t("csv.header") + if (app.hasPeople) ";" + app.t("pe.person") else ""
    val income = app.t("csv.income")
    val expense = app.t("csv.expense")
    val category = { id: String -> categories[id]?.let(app::categoryName) ?: app.t("csv.removed") }
    val person: ((Tx) -> String)? = if (app.hasPeople) ({ app.personName(it.personId) }) else null
    val txs = book.transactions()
    fun table() = exportTable(txs, header, income, expense, category, app::paymentName, person)
    return when (format) {
        "xlsx" -> toXlsx(txs, header, income, expense, category, app::paymentName, person)
        "xls" -> toXls(table())
        "ods", "odt" -> toOdf(table(), text = format == "odt")
        else -> toCsv(txs, header, income, expense, category, app::paymentName, person).toByteArray()
    }
}

/** Legge un file scelto dall'utente, fino a `limit` byte; `null` se è più grande. */
private fun read(context: Context, uri: Uri, limit: Int): ByteArray? {
    context.contentResolver.openInputStream(uri)!!.use { input ->
        val out = ByteArrayOutputStream()
        val chunk = ByteArray(64 * 1024)
        while (true) {
            val n = input.read(chunk)
            if (n < 0) return out.toByteArray()
            out.write(chunk, 0, n)
            if (out.size() > limit) return null
        }
    }
}

private fun write(context: Context, uri: Uri, data: ByteArray) =
    context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(data) }

@Composable
fun BackupPanel(app: AppState) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pass by remember { mutableStateOf("") }
    var mode by remember { mutableStateOf("merge") }
    var message by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf<Uri?>(null) }

    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val book = app.book
        if (uri != null && book != null) scope.launch {
            val secret = pass
            val plain = book.exportBackup().toByteArray()
            val ok = withContext(Dispatchers.Default) { runCatching { write(context, uri, if (secret.isEmpty()) plain else Vault(secret).encrypt(plain)) }.isSuccess }
            if (ok) app.storage.prefs.edit().putLong("backupAt", System.currentTimeMillis()).apply()
            message = if (!ok) app.t("common.unexpected") else app.t(if (secret.isEmpty()) "bk.savedPlain" else "bk.savedEnc")
        }
    }
    var format by remember { mutableStateOf("csv") }
    // Un selettore per formato: il tipo del file va dichiarato quando lo si crea, o Android cambia l'estensione.
    val savers = TX_FORMATS.associate { (name, mime) ->
        name to key(name) {
            rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(mime)) { uri ->
                val book = app.book
                if (uri != null && book != null) scope.launch {
                    val ok = withContext(Dispatchers.Default) { runCatching { write(context, uri, transactionsFile(app, book, name)) }.isSuccess }
                    message = app.t(if (ok) "bk.txSaved" else "common.unexpected")
                }
            }
        }
    }

    fun restore(uri: Uri) {
        val book = app.book ?: return
        val secret = pass
        val replace = mode == "replace"
        scope.launch {
            val result = withContext(Dispatchers.Default) {
                runCatching {
                    val raw = read(context, uri, MAX_BACKUP) ?: throw BookException("backup-invalid")
                    val plain = if (Vault.isEncrypted(raw)) {
                        if (secret.isEmpty()) throw BookException("need-pass")
                        Vault(secret).decrypt(raw)
                    } else raw
                    // Si lavora su una copia: se qualcosa non va, i dati restano come sono.
                    val next = book.copy()
                    val text = String(plain, Charsets.UTF_8)
                    if (replace) next.replaceAll(text) else next.importBackup(text)
                    next
                }
            }
            result.onSuccess {
                app.replace(it)
                app.recurring()
                message = app.t(if (replace) "bk.restored" else "bk.merged")
            }.onFailure {
                message = if ((it as? BookException)?.code == "need-pass") app.t("bk.needPass") else app.errorText(it as? Exception ?: Exception())
            }
        }
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) if (mode == "replace") confirm = uri else restore(uri)
    }

    Card {
        H2(app.t("bk.title"))
        Muted(app.t("bk.help"))
        Field(app.t("bk.pass"), pass, { pass = it }, password = true)
        Btn(app.t("bk.export"), primary = true) { export.launch("quattrino-backup-${LocalDate.now()}.${if (pass.isEmpty()) "json" else "quattrino"}") }
        Select(app.t("bk.format"), TX_FORMATS.map { (f, _) -> f to app.t("bk.f.$f") }, format) { format = it }
        Btn(app.t("bk.exportTx")) { savers.getValue(format).launch("quattrino-${app.t("bk.csvName")}-${LocalDate.now()}.$format") }
        Muted(app.t("bk.mode"))
        Segmented(listOf("merge" to app.t("bk.merge"), "replace" to app.t("bk.replace")), mode) { mode = it }
        Btn(app.t("bk.restoreBtn")) { pick.launch(arrayOf("*/*")) }
        if (message.isNotEmpty()) Small(message, C.accentInk)
    }
    confirm?.let { uri ->
        Confirm(app, app.t("bk.confirmReplace"), { confirm = null }) {
            confirm = null
            restore(uri)
        }
    }
}

@Composable
fun ImportPanel(app: AppState) {
    val book = app.book ?: return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var sheets by remember { mutableStateOf<List<ImportSource>>(emptyList()) }
    var index by remember { mutableIntStateOf(0) }
    var monthFirst by remember { mutableStateOf(false) }
    var create by remember { mutableStateOf(true) }
    var skip by remember { mutableStateOf(true) }
    var accountNotes by remember { mutableStateOf(false) }
    // Abbinamenti toccati dall'utente; vuoto vuol dire "segui la scelta generale".
    var mapping by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var message by remember { mutableStateOf("") }

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            sheets = emptyList()
            message = ""
            val result = withContext(Dispatchers.Default) {
                runCatching {
                    val bytes = read(context, uri, MAX_IMPORT_BYTES) ?: throw BookException("too-big")
                    readImportFile(bytes)
                }
            }
            result.onSuccess { list ->
                val first = list.indexOfFirst { it.table != null }
                if (first < 0) message = app.t("im.noColumns")
                else if (list.size == 1 && list[0].table!!.rows.isEmpty()) message = app.t("im.empty")
                else {
                    index = first
                    accountNotes = false
                    // Le categorie dei QIF vengono da altri programmi: si propone un abbinamento. Negli altri file decide l'utente.
                    mapping = list[first].qif?.let { q ->
                        q.monthFirst?.let { monthFirst = it }
                        planImport(q.table, book.categories(), emptyList(), false, true, categoryAliases()).unmatched
                            .associate { it.key to (guessCategory(it.name, it.income, book.categories(), categoryAliases()) ?: "") }
                    } ?: emptyMap()
                    sheets = list
                }
            }.onFailure {
                message = if ((it as? BookException)?.code == "too-big") app.t("im.tooBig") else app.errorText(it as? Exception ?: Exception())
            }
        }
    }

    val qif = sheets.getOrNull(index)?.qif
    val table = if (accountNotes && qif != null) remember(qif) { qif.withAccountNotes() } else sheets.getOrNull(index)?.table
    val plan = remember(table, monthFirst, create, mapping, app.rev) {
        table?.let {
            planImport(it, book.categories(), book.transactions(), monthFirst, create, categoryAliases(), mapping)
        }
    }

    Card {
        H2(app.t("im.title"))
        Muted(app.t("im.help"))
        Btn(app.t("im.file")) { pick.launch(arrayOf("*/*")) }
        if (sheets.size > 1) Select(app.t("im.sheet"), sheets.mapIndexed { i, s -> i to s.name.ifEmpty { "${app.t("im.sheet")} ${i + 1}" } }, index) { index = it }
        if (sheets.isNotEmpty() && table == null) ErrorText(app.t("im.noColumnsSheet"))
        if (plan != null) {
            Select(app.t("im.dateOrder"), listOf(false to app.t("im.dmy"), true to app.t("im.mdy")), monthFirst) { monthFirst = it }
            Select(app.t("im.unknown"), listOf(true to app.t("im.u.create"), false to app.t("im.u.fallback")), create) { create = it }
            Row(Modifier.clickable { skip = !skip }, verticalAlignment = Alignment.CenterVertically) {
                Checkbox(skip, { skip = it })
                Small(app.t("im.skipDup"))
            }
            qif?.accountName?.let { name ->
                Row(Modifier.clickable { accountNotes = !accountNotes }, verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(accountNotes, { accountNotes = it })
                    Small(app.t("im.accountNote", "name" to name))
                }
            }
            if (plan.unmatched.isNotEmpty()) {
                H3(app.t("im.map"))
                Muted(app.t("im.map.help"))
                for (u in plan.unmatched) key(u.key) {
                    val default = if (create && u.name.length <= 40) app.t("im.map.create", "name" to u.name) else app.t("im.map.other")
                    val options = listOf("" to default) + book.categories().filter { it.fits(u.income) }.map { it.id to app.categoryName(it) }
                    Select("${u.name} (${u.count})", options, mapping[u.key] ?: "") { mapping = mapping + (u.key to it) }
                }
            }
            if (qif != null) {
                if (qif.zero > 0) Muted(app.t("im.q.zero", "n" to qif.zero))
                if (qif.transfers > 0) Muted(app.t("im.q.transfers", "n" to qif.transfers))
                if (qif.investments > 0) Muted(app.t("im.q.invest", "n" to qif.investments))
            }
            val chosen = plan.items.filter { !(skip && it.duplicate) }
            val dups = plan.items.count { it.duplicate }
            var summary = app.t("im.summary", "n" to chosen.size)
            if (skip && dups > 0) summary += app.t("im.summaryDup", "d" to dups)
            if (plan.newCategories.size == 1) summary += app.t("im.summaryNew1")
            else if (plan.newCategories.size > 1) summary += app.t("im.summaryNew", "c" to plan.newCategories.size)
            H3(summary)
            if (plan.truncated) ErrorText(app.t("im.truncated"))
            if (plan.errors.isNotEmpty()) {
                ErrorText(if (plan.errors.size == 1) app.t("im.errors1") else app.t("im.errors", "n" to plan.errors.size))
                for ((line, code) in plan.errors.take(8)) {
                    val key = "im.e.$code"
                    val reason = if (key in IT) app.t(key) else app.t("im.e.category-kind")
                    Muted(app.t("im.line", "line" to line, "reason" to reason))
                }
                if (plan.errors.size > 8) Muted(app.t("im.moreErrors", "n" to plan.errors.size - 8))
            }
            if (chosen.isNotEmpty()) {
                H3(app.t("im.sample"))
                val categories = book.categories().associateBy { it.id }
                for (item in chosen.take(5)) {
                    val x = item.input
                    val name = item.newCategory?.let { "$it (${app.t("im.new")})" } ?: app.categoryName(categories[x.categoryId])
                    Line("${app.dateLabel(x.date)} · $name" + if (x.note.isEmpty()) "" else " · ${x.note}", (if (x.income) "+" else "−") + app.money(x.cents))
                }
                Btn(app.t("im.confirm", "n" to chosen.size), primary = true) {
                    message = try {
                        val (next, added) = commitImport(book, plan, skip)
                        app.replace(next)
                        sheets = emptyList()
                        if (added == 0) app.t("im.nothing") else app.t("im.done", "n" to added)
                    } catch (e: BookException) {
                        app.errorText(e)
                    }
                }
            }
        }
        if (message.isNotEmpty()) Small(message, C.accentInk)
    }
}
