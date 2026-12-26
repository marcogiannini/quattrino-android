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
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.time.LocalDate

private const val MAX_BACKUP = 25 * 1024 * 1024
private const val XLSX_MIME = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"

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
    val csv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        val book = app.book
        if (uri != null && book != null) {
            val categories = book.categories().associateBy { it.id }
            val text = toCsv(book.transactions(), app.t("csv.header") + (if (app.hasPeople) ";" + app.t("pe.person") else ""), app.t("csv.income"), app.t("csv.expense"), { id -> categories[id]?.let(app::categoryName) ?: app.t("csv.removed") }, app::paymentName, if (app.hasPeople) ({ app.personName(it.personId) }) else null)
            message = if (runCatching { write(context, uri, text.toByteArray()) }.isSuccess) app.t("bk.csvSaved") else app.t("common.unexpected")
        }
    }

    val xlsx = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(XLSX_MIME)) { uri ->
        val book = app.book
        if (uri != null && book != null) {
            val categories = book.categories().associateBy { it.id }
            val data = toXlsx(book.transactions(), app.t("csv.header") + (if (app.hasPeople) ";" + app.t("pe.person") else ""), app.t("csv.income"), app.t("csv.expense"), { id -> categories[id]?.let(app::categoryName) ?: app.t("csv.removed") }, app::paymentName, if (app.hasPeople) ({ app.personName(it.personId) }) else null)
            message = if (runCatching { write(context, uri, data) }.isSuccess) app.t("bk.xlsxSaved") else app.t("common.unexpected")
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
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Btn(app.t("bk.export"), primary = true) { export.launch("quattrino-backup-${LocalDate.now()}.${if (pass.isEmpty()) "json" else "quattrino"}") }
            Btn(app.t("bk.csv")) { csv.launch("quattrino-${app.t("bk.csvName")}-${LocalDate.now()}.csv") }
        }
        Btn(app.t("bk.xlsx")) { xlsx.launch("quattrino-${app.t("bk.csvName")}-${LocalDate.now()}.xlsx") }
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

/** UTF-8 se valido, altrimenti Windows-1252 (tipico degli estratti conto). */
private fun decode(bytes: ByteArray): String = try {
    Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString()
} catch (e: java.nio.charset.CharacterCodingException) {
    String(bytes, charset("windows-1252"))
}

private class Source(val name: String, val table: Table?)

@Composable
fun ImportPanel(app: AppState) {
    val book = app.book ?: return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var sheets by remember { mutableStateOf<List<Source>>(emptyList()) }
    var index by remember { mutableIntStateOf(0) }
    var monthFirst by remember { mutableStateOf(false) }
    var create by remember { mutableStateOf(true) }
    var skip by remember { mutableStateOf(true) }
    var message by remember { mutableStateOf("") }

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            sheets = emptyList()
            message = ""
            val result = withContext(Dispatchers.Default) {
                runCatching {
                    val bytes = read(context, uri, MAX_IMPORT_BYTES) ?: throw BookException("too-big")
                    if (isXlsx(bytes) || isLegacyXls(bytes)) readXlsx(bytes).map { Source(it.name, findTable(it.rows)) }
                    else listOf(Source("", findTable(parseCsv(decode(bytes)))))
                }
            }
            result.onSuccess { list ->
                val first = list.indexOfFirst { it.table != null }
                if (first < 0) message = app.t("im.noColumns")
                else if (list.size == 1 && list[0].table!!.rows.isEmpty()) message = app.t("im.empty")
                else {
                    index = first
                    sheets = list
                }
            }.onFailure {
                message = if ((it as? BookException)?.code == "too-big") app.t("im.tooBig") else app.errorText(it as? Exception ?: Exception())
            }
        }
    }

    val table = sheets.getOrNull(index)?.table
    val plan = remember(table, monthFirst, create, app.rev) {
        table?.let {
            planImport(it, book.categories(), book.transactions(), monthFirst, create, categoryAliases())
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
