package com.marcosbox.quattrino.ui

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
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
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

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

/** Un file scelto, con le impostazioni che valgono solo per lui. */
private data class Loaded(
    val id: Int,
    val name: String,
    val sheets: List<ImportSource>,
    val sheet: Int,
    val monthFirst: Boolean,
    val accountNotes: Boolean,
    /** Conto scelto per ogni conto nominato nel file; "" per i file che non ne nominano. */
    val accounts: Map<String, String?>,
) {
    val qif get() = sheets[sheet].qif
}

private fun fileName(context: Context, uri: Uri): String =
    runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
    }.getOrNull() ?: uri.lastPathSegment ?: "?"

@Composable
fun ImportPanel(app: AppState) {
    val book = app.book ?: return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var files by remember { mutableStateOf<List<Loaded>>(emptyList()) }
    // File non letti, con il motivo: gli altri si importano lo stesso.
    var failed by remember { mutableStateOf<List<String>>(emptyList()) }
    var create by remember { mutableStateOf(true) }
    var skip by remember { mutableStateOf(true) }
    // Abbinamenti toccati dall'utente; vuoto vuol dire "segui la scelta generale".
    var mapping by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var message by remember { mutableStateOf("") }
    var confirmUndo by remember { mutableStateOf(false) }

    /** Il file letto, oppure il motivo per cui non si può importare. */
    fun load(id: Int, uri: Uri, name: String, accounts: List<Account>): Pair<Loaded?, String> {
        val list = try {
            readImportFile(read(context, uri, MAX_IMPORT_BYTES) ?: return null to app.t("im.tooBig"))
        } catch (e: Throwable) {
            return null to app.errorText(e as? Exception ?: Exception())
        }
        val first = list.indexOfFirst { it.table != null }
        if (first < 0) return null to app.t("im.noColumns")
        if (list.size == 1 && list[0].table!!.rows.isEmpty()) return null to app.t("im.empty")
        val qif = list[first].qif
        // Se il file nomina un conto che esiste già, si propone quello.
        val named = (qif?.accounts?.distinct() ?: listOf("")).associateWith { a -> accounts.firstOrNull { it.name.trim().equals(a, ignoreCase = true) }?.id }
        return Loaded(id, name, list, first, qif?.monthFirst ?: false, false, named) to ""
    }

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) scope.launch {
            files = emptyList()
            failed = emptyList()
            message = ""
            val accounts = book.accounts()
            val results = withContext(Dispatchers.Default) {
                uris.take(MAX_IMPORT_FILES).mapIndexed { i, uri -> fileName(context, uri).let { name -> name to load(i, uri, name, accounts) } }
            }
            val loaded = results.mapNotNull { it.second.first }
            // Le categorie dei QIF vengono da altri programmi: si propone un abbinamento. Negli altri file decide l'utente.
            mapping = loaded.mapNotNull { it.qif }.flatMap { q ->
                planImport(q.table, book.categories(), emptyList(), false, true, categoryAliases()).unmatched
            }.associate { it.key to (guessCategory(it.name, it.income, book.categories(), categoryAliases()) ?: "") }
            failed = results.filter { it.second.first == null }.map { (name, r) -> if (uris.size > 1) "$name: ${r.second}" else r.second } +
                listOfNotNull(app.t("im.tooMany").takeIf { uris.size > MAX_IMPORT_FILES })
            files = loaded
        }
    }

    val accounts = remember(app.rev) { book.accounts() }
    val plans: Map<Int, ImportPlan> = remember(files, create, mapping, app.rev) {
        val usable = files.filter { it.sheets[it.sheet].table != null }
        val done = planFiles(
            usable.map { f ->
                val q = f.qif
                ImportFile(if (q != null && f.accountNotes) q.withAccountNotes() else f.sheets[f.sheet].table!!, f.monthFirst) { f.accounts[q?.accounts?.getOrNull(it) ?: ""] }
            },
            book.categories(), book.transactions(), create, categoryAliases(), mapping, accounts.map { it.id }.toSet(),
        )
        usable.map { it.id }.zip(done).toMap()
    }

    Card {
        H2(app.t("im.title"))
        Muted(app.t("im.help") + " " + app.t("im.multi"))
        Btn(app.t("im.file")) { pick.launch(arrayOf("*/*")) }
        for (x in failed) ErrorText(x)
        for (f in files) key(f.id) {
            FileOptions(
                app, f, plans[f.id], accounts, skip, heading = files.size > 1 || failed.isNotEmpty(),
                onChange = { new -> files = files.map { if (it.id == new.id) new else it } },
                onRemove = { files = files.filter { it.id != f.id } },
            )
        }
        if (plans.isNotEmpty()) {
            val items = plans.values.flatMap { it.items }
            val unmatched = allUnmatched(plans.values.toList())
            Select(app.t("im.unknown"), listOf(true to app.t("im.u.create"), false to app.t("im.u.fallback")), create) { create = it }
            Row(Modifier.clickable { skip = !skip }, verticalAlignment = Alignment.CenterVertically) {
                Checkbox(skip, { skip = it })
                Small(app.t("im.skipDup"))
            }
            if (unmatched.isNotEmpty()) {
                H3(app.t("im.map"))
                Muted(app.t("im.map.help"))
                for (u in unmatched) key(u.key) {
                    val default = if (create && u.name.length <= 40) app.t("im.map.create", "name" to u.name) else app.t("im.map.other")
                    val options = listOf("" to default) + book.categories().filter { it.fits(u.income) }.map { it.id to app.categoryName(it) }
                    Select("${u.name} (${u.count})", options, mapping[u.key] ?: "") { mapping = mapping + (u.key to it) }
                }
            }
            val chosen = items.filter { !(skip && it.duplicate) }
            val dups = items.count { it.duplicate }
            val created = categoriesToCreate(chosen).size
            var summary = app.t("im.summary", "n" to chosen.size)
            if (skip && dups > 0) summary += app.t("im.summaryDup", "d" to dups)
            if (created == 1) summary += app.t("im.summaryNew1")
            else if (created > 1) summary += app.t("im.summaryNew", "c" to created)
            H3(summary)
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
                        val (next, added, receipt) = commitImport(book, items, skip)
                        app.replace(next)
                        app.rememberImport(receipt)
                        files = emptyList()
                        failed = emptyList()
                        app.t("im.done", "n" to added)
                    } catch (e: BookException) {
                        app.errorText(e)
                    }
                }
            }
        }
        if (message.isNotEmpty()) Small(message, C.accentInk)
        val last = app.lastImport
        if (last != null && files.isEmpty()) {
            val (untouched, edited) = remember(last, app.rev) { book.importedBy(last) }
            if (untouched > 0) {
                val day = Instant.ofEpochMilli(last.from.substringBefore('-').toLongOrNull() ?: 0).atZone(ZoneId.systemDefault()).toLocalDate()
                Muted(app.t("im.last", "date" to app.dateLabel(day)))
                Btn(app.t("im.undo")) { confirmUndo = true }
                if (confirmUndo) Confirm(
                    app, app.t("im.undoConfirm", "n" to untouched) + if (edited > 0) app.t("im.undoKept", "k" to edited) else "", { confirmUndo = false },
                ) {
                    confirmUndo = false
                    var n = 0
                    val problem = app.edit { n = it.undoImport(last) }
                    if (problem == null) app.rememberImport(null)
                    message = problem ?: app.t("im.undone", "n" to n)
                }
            }
        }
    }
}

@Composable
private fun FileOptions(
    app: AppState, file: Loaded, plan: ImportPlan?, accounts: List<Account>, skip: Boolean,
    /** Nome del file, conteggio e "Togli": solo quando i file sono più di uno. */
    heading: Boolean,
    onChange: (Loaded) -> Unit, onRemove: () -> Unit,
) {
    val entering = plan?.items.orEmpty().filter { !(skip && it.duplicate) }
    val qif = file.qif
    if (heading) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f)) {
            H3(file.name)
            if (plan != null) {
                val dups = plan.items.count { it.duplicate }
                Muted(app.t("im.count", "n" to entering.size) + if (skip && dups > 0) app.t("im.summaryDup", "d" to dups) else "")
            }
        }
        Btn(app.t("im.remove"), small = true, onClick = onRemove)
    }
    if (file.sheets.size > 1) Select(app.t("im.sheet"), file.sheets.mapIndexed { i, s -> i to s.name.ifEmpty { "${app.t("im.sheet")} ${i + 1}" } }, file.sheet) { onChange(file.copy(sheet = it)) }
    if (plan == null) {
        ErrorText(app.t("im.noColumnsSheet"))
        return
    }
    if (accounts.isNotEmpty()) for ((name, id) in file.accounts) key(name) {
        val label = if (file.accounts.size == 1) app.t("ac.account") else if (name.isEmpty()) app.t("im.accountOther") else app.t("im.accountOf", "name" to name)
        Select(label, listOf<Pair<String?, String>>(null to app.t("ac.none")) + accounts.map { it.id to it.name }, id) { onChange(file.copy(accounts = file.accounts + (name to it))) }
    }
    for (a in accounts) {
        val n = entering.count { it.input.accountId == a.id && it.input.date < a.since }
        if (n > 0) Muted(app.t("im.before", "name" to a.name, "date" to app.dateLabel(a.since), "n" to n))
    }
    Select(app.t("im.dateOrder"), listOf(false to app.t("im.dmy"), true to app.t("im.mdy")), file.monthFirst) { onChange(file.copy(monthFirst = it)) }
    qif?.accountName?.let { name ->
        Row(Modifier.clickable { onChange(file.copy(accountNotes = !file.accountNotes)) }, verticalAlignment = Alignment.CenterVertically) {
            Checkbox(file.accountNotes, { onChange(file.copy(accountNotes = it)) })
            Small(app.t("im.accountNote", "name" to name))
        }
    }
    if (qif != null) {
        if (qif.zero > 0) Muted(app.t("im.q.zero", "n" to qif.zero))
        if (qif.transfers > 0) Muted(app.t("im.q.transfers", "n" to qif.transfers))
        if (qif.investments > 0) Muted(app.t("im.q.invest", "n" to qif.investments))
    }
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
}
