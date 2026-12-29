package com.marcosbox.quattrino.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.marcosbox.quattrino.data.Category
import com.marcosbox.quattrino.data.PAYMENTS
import com.marcosbox.quattrino.data.Transfer
import com.marcosbox.quattrino.data.Tx
import com.marcosbox.quattrino.data.movements
import java.time.YearMonth

internal val PAYMENT_ICON = mapOf(
    "cash" to "banknote", "debit" to "credit-card", "credit" to "wallet-cards", "transfer" to "arrow-left-right",
    "direct-debit" to "repeat", "wallet" to "wallet", "other" to "ellipsis",
)

@Composable
fun TxRow(app: AppState, tx: Tx, category: Category?, line: Boolean = true, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(44.dp).border(1.dp, C.lineStrong, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) { CategoryIcon(category, 22.dp, C.text) }
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(app.categoryName(category), color = C.text, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (tx.recurringId != null) Lucide("refresh-cw", 13.dp, C.muted, app.t("tx.recurringBadge"))
            }
            val note = listOfNotNull(app.personName(tx.personId).ifEmpty { null }, tx.payment?.let(app::paymentName), tx.note.ifEmpty { null }).joinToString(" · ")
            if (note.isNotEmpty()) Text(note, color = C.muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text((if (tx.income) "+" else "−") + app.money(tx.cents), color = if (tx.income) C.accentInk else C.text, fontWeight = FontWeight.ExtraBold)
    }
    if (line) Divider1()
}

fun AppState.accountName(id: String): String = book?.accounts()?.firstOrNull { it.id == id }?.name ?: "—"

/** Un trasferimento tra conti: senza segno e più tenue, perché non è né una spesa né un'entrata. */
@Composable
fun TransferRow(app: AppState, x: Transfer, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(44.dp).border(1.dp, C.lineStrong, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) { Lucide("arrow-left-right", 22.dp, C.muted) }
        Column(Modifier.weight(1f)) {
            Text("${app.accountName(x.fromId)} → ${app.accountName(x.toId)}", color = C.muted, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(app.t("tr.name") + if (x.note.isEmpty()) "" else " · ${x.note}", color = C.muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(app.money(x.cents), color = C.muted, fontWeight = FontWeight.ExtraBold)
    }
}

/** Righe mostrate alla volta: la ricerca su tutto lo storico può trovarne migliaia. */
private const val PAGE = 100

@Composable
fun Transactions(app: AppState, month: YearMonth, onMonth: (YearMonth) -> Unit, onTransfer: (Transfer) -> Unit, onEdit: (Tx) -> Unit) {
    val book = app.book ?: return
    val rev = app.rev
    val txs = remember(rev) { book.transactions() }
    val transfers = remember(rev) { book.transfers() }
    val categories = remember(rev) { book.categories() }
    val byId = remember(rev) { categories.associateBy { it.id } }
    val accounts = remember(rev) { book.accounts() }
    val people = remember(rev) { book.personIds() }
    var type by remember { mutableStateOf("all") }
    var cat by remember { mutableStateOf("all") }
    var pay by remember { mutableStateOf("all") }
    var who by remember { mutableStateOf("all") }
    var acc by remember { mutableStateOf("all") }
    var q by remember { mutableStateOf("") }
    var open by remember { mutableStateOf(false) }
    val needle = q.trim().lowercase(app.locale)
    val searching = needle.isNotEmpty()
    val active = listOf(type, cat, pay, who, acc).count { it != "all" }

    H1(app.t("tx.title"))
    if (searching) Muted(app.t("tx.searchAll")) else MonthNav(app, month, onMonth)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Field(app.t("tx.searchPh"), q, { q = it }, Modifier.weight(1f))
        Chip(app.t("tx.filters") + if (active > 0) " ($active)" else "", active > 0) { open = !open }
    }
    if (open) Card {
        Select(app.t("tx.type"), listOf("all" to app.t("tx.all"), "expense" to app.t("common.expenses"), "income" to app.t("common.income")) + if (transfers.isEmpty()) emptyList() else listOf("transfer" to app.t("tr.plural")), type) { type = it }
        Select(app.t("tx.category"), listOf("all" to app.t("tx.allCats")) + categories.map { it.id to app.categoryName(it) }, cat) { cat = it }
        Select(app.t("tx.payment"), listOf("all" to app.t("tx.allPay")) + PAYMENTS.map { it to app.paymentName(it) } + ("none" to app.t("sheet.payNone")), pay) { pay = it }
        if (accounts.isNotEmpty()) Select(app.t("ac.account"), listOf("all" to app.t("ac.all")) + accounts.map { it.id to it.name } + ("none" to app.t("ac.none")), acc) { acc = it }
        if (app.hasPeople) Select(app.t("pe.person"), listOf("all" to app.t("pe.all")) + app.personOptions() + ("none" to app.t("pe.none")), who) { who = it }
        if (active > 0) Btn(app.t("tx.resetFilters")) {
            type = "all"; cat = "all"; pay = "all"; who = "all"; acc = "all"
        }
    }

    // Con una ricerca si guarda tutto lo storico, non solo il mese mostrato.
    val found = remember(rev, month, type, cat, pay, who, acc, needle, app.lang) {
        txs.filter { x ->
            (searching || YearMonth.from(x.date) == month) &&
                (type == "all" || type != "transfer" && x.income == (type == "income")) &&
                (cat == "all" || x.categoryId == cat) &&
                (pay == "all" || if (pay == "none") x.payment == null else x.payment == pay) &&
                (who == "all" || if (who == "none") x.personId !in people else x.personId == who) &&
                (acc == "all" || if (acc == "none") accounts.none { it.id == x.accountId } else x.accountId == acc) &&
                (!searching || needle in x.note.lowercase(app.locale) || needle in app.categoryName(byId[x.categoryId]).lowercase(app.locale))
        }
    }
    // Un trasferimento non ha categoria, metodo o persona: con quei filtri non compare.
    val rows = remember(found, transfers, month, type, cat, pay, who, acc, needle, app.lang) {
        val moved = if ((type != "all" && type != "transfer") || cat != "all" || pay != "all" || who != "all" || acc == "none") emptyList()
        else transfers.filter { x ->
            (searching || YearMonth.from(x.date) == month) &&
                (acc == "all" || x.fromId == acc || x.toId == acc) &&
                (!searching || listOf(x.note, app.accountName(x.fromId), app.accountName(x.toId), app.t("tr.name")).any { needle in it.lowercase(app.locale) })
        }
        movements(found, moved)
    }
    // Cambiando mese, ricerca o filtri si riparte dall'inizio dell'elenco.
    var limit by remember(month, type, cat, pay, who, acc, needle) { mutableIntStateOf(PAGE) }
    if (rows.isEmpty()) Muted(app.t("tx.empty"))
    else {
        var line = if (rows.size == 1) app.t("tx.count1") else app.t("tx.count", "n" to rows.size)
        if (searching || active > 0) {
            val income = found.filter { it.income }.sumOf { it.cents }
            val expense = found.filter { !it.income }.sumOf { it.cents }
            if (income > 0) line += " · +" + app.money(income)
            if (expense > 0) line += " · −" + app.money(expense)
        }
        Muted(line)
    }
    for ((date, day) in rows.take(limit).groupBy { it.date }) Column {
        H3(if (searching) app.dateLabel(date) else app.dayLabel(date).replaceFirstChar { it.titlecase(app.locale) })
        for (x in day) {
            x.tx?.let { TxRow(app, it, byId[it.categoryId]) { onEdit(it) } }
            x.transfer?.let {
                TransferRow(app, it) { onTransfer(it) }
                Divider1()
            }
        }
    }
    if (rows.size > limit) Btn(app.t("tx.more")) { limit += PAGE }
}
