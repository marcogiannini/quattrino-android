package com.marcosbox.quattrino.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject
import java.time.LocalDate

/** Campi leggibili di una voce, per confrontare le due versioni di un conflitto. */
private fun describe(app: AppState, r: JSONObject): List<Pair<String, String>> {
    val out = mutableListOf<Pair<String, String>>()
    fun add(key: String, value: String) { if (value.isNotEmpty()) out += key to value }
    fun text(key: String) = if (r.has(key) && !r.isNull(key)) r.get(key).toString() else ""
    if (r.optBoolean("deleted")) add("deleted", app.t("sy.deleted"))
    for (key in listOf("date", "startDate", "dueDate", "since")) {
        add(key, runCatching { app.dateLabel(LocalDate.parse(text(key))) }.getOrDefault(""))
    }
    add("name", text("name"))
    for (key in listOf("amountCents", "targetCents", "savedCents", "openingCents")) {
        if (r.has(key) && !r.isNull(key)) add(key, app.money(r.getLong(key)))
    }
    val book = app.book
    if (text("categoryId").isNotEmpty()) add("categoryId", app.categoryName(book?.categories()?.firstOrNull { it.id == text("categoryId") }))
    add("note", text("note"))
    if (text("payment").isNotEmpty()) add("payment", app.paymentName(text("payment")))
    if (text("accountId").isNotEmpty()) add("accountId", book?.accounts()?.firstOrNull { it.id == text("accountId") }?.name ?: "")
    if (text("personId").isNotEmpty()) add("personId", app.personName(text("personId")))
    if (text("receiptId").isNotEmpty()) add("receiptId", app.t("rx.label"))
    if (r.optBoolean("archived")) add("archived", app.t("sy.archived"))
    return out
}

@Composable
private fun Version(label: String, fields: List<Pair<String, String>>, other: List<Pair<String, String>>) {
    val theirs = other.toMap()
    Text(
        buildAnnotatedString {
            withStyle(SpanStyle(color = C.muted)) { append("$label: ") }
            fields.forEachIndexed { i, (key, value) ->
                if (i > 0) append(" · ")
                if (theirs[key] == value) append(value)
                else withStyle(SpanStyle(color = C.accent, fontWeight = FontWeight.Bold)) { append(value) }
            }
        },
        color = C.text, fontSize = 14.sp, lineHeight = 19.sp,
    )
}

@Composable
fun ConflictList(app: AppState) {
    val sync = app.sync
    if (sync.conflicts.isEmpty()) return
    H3(app.t("sy.conflicts"))
    Muted(app.t("sy.conflictsHelp"))
    Btn(app.t("sy.ignoreAll"), small = true) { sync.dismissAll() }
    app.rev // la versione tenuta si rilegge a ogni modifica
    for (c in sync.conflicts) {
        val kept = app.book?.record(c.table, c.id)?.let { describe(app, it) }.orEmpty()
        val lost = describe(app, c.loser)
        Divider1()
        H3(app.t("sy.t.${c.table}") + " · " + app.t(if (c.remoteWon) "sy.won.remote" else "sy.won.local"))
        Version(app.t("sy.kept"), kept, lost)
        Version(app.t("sy.discarded"), lost, kept)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Btn(app.t("sy.restoreOther"), small = true) {
                app.edit { it.restoreRecord(c.table, c.loser) }
                sync.dismiss(c)
            }
            Btn(app.t("sy.ignore"), small = true) { sync.dismiss(c) }
        }
    }
}
