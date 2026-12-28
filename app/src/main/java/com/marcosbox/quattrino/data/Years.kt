package com.marcosbox.quattrino.data

import java.time.LocalDate
import java.time.MonthDay
import kotlin.math.abs

/** Statistiche per anno e confronto tra anni, con le stesse regole della web app. */

const val MIN_YEARS = 2
const val MAX_YEARS = 4

/**
 * `years`: anni con almeno un movimento, dal più vecchio. `firstMonth`: primo mese con dati del primo anno;
 * se non è gennaio, quell'anno è incompleto.
 */
data class History(val years: List<Int>, val firstMonth: Int) {
    val partial: Int? get() = years.firstOrNull()?.takeIf { firstMonth > 1 }
}

fun history(txs: List<Tx>) = History(txs.map { it.date.year }.distinct().sorted(), txs.minOfOrNull { it.date }?.monthValue ?: 1)

data class YearRow(
    val year: Int,
    val totals: Totals,
    /** Primo mese con dati, se l'anno è incompleto. */
    val fromMonth: Int?,
    /** Variazione delle uscite sull'anno prima (0,1 = +10%); null se il confronto non ha senso. */
    val change: Double?,
    /** Il confronto si ferma a oggi per entrambi gli anni. */
    val samePeriod: Boolean,
    /** L'anno prima c'è, ma è incompleto. */
    val previousPartial: Boolean,
)

/** Tratto dell'anno, estremi compresi. `in` su un movimento guarda solo giorno e mese. */
data class Span(val from: MonthDay, val to: MonthDay) {
    operator fun contains(d: LocalDate) = MonthDay.from(d).let { it >= from && it <= to }
}

val WHOLE_YEAR = Span(MonthDay.of(1, 1), MonthDay.of(12, 31))

fun yearRows(txs: List<Tx>, h: History, today: LocalDate): List<YearRow> {
    val byYear = txs.groupBy { it.date.year }
    fun sum(year: Int, span: Span) = byYear[year].orEmpty().filter { it.date in span }.let { list -> Totals(list.filter { it.income }.sumOf { it.cents }, list.filter { !it.income }.sumOf { it.cents }) }
    return h.years.map { year ->
        val same = year == today.year
        val span = if (same) WHOLE_YEAR.copy(to = MonthDay.from(today)) else WHOLE_YEAR
        val previousPartial = h.partial == year - 1
        val before = if (!previousPartial && year <= today.year) sum(year - 1, span).expense else 0
        YearRow(year, sum(year, WHOLE_YEAR), h.firstMonth.takeIf { h.partial == year }, if (before > 0) sum(year, span).expense.toDouble() / before - 1 else null, same, previousPartial)
    }
}

/** Gli anni proposti all'inizio, dal più recente: gli ultimi due già cominciati. */
fun defaultYears(h: History, today: LocalDate): List<Int> {
    val started = h.years.filter { it <= today.year }
    return (if (started.size >= MIN_YEARS) started else h.years).takeLast(MIN_YEARS).reversed()
}

/**
 * Lo stesso periodo per gli anni scelti (dal più recente): fino a oggi se c'è l'anno in corso, e dal primo mese
 * con dati se uno dei due anni di cui si calcola la differenza è incompleto. null se bastano gli anni interi.
 */
fun commonSpan(h: History, years: List<Int>, today: LocalDate): Span? {
    val from = if (h.partial != null && h.partial in years.take(2)) MonthDay.of(h.firstMonth, 1) else WHOLE_YEAR.from
    val to = if (today.year in years) MonthDay.from(today) else WHOLE_YEAR.to
    return Span(from, to).takeIf { from <= to && it != WHOLE_YEAR }
}

/** Un importo per anno, nell'ordine degli anni scelti. */
data class YearsCategory(val categoryId: String, val cents: List<Long>)

/** `months`: per ogni anno i 12 mesi, null dove non ci sono dati da mostrare. */
data class YearsComparison(val totals: List<Long>, val months: List<List<Long?>>, val categories: List<YearsCategory>)

/** Confronta gli anni scelti (dal più recente). `categoryId` limita totali e mesi a una categoria. */
fun compareYears(txs: List<Tx>, h: History, years: List<Int>, income: Boolean, categoryId: String?, span: Span, today: LocalDate): YearsComparison {
    val chosen = txs.filter { it.income == income && it.date.year in years && it.date in span }
    val sums = years.map { LongArray(12) }
    val categories = LinkedHashMap<String, LongArray>()
    for (t in chosen) {
        val i = years.indexOf(t.date.year)
        categories.getOrPut(t.categoryId) { LongArray(years.size) }[i] += t.cents
        if (categoryId == null || t.categoryId == categoryId) sums[i][t.date.monthValue - 1] += t.cents
    }
    return YearsComparison(
        sums.map { it.sum() },
        sums.mapIndexed { i, months ->
            months.mapIndexed { m, v ->
                val month = m + 1
                val outside = month < span.from.monthValue || month > span.to.monthValue
                val before = years[i] == h.partial && month < h.firstMonth
                val future = v == 0L && (years[i] > today.year || years[i] == today.year && month > today.monthValue)
                if (outside || before || future) null else v
            }
        },
        categories.map { YearsCategory(it.key, it.value.toList()) }
            .sortedWith(compareByDescending<YearsCategory> { abs(it.cents[0] - (it.cents.getOrNull(1) ?: 0)) }.thenByDescending { it.cents[0] }.thenBy { it.categoryId }),
    )
}
