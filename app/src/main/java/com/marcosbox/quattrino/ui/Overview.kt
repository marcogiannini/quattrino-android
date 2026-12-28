package com.marcosbox.quattrino.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.marcosbox.quattrino.data.*
import java.time.LocalDate
import java.time.YearMonth

private const val DAY = 86_400_000L

@Composable
fun Overview(
    app: AppState,
    month: YearMonth,
    onMonth: (YearMonth) -> Unit,
    onEdit: (Tx) -> Unit,
    openBudget: () -> Unit,
    openTransactions: () -> Unit,
    openSettings: (String) -> Unit,
    openBill: () -> Unit,
    onNew: () -> Unit,
) {
    val book = app.book ?: return
    val rev = app.rev
    val today = LocalDate.now()
    val txs = remember(rev) { book.transactions() }
    val categories = remember(rev) { book.categories().associateBy { it.id } }
    val tot = monthTotals(txs, month)

    MonthNav(app, month, onMonth)
    Column {
        Muted(app.t("ov.balance"))
        BigAmount(app.money(tot.net))
    }

    Btn(app.t("bill.open"), small = true, onClick = openBill)
    Guide(app, txs.size, onNew, { openSettings("accounts") }, openBudget)

    var snoozed by remember { mutableStateOf(false) }
    val now = System.currentTimeMillis()
    val prefs = app.storage.prefs
    if (!snoozed && txs.size >= 20 && now - prefs.getLong("backupAt", 0) > 30 * DAY && now >= prefs.getLong("backupSnooze", 0)) {
        Column(Modifier.fillMaxWidth().border(2.dp, C.accent, RoundedCornerShape(16.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Small(app.t("ov.backupDue"))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Btn(app.t("ov.backupGo"), primary = true, small = true) { openSettings("backup") }
                Btn(app.t("ov.later"), small = true) {
                    prefs.edit().putLong("backupSnooze", now + 7 * DAY).apply()
                    snoozed = true
                }
            }
        }
    }

    val quick = remember(rev) { frequentExpenses(txs, today).filter { categories[it.categoryId]?.archived == false }.take(4) }
    if (quick.isNotEmpty()) {
        H2(app.t("ov.quick"))
        for (row in quick.chunked(2)) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (f in row) {
                val label = f.note.ifEmpty { app.categoryName(categories[f.categoryId]) }
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).border(1.dp, C.lineStrong, RoundedCornerShape(12.dp)).clickable {
                        var id = ""
                        val error = app.edit { b ->
                            id = b.save(null, TxInput(false, f.cents, f.categoryId, today, f.note, f.payment, f.accountId?.takeIf { a -> b.accounts().any { it.id == a } }, personId = app.me))
                        }
                        app.toast = if (error != null) Toast(error, null) else Toast(app.t("app.added")) { app.edit { it.delete(id) } }
                    }.padding(12.dp),
                ) {
                    Text(label, color = C.text, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 14.sp)
                    Text(app.money(f.cents), color = C.text, fontWeight = FontWeight.ExtraBold)
                }
            }
            if (row.size == 1) Spacer(Modifier.weight(1f))
        }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(Modifier.weight(1f)) { Muted(app.t("common.income")); Text("+" + app.money(tot.income), color = C.text, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp) }
        Column(Modifier.weight(1f)) { Muted(app.t("common.expenses")); Text("−" + app.money(tot.expense), color = C.text, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp) }
    }

    val accounts = remember(rev) { val transfers = book.transfers(); book.accounts().map { it to accountBalance(it, txs, transfers, today) } }
    if (accounts.isNotEmpty()) {
        H2(app.t("ac.title"))
        for ((a, balance) in accounts) Line(a.name, app.money(balance))
        Btn(app.t("ac.manage")) { openSettings("accounts") }
    }

    val soon = remember(rev) { upcoming(book.rules().filter { it.categoryId in categories }, book.knownIds(), today) }
    if (soon.isNotEmpty()) {
        H2(app.t("up.title"))
        for (u in soon.take(5)) Line(
            "${u.rule.note.ifEmpty { app.categoryName(categories[u.rule.categoryId]) }} · ${app.dateLabel(u.date)}",
            (if (u.rule.income) "+" else "−") + app.money(u.rule.cents),
        )
        if (soon.size > 5) Muted(app.t("up.more", "n" to soon.size - 5))
        val due = soon.filter { !it.rule.income }.sumOf { it.rule.cents }
        // Con i conti si parte dal saldo reale; altrimenti dal saldo del mese in corso.
        val base = if (accounts.isNotEmpty()) accounts.sumOf { it.second } else totals(txs, YearMonth.from(today).atDay(1), today).net
        Small(app.t(if (accounts.isNotEmpty()) "up.availableAccounts" else "up.availableMonth", "amount" to app.money(base - due), "due" to app.money(due)))
    }

    val goals = remember(rev) { book.goals().take(3) }
    if (goals.isNotEmpty()) {
        H2(app.t("go.title"))
        for (g in goals) {
            val s = goalStatus(g, today)
            Line(g.name, "${(s.ratio * 100).toInt()}%")
            Track(s.ratio, C.accent, g.name)
        }
        Btn(app.t("ov.manage"), onClick = openBudget)
    }

    val all = remember(rev, month) { budgetStatuses(book.budgets(), txs, month) }
    val sorted = all.sortedByDescending { it.ratio }
    val main = all.firstOrNull { it.budget.categoryId == null } ?: sorted.firstOrNull()
    if (main != null) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Line(budgetName(app, categories, main.budget.categoryId), "${Math.round(main.ratio * 100)}%", rightColor = if (main.state == "ok") C.text else C.accentInk)
            Meter(main, 44.dp, app.t("bu.usedAria", "pct" to Math.round(main.ratio * 100)))
            BudgetFoot(app, main)
        }
        for (s in sorted.filter { it !== main }.take(3)) Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(budgetName(app, categories, s.budget.categoryId), color = C.text, fontSize = 14.sp, modifier = Modifier.weight(1f))
                Badge(app, s.state)
            }
            Meter(s, 8.dp, app.t("bu.usedAria", "pct" to Math.round(s.ratio * 100)))
            BudgetFoot(app, s)
        }
    } else {
        Muted(app.t("ov.noBudget"))
    }
    Btn(app.t("ov.manage"), onClick = openBudget)

    Row(verticalAlignment = Alignment.CenterVertically) {
        H2(app.t("ov.recent"), Modifier.weight(1f))
        Btn(app.t("ov.seeAll"), small = true, onClick = openTransactions)
    }
    val recent = txs.filter { YearMonth.from(it.date) == month }.take(7)
    if (recent.isEmpty()) Muted(app.t("ov.empty"))
    else Column { for (x in recent) TxRow(app, x, categories[x.categoryId]) { onEdit(x) } }
}

/** I primi passi, finché non sono fatti tutti o l'utente non li nasconde. Chi ha già registrato un po' di movimenti sa come funziona. */
@Composable
private fun Guide(app: AppState, count: Int, onNew: () -> Unit, onAccount: () -> Unit, onBudget: () -> Unit) {
    val book = app.book ?: return
    var off by remember { mutableStateOf(app.storage.prefs.getBoolean("guideHidden", false)) }
    val steps = remember(app.rev) { listOf("gd.tx" to (count > 0), "gd.account" to book.accounts().isNotEmpty(), "gd.budget" to book.budgets().isNotEmpty()) }
    if (off || count >= 20 || steps.all { it.second }) return
    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            H2(app.t("gd.title"), Modifier.weight(1f))
            Btn(app.t("gd.hide"), small = true) {
                off = true
                app.storage.prefs.edit().putBoolean("guideHidden", true).apply()
            }
        }
        steps.forEachIndexed { i, (key, done) ->
            Row(
                Modifier.fillMaxWidth().clickable(enabled = !done) { listOf(onNew, onAccount, onBudget)[i]() }.heightIn(min = 44.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(Modifier.size(28.dp).border(1.dp, C.lineStrong, RoundedCornerShape(50)), contentAlignment = Alignment.Center) {
                    if (done) Lucide("check", 16.dp, C.muted, app.t("gd.done")) else Text("${i + 1}", color = C.text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
                Text(app.t(key), Modifier.weight(1f), color = if (done) C.muted else C.text)
                if (!done) Lucide("chevron-right", 20.dp, C.muted)
            }
        }
    }
}

/** Il saldo, grande e condensato: i decimali più piccoli. */
@Composable
internal fun BigAmount(text: String) {
    val cut = maxOf(text.lastIndexOf(','), text.lastIndexOf('.')).takeIf { it > 0 && it + 2 < text.length && text[it + 1].isDigit() && text[it + 2].isDigit() } ?: text.length
    val main = text.take(cut)
    val rest = text.drop(cut)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val size = (maxWidth.value / (main.length * 0.50f + rest.length * 0.24f + 0.4f)).coerceIn(40f, 112f)
        Row(verticalAlignment = Alignment.Bottom) {
            Text(main, fontFamily = BigFont, fontWeight = FontWeight.ExtraBold, fontSize = size.sp, lineHeight = size.sp, color = C.text, maxLines = 1, softWrap = false, modifier = Modifier.alignByBaseline())
            Text(rest, fontFamily = BigFont, fontWeight = FontWeight.ExtraBold, fontSize = (size * 0.45f).sp, color = C.muted, maxLines = 1, softWrap = false, modifier = Modifier.alignByBaseline())
        }
    }
}

fun budgetName(app: AppState, categories: Map<String, Category>, id: String?): String =
    if (id == null) app.t("bu.total") else app.categoryName(categories[id])

@Composable
fun BudgetFoot(app: AppState, s: BudgetStatus) = Row(Modifier.fillMaxWidth()) {
    Muted(app.t("bu.spentOf", "spent" to app.money(s.spent), "limit" to app.money(s.budget.cents)), Modifier.weight(1f))
    Muted(if (s.remaining >= 0) app.t("bu.left", "amount" to app.money(s.remaining)) else app.t("bu.exceeded", "amount" to app.money(-s.remaining)))
}
