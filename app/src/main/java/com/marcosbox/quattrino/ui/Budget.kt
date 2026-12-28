package com.marcosbox.quattrino.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.marcosbox.quattrino.data.*
import java.time.LocalDate
import java.time.YearMonth

private const val TOTAL = "__total"

@Composable
fun Budgets(app: AppState, month: YearMonth, onMonth: (YearMonth) -> Unit) {
    val book = app.book ?: return
    val rev = app.rev
    val categories = remember(rev) { book.categories() }
    val byId = categories.associateBy { it.id }
    val budgets = remember(rev) { book.budgets() }
    val statuses = remember(rev, month) { budgetStatuses(budgets, book.transactions(), month).sortedByDescending { it.ratio } }
    var target by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    // L'importo nel campo l'ha proposto l'app, non l'utente.
    var proposed by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    fun choose(value: String) {
        target = value
        // Quello che l'utente ha già scritto non si tocca.
        if (value.isEmpty() || amount.isNotEmpty() && !proposed) return
        val id = value.takeIf { it != TOTAL }
        val current = budgets.firstOrNull { it.categoryId == id }?.cents
        val average = if (current == null) averageSpend(book.transactions(), id, LocalDate.now()) else null
        amount = (current ?: average)?.let { centsToInput(it) } ?: ""
        proposed = average != null
    }

    H1(app.t("bu.title"))
    MonthNav(app, month, onMonth)
    Muted(app.t("bu.note"))
    if (statuses.isEmpty()) Muted(app.t("bu.empty"))
    for (s in statuses) Card {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (s.budget.categoryId == null) Lucide("receipt-euro", 16.dp, C.text) else CategoryIcon(byId[s.budget.categoryId], 16.dp, C.text)
            Text(budgetName(app, byId, s.budget.categoryId), color = C.text, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Badge(app, s.state)
        }
        Track(s.ratio, if (s.state == "ok") C.text else C.accent, app.t("bu.usedAria", "pct" to Math.round(s.ratio * 100)))
        BudgetFoot(app, s)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Btn(app.t("common.edit"), small = true) {
                target = s.budget.categoryId ?: TOTAL
                amount = centsToInput(s.budget.cents)
                proposed = false
            }
            Btn(app.t("common.remove"), small = true, danger = true) { app.edit { it.removeBudget(s.budget.categoryId) } }
        }
    }
    Card {
        H2(app.t("bu.setTitle"))
        val taken = budgets.map { it.categoryId ?: TOTAL }.toSet()
        val options = listOf("" to app.t("bu.choose")) +
            (listOf(TOTAL to app.t("bu.total")) + categories.filter { !it.archived && it.kind != "income" }.map { it.id to app.categoryName(it) })
                .map { (id, name) -> id to if (id in taken) name + app.t("bu.taken") else name }
        Select(app.t("tx.category"), options, target) { choose(it) }
        Field(app.t("bu.limit", "currency" to app.currency), amount, { amount = it; proposed = false }, number = true, placeholder = "0,00", max = 16)
        if (proposed) Muted(app.t("bu.average"))
        ErrorText(error)
        Btn(app.t("bu.saveBtn"), primary = true, enabled = target.isNotEmpty()) {
            val cents = parseCents(amount)
            if (cents == null) {
                error = app.t("bu.amountInvalid")
            } else {
                error = app.edit { it.setBudget(if (target == TOTAL) null else target, cents) } ?: ""
                if (error.isEmpty()) {
                    amount = ""
                    proposed = false
                }
            }
        }
    }
    Goals(app)
}

@Composable
private fun Goals(app: AppState) {
    val book = app.book ?: return
    val goals = remember(app.rev) { book.goals() }
    var open by remember { mutableStateOf<Pair<Boolean, Goal?>>(false to null) }
    Card {
        H2(app.t("go.title"))
        if (goals.isEmpty()) Muted(app.t("go.empty"))
        for (g in goals) {
            val s = goalStatus(g, LocalDate.now())
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(g.name, color = C.text, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Btn(app.t("common.edit"), small = true) { open = true to g }
            }
            Track(s.ratio, C.accent, g.name)
            Muted(app.t("go.status", "saved" to app.money(g.savedCents), "target" to app.money(g.targetCents)))
            val monthly = s.monthly
            val line = if (s.missing == 0L) app.t("go.done")
            else if (s.overdue) app.t("go.overdue", "amount" to app.money(s.missing))
            else if (monthly != null) app.t("go.monthly", "amount" to app.money(monthly), "date" to app.dateLabel(g.due!!))
            else ""
            if (line.isNotEmpty()) Small(line)
        }
        Btn(app.t("go.add"), primary = true) { open = true to null }
    }
    if (open.first) GoalSheet(app, open.second) { open = false to null }
}

@Composable
private fun GoalSheet(app: AppState, goal: Goal?, onClose: () -> Unit) {
    var name by remember { mutableStateOf(goal?.name ?: "") }
    var target by remember { mutableStateOf(goal?.let { centsToInput(it.targetCents) } ?: "") }
    var saved by remember { mutableStateOf(goal?.takeIf { it.savedCents > 0 }?.let { centsToInput(it.savedCents) } ?: "") }
    var due by remember { mutableStateOf(goal?.due) }
    var error by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf(false) }
    Sheet(app.t(if (goal != null) "go.edit" else "go.add"), onClose) {
        Field(app.t("go.name"), name, { name = it }, max = 40)
        Field(app.t("go.target", "currency" to app.currency), target, { target = it }, number = true, placeholder = "0,00", max = 16)
        Field(app.t("go.saved", "currency" to app.currency), saved, { saved = it }, number = true, placeholder = "0,00", max = 16)
        DateField(app, app.t("go.due"), due, clearable = true) { due = it }
        ErrorText(error)
        FormButtons(app, onClose, if (goal != null) ({ confirm = true }) else null) {
            val t = parseCents(target)
            val s = parseBalance(saved)?.takeIf { it >= 0 }
            if (t == null || s == null) {
                error = app.t("sheet.amountInvalid")
            } else {
                val problem = app.edit { it.saveGoal(goal?.id, name, t, s, due) }
                if (problem == null) onClose() else error = problem
            }
        }
    }
    if (confirm) Confirm(app, app.t("go.delete"), { confirm = false }) {
        app.edit { it.deleteGoal(goal!!.id) }
        onClose()
    }
}

/** Elimina (se c'è) a sinistra, Annulla e Salva a destra. */
@Composable
fun FormButtons(app: AppState, onCancel: () -> Unit, onDelete: (() -> Unit)? = null, onSave: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (onDelete != null) Btn(app.t("common.delete"), danger = true, onClick = onDelete)
        Spacer(Modifier.weight(1f))
        Btn(app.t("common.cancel"), onClick = onCancel)
        Btn(app.t("common.save"), primary = true, onClick = onSave)
    }
}
