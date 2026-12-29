package com.marcosbox.quattrino.data

import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/** Calcoli puri, con le stesse regole della web app. */

data class Totals(val income: Long, val expense: Long) {
    val net get() = income - expense
}

fun totals(txs: List<Tx>, from: LocalDate, to: LocalDate): Totals {
    var i = 0L
    var e = 0L
    for (t in txs) {
        if (t.date < from || t.date > to) continue
        if (t.income) i += t.cents else e += t.cents
    }
    return Totals(i, e)
}

fun monthTotals(txs: List<Tx>, month: YearMonth) = totals(txs, month.atDay(1), month.atEndOfMonth())

data class Share<K>(val key: K, val cents: Long, val share: Double)

private fun <K> group(txs: List<Tx>, income: Boolean, from: LocalDate, to: LocalDate, key: (Tx) -> K): List<Share<K>> {
    val acc = LinkedHashMap<K, Long>()
    var total = 0L
    for (t in txs) {
        if (t.income != income || t.date < from || t.date > to) continue
        acc[key(t)] = (acc[key(t)] ?: 0L) + t.cents
        total += t.cents
    }
    return acc.entries.map { Share(it.key, it.value, if (total == 0L) 0.0 else it.value.toDouble() / total) }
        .sortedWith(compareByDescending<Share<K>> { it.cents }.thenBy { it.key.toString() })
}

fun byCategory(txs: List<Tx>, income: Boolean, from: LocalDate, to: LocalDate) = group(txs, income, from, to) { it.categoryId }
fun byPayment(txs: List<Tx>, income: Boolean, from: LocalDate, to: LocalDate) = group(txs, income, from, to) { it.payment }

/** `known` = persone esistenti: le altre contano come "senza persona" (chiave nulla). */
fun byPerson(txs: List<Tx>, known: Set<String>, income: Boolean, from: LocalDate, to: LocalDate) =
    group(txs, income, from, to) { t -> t.personId?.takeIf { it in known } }

data class MonthPoint(val month: YearMonth, val totals: Totals)

fun monthlySeries(txs: List<Tx>, from: YearMonth, to: YearMonth): List<MonthPoint> {
    val out = mutableListOf<MonthPoint>()
    var m = from
    while (m <= to && out.size < 600) {
        out += MonthPoint(m, monthTotals(txs, m))
        m = m.plusMonths(1)
    }
    return out
}

data class BudgetStatus(val budget: Budget, val spent: Long) {
    val remaining get() = budget.cents - spent
    val ratio get() = spent.toDouble() / budget.cents
    /** "ok", "warning" dall'80% al 100% compreso, "over" oltre. */
    val state get() = if (ratio > 1) "over" else if (ratio >= 0.8) "warning" else "ok"
}

fun budgetStatuses(budgets: List<Budget>, txs: List<Tx>, month: YearMonth): List<BudgetStatus> {
    val mine = txs.filter { !it.income && YearMonth.from(it.date) == month }
    return budgets.map { b -> BudgetStatus(b, mine.filter { b.categoryId == null || it.categoryId == b.categoryId }.sumOf { it.cents }) }
}

data class Frequent(val categoryId: String, val cents: Long, val note: String, val payment: String?, val accountId: String?, val count: Int)

/** Spese identiche ripetute almeno tre volte negli ultimi 120 giorni. */
fun frequentExpenses(txs: List<Tx>, today: LocalDate): List<Frequent> {
    val since = today.minusDays(120)
    return txs.filter { !it.income && it.recurringId == null && it.date >= since && it.date <= today }
        .groupBy { listOf(it.categoryId, it.cents, it.note, it.payment, it.accountId) }
        .values.filter { it.size >= 3 }
        .map { val t = it.first(); Frequent(t.categoryId, t.cents, t.note, t.payment, t.accountId, it.size) }
        .sortedWith(compareByDescending<Frequent> { it.count }.thenByDescending { it.cents })
}

data class Change(val categoryId: String, val current: Long, val previous: Long) {
    val delta get() = current - previous
}

fun compareByCategory(txs: List<Tx>, from: LocalDate, to: LocalDate, prevFrom: LocalDate, prevTo: LocalDate): List<Change> {
    val now = byCategory(txs, false, from, to).associate { it.key to it.cents }
    val before = byCategory(txs, false, prevFrom, prevTo).associate { it.key to it.cents }
    return (now.keys + before.keys).map { Change(it, now[it] ?: 0, before[it] ?: 0) }
        .sortedWith(compareByDescending<Change> { kotlin.math.abs(it.delta) }.thenBy { it.categoryId })
}

fun accountBalance(account: Account, txs: List<Tx>, transfers: List<Transfer>, today: LocalDate): Long {
    fun counts(d: LocalDate) = d >= account.since && d <= today
    var total = account.openingCents
    for (t in txs) if (t.accountId == account.id && counts(t.date)) total += if (t.income) t.cents else -t.cents
    for (x in transfers) {
        if (!counts(x.date)) continue
        if (x.toId == account.id) total += x.cents
        if (x.fromId == account.id) total -= x.cents
    }
    return total
}

/** Date di una ricorrenza fino a `upTo` e alla scadenza. Il giorno 31 si adatta ai mesi corti. */
fun occurrences(frequency: String, start: LocalDate, end: LocalDate?, upTo: LocalDate): List<LocalDate> {
    val last = if (end != null && end < upTo) end else upTo
    val out = mutableListOf<LocalDate>()
    var k = 0L
    while (out.size < 1000) {
        val d = when (frequency) {
            "weekly" -> start.plusWeeks(k)
            "monthly" -> start.plusMonths(k)
            else -> start.plusYears(k)
        }
        if (d > last) break
        out += d
        k++
    }
    return out
}

fun nextOccurrence(r: Rule, after: LocalDate): LocalDate? =
    occurrences(r.frequency, r.start, r.end, after.plusDays(800)).firstOrNull { it > after }

data class Upcoming(val rule: Rule, val date: LocalDate)

/** Scadenze dei prossimi 30 giorni (oggi escluso). `known` sono gli id di tutti i movimenti, anche eliminati. */
fun upcoming(rules: List<Rule>, known: Set<String>, today: LocalDate): List<Upcoming> {
    val until = today.plusDays(30)
    return rules.flatMap { r -> occurrences(r.frequency, r.start, r.end, until).filter { it > today && "${r.id}-$it" !in known }.map { Upcoming(r, it) } }
        .sortedWith(compareBy({ it.date }, { it.rule.id }))
}

data class GoalStatus(val ratio: Double, val missing: Long, val monthly: Long?, val overdue: Boolean)

fun goalStatus(g: Goal, today: LocalDate): GoalStatus {
    val missing = maxOf(0, g.targetCents - g.savedCents)
    val ratio = g.savedCents.toDouble() / g.targetCents
    if (missing == 0L || g.due == null) return GoalStatus(ratio, missing, null, false)
    if (g.due < today) return GoalStatus(ratio, missing, null, true)
    val months = ChronoUnit.MONTHS.between(YearMonth.from(today), YearMonth.from(g.due)) + 1
    return GoalStatus(ratio, missing, (missing + months - 1) / months, false)
}

/**
 * Spesa media degli ultimi tre mesi interi (o di quelli con dati, se sono meno), arrotondata all'unità superiore.
 * `categoryId` nullo = tutte le uscite. null se non c'è niente da proporre.
 */
fun averageSpend(txs: List<Tx>, categoryId: String?, today: LocalDate): Long? {
    val first = YearMonth.from(txs.minOfOrNull { it.date } ?: return null)
    val current = YearMonth.from(today)
    val months = (1L..3L).map { current.minusMonths(it) }.filter { it >= first }
    val sum = txs.filter { !it.income && (categoryId == null || it.categoryId == categoryId) && YearMonth.from(it.date) in months }.sumOf { it.cents }
    if (sum == 0L) return null
    val unit = 100L * months.size
    return (sum + unit - 1) / unit * 100
}

/** Una riga dell'elenco dei movimenti: una spesa/entrata oppure un trasferimento tra conti, che non entra nei totali. */
class Movement(val tx: Tx?, val transfer: Transfer?) {
    val date: LocalDate = tx?.date ?: transfer!!.date
    internal val at: String = tx?.createdAt ?: transfer!!.updatedAt
}

/** Dal più recente. Nello stesso giorno conta quando sono stati inseriti (per un trasferimento, l'ultima modifica). */
fun movements(txs: List<Tx>, transfers: List<Transfer>): List<Movement> =
    (txs.map { Movement(it, null) } + transfers.map { Movement(null, it) })
        .sortedWith(compareByDescending<Movement> { it.date }.thenByDescending { it.at })
