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
import com.marcosbox.quattrino.data.Tx
import java.time.YearMonth

internal val PAYMENT_ICON = mapOf(
    "cash" to "banknote", "debit" to "credit-card", "credit" to "wallet-cards", "transfer" to "arrow-left-right",
    "direct-debit" to "repeat", "wallet" to "wallet", "other" to "ellipsis",
)

@Composable
fun TxRow(app: AppState, tx: Tx, category: Category?, onClick: () -> Unit) {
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
    Divider1()
}

@Composable
fun Transactions(app: AppState, month: YearMonth, onMonth: (YearMonth) -> Unit, onEdit: (Tx) -> Unit) {
    val book = app.book ?: return
    val rev = app.rev
    val txs = remember(rev) { book.transactions() }
    val categories = remember(rev) { book.categories() }
    val byId = remember(rev) { categories.associateBy { it.id } }
    var type by remember { mutableStateOf("all") }
    var cat by remember { mutableStateOf("all") }
    var pay by remember { mutableStateOf("all") }
    var who by remember { mutableStateOf("all") }
    val known = remember(rev) { book.personIds() }
    var q by remember { mutableStateOf("") }

    H1(app.t("tx.title"))
    MonthNav(app, month, onMonth)
    Field(app.t("tx.searchPh"), q, { q = it })
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Select(null, listOf("all" to app.t("tx.all"), "expense" to app.t("common.expenses"), "income" to app.t("common.income")), type, Modifier.weight(1f)) { type = it }
        Select(null, listOf("all" to app.t("tx.allPay")) + PAYMENTS.map { it to app.paymentName(it) } + ("none" to app.t("sheet.payNone")), pay, Modifier.weight(1.3f)) { pay = it }
    }
    Select(null, listOf("all" to app.t("tx.allCats")) + categories.map { it.id to app.categoryName(it) }, cat) { cat = it }
    if (app.hasPeople) Select(null, listOf("all" to app.t("pe.all")) + app.personOptions() + ("none" to app.t("pe.none")), who) { who = it }

    val needle = q.trim().lowercase(app.locale)
    val rows = txs.filter { x ->
        YearMonth.from(x.date) == month &&
            (type == "all" || x.income == (type == "income")) &&
            (cat == "all" || x.categoryId == cat) &&
            (pay == "all" || if (pay == "none") x.payment == null else x.payment == pay) &&
            (who == "all" || if (who == "none") x.personId !in known else x.personId == who) &&
            (needle.isEmpty() || needle in x.note.lowercase(app.locale) || needle in app.categoryName(byId[x.categoryId]).lowercase(app.locale))
    }
    if (rows.isEmpty()) Muted(app.t("tx.empty"))
    else Muted(if (rows.size == 1) app.t("tx.count1") else app.t("tx.count", "n" to rows.size))
    for ((date, day) in rows.groupBy { it.date }) Column {
        H3(app.dayLabel(date).replaceFirstChar { it.titlecase(app.locale) })
        for (x in day) TxRow(app, x, byId[x.categoryId]) { onEdit(x) }
    }
}
