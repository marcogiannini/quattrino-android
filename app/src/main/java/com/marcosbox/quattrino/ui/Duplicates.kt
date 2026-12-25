package com.marcosbox.quattrino.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.marcosbox.quattrino.data.*

private class Row0(val id: String, val rule: Boolean, val text: String, val amount: String, val proposed: Boolean)

/** Cerca i movimenti doppi e cancella solo quelli spuntati. */
@Composable
fun DuplicatesPanel(app: AppState) {
    var open by remember { mutableStateOf(false) }
    // Spunte cambiate a mano rispetto alla proposta.
    var picked by remember { mutableStateOf(mapOf<String, Boolean>()) }
    var message by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf(false) }

    val book = app.book ?: return
    val rows = remember(open, app.rev) {
        if (!open) return@remember emptyList<Row0>()
        val categories = book.categories()
        fun row(id: String, rule: Boolean, date: java.time.LocalDate, income: Boolean, cents: Long, cat: String, note: String, proposed: Boolean) = Row0(
            id, rule,
            listOfNotNull(app.dateLabel(date), app.categoryName(categories.firstOrNull { it.id == cat }), note.takeIf { it.isNotBlank() }, app.t("dup.rule").takeIf { rule }).joinToString(" · "),
            (if (income) "+" else "−") + app.money(cents), proposed,
        )
        duplicateTransactions(book.transactions(), categories).flatMap { g ->
            g.items.map { row(it.id, false, it.date, it.income, it.cents, it.categoryId, it.note, it.id in g.extra) }
        } + duplicateRules(book.rules(), categories).flatMap { g ->
            g.items.map { row(it.id, true, it.start, it.income, it.cents, it.categoryId, it.note, it.id in g.extra) }
        }
    }
    val chosen = rows.filter { picked[it.id] ?: it.proposed }

    Card {
        H2(app.t("dup.title"))
        Muted(app.t("dup.help"))
        Btn(app.t("dup.find")) { open = true; message = "" }
        if (open && rows.isEmpty()) Muted(app.t("dup.none"))
        for (r in rows) {
            val on = picked[r.id] ?: r.proposed
            Row(Modifier.fillMaxWidth().clickable { picked = picked + (r.id to !on) }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Checkbox(on, { picked = picked + (r.id to it) }, colors = CheckboxDefaults.colors(checkedColor = C.accent, uncheckedColor = C.lineStrong))
                Text(r.text, color = C.text, fontSize = 14.sp, modifier = Modifier.weight(1f))
                Text(r.amount, color = C.text, fontSize = 14.sp)
            }
        }
        if (rows.isNotEmpty()) Btn(app.t("dup.remove", "n" to chosen.size), primary = true, enabled = chosen.isNotEmpty()) { confirm = true }
        if (message.isNotEmpty()) Muted(message)
    }
    if (confirm) Confirm(app, app.t("dup.confirm", "n" to chosen.size), { confirm = false }) {
        confirm = false
        val n = chosen.size
        app.edit { b -> chosen.forEach { if (it.rule) b.deleteRule(it.id) else b.delete(it.id) } }
        picked = emptyMap()
        message = app.t("dup.done", "n" to n)
    }
}
