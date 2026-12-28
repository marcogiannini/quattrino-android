package com.marcosbox.quattrino.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.marcosbox.quattrino.data.*
import java.time.YearMonth

@Composable
fun Stats(app: AppState, month: YearMonth, toTop: () -> Unit, onMonth: (YearMonth) -> Unit) {
    val book = app.book ?: return
    val rev = app.rev
    val txs = remember(rev) { book.transactions() }
    val categories = remember(rev) { book.categories().associateBy { it.id } }
    var chosen by remember { mutableStateOf("month") }
    val past = remember(rev) { history(txs) }
    // Con un anno solo non c'è niente da confrontare.
    val several = past.years.size > 1
    val period = if (chosen == "all" && !several) "year" else chosen
    val byYear = period == "year" || period == "all"
    var income by remember { mutableStateOf(false) }

    val (from, to) = when (period) {
        "last3" -> month.minusMonths(2) to month
        "last6" -> month.minusMonths(5) to month
        "last12" -> month.minusMonths(11) to month
        "year" -> YearMonth.of(month.year, 1) to YearMonth.of(month.year, 12)
        "all" -> YearMonth.of(past.years.first(), past.firstMonth) to YearMonth.of(past.years.last(), 12)
        else -> month to month
    }
    val a = from.atDay(1)
    val b = to.atEndOfMonth()
    val tot = totals(txs, a, b)

    H1(app.t("st.title"))
    if (period != "all") MonthNav(app, month, onMonth, byYear = period == "year")
    Select(app.t("st.period"), (listOf("month", "last3", "last6", "last12", "year") + if (several) listOf("all") else emptyList()).map { it to app.t("st.p.$it") }, period) { chosen = it }
    Muted(if (from == to) app.monthLabel(from) else "${app.monthLabel(from)} – ${app.monthLabel(to)}")

    Card {
        Line(app.t("common.income"), app.money(tot.income), rightColor = C.accentInk)
        Line(app.t("common.expenses"), app.money(tot.expense))
        Line(app.t("st.diff"), app.money(tot.net))
    }
    if (period == "all") AllYears(app, txs, past) { year ->
        onMonth(YearMonth.of(year, month.monthValue))
        chosen = "year"
        toTop()
    } else Card {
        H2(app.t("st.monthly"))
        // Con un solo mese il confronto mostra comunque gli ultimi sei mesi.
        MonthlyChart(app, if (period == "month") monthlySeries(txs, month.minusMonths(5), month) else monthlySeries(txs, from, to))
    }
    Card {
        H2(app.t("st.byCategory"))
        Segmented(listOf(false to app.t("common.expenses"), true to app.t("common.income")), income) { income = it }
        val rows = byCategory(txs, income, a, b)
        if (rows.isEmpty()) Muted(app.t("st.none"))
        for (r in rows) {
            val c = categories[r.key]
            ShareBar(app, app.categoryName(c), r.cents, r.share, c?.let { Color(android.graphics.Color.parseColor(it.color)) } ?: C.muted) { CategoryIcon(c, 16.dp, C.text) }
        }
    }
    if (app.hasPeople) Card {
        H2(app.t("pe.stats"))
        val people = book.people().associateBy { it.id }
        val rows = byPerson(txs, book.personIds(), income, a, b)
        if (rows.isEmpty()) Muted(app.t("st.none"))
        for (r in rows) ShareBar(app, app.personName(r.key).ifEmpty { app.t("pe.none") }, r.cents, r.share, personColor(people[r.key]) ?: C.muted) { Lucide("users", 16.dp, C.text) }
    }
    Card {
        H2(app.t("st.byPayment"))
        val rows = byPayment(txs, income, a, b)
        if (rows.isEmpty()) Muted(app.t("st.none"))
        for (r in rows) {
            val key = r.key
            ShareBar(app, key?.let(app::paymentName) ?: app.t("st.noPayment"), r.cents, r.share, C.accent) { Lucide(key?.let { PAYMENT_ICON[it] } ?: "ellipsis", 16.dp, C.text) }
        }
    }

    if (byYear) {
        if (several) CompareYears(app, txs, categories, past)
        return
    }

    // Riepilogo del mese e confronto con l'anno prima.
    val previous = month.minusMonths(1)
    val spent = monthTotals(txs, month).expense
    val before = monthTotals(txs, previous).expense
    fun sentence(now: Long, prev: Long) =
        if (prev == 0L) app.t("cmp.noPrevious", "now" to app.money(now))
        else app.t(if (now > prev) "cmp.more" else if (now < prev) "cmp.less" else "cmp.same", "now" to app.money(now), "diff" to app.money(kotlin.math.abs(now - prev)))

    @Composable
    fun changes(rows: List<Change>) {
        for (r in rows) Column {
            Line(app.categoryName(categories[r.categoryId]), (if (r.delta > 0) "+" else "−") + app.money(kotlin.math.abs(r.delta)), rightColor = if (r.delta > 0) C.accentInk else C.text)
            Muted("${app.money(r.previous)} → ${app.money(r.current)}")
        }
    }
    Card {
        H2(app.t("cmp.month", "month" to app.monthLabel(month)))
        Small(sentence(spent, before))
        val grown = compareByCategory(txs, month.atDay(1), month.atEndOfMonth(), previous.atDay(1), previous.atEndOfMonth()).filter { it.delta > 0 }.take(3)
        if (grown.isNotEmpty()) {
            H3(app.t("cmp.grown"))
            changes(grown)
        }
    }
    Card {
        val year = month.year
        val last = YearMonth.of(year - 1, month.monthValue)
        val total = totals(txs, YearMonth.of(year, 1).atDay(1), month.atEndOfMonth()).expense
        val totalPrev = totals(txs, YearMonth.of(year - 1, 1).atDay(1), last.atEndOfMonth()).expense
        H2(app.t("cmp.year", "a" to year - 1, "b" to year))
        Muted(app.t("cmp.yearHelp", "month" to app.monthLabel(month)))
        Small(sentence(total, totalPrev))
        if (totalPrev > 0) changes(compareByCategory(txs, YearMonth.of(year, 1).atDay(1), month.atEndOfMonth(), YearMonth.of(year - 1, 1).atDay(1), last.atEndOfMonth()).take(8))
    }
}

@Composable
private fun ShareBar(app: AppState, name: String, cents: Long, share: Double, color: Color, icon: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            icon()
            Text(name, color = C.text, fontSize = 14.sp, modifier = Modifier.weight(1f))
            Text(app.money(cents), color = C.text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Muted("${Math.round(share * 100)}%")
        }
        Track(maxOf(0.02, share), color, name)
    }
}

class BarPoint(val label: String, val name: String, val totals: Totals)

/** Entrate e uscite per mese. Con molti mesi l'anno non ci sta nelle etichette: il periodo è già scritto sopra. */
@Composable
private fun MonthlyChart(app: AppState, series: List<MonthPoint>) = BarsChart(app, series.map {
    val name = app.monthLabel(it.month, true)
    BarPoint(if (series.size > 6) it.month.month.getDisplayName(java.time.format.TextStyle.SHORT_STANDALONE, app.locale).removeSuffix(".") else name, name, it.totals)
})

/** Entrate e uscite, barre affiancate. */
@Composable
fun BarsChart(app: AppState, series: List<BarPoint>) {
    val p = C
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        for ((color, label) in listOf(p.accent to app.t("common.income"), p.text to app.t("common.expenses"))) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.size(12.dp).background(color))
                Muted(label)
            }
        }
    }
    val max = maxOf(1L, series.maxOfOrNull { maxOf(it.totals.income, it.totals.expense) } ?: 1L)
    val summary = series.joinToString("; ") { app.t("st.chartPoint", "month" to it.name, "inc" to app.money(it.totals.income), "exp" to app.money(it.totals.expense)) }
    Canvas(Modifier.fillMaxWidth().height(180.dp).semantics { contentDescription = summary }) {
        for (f in listOf(0f, 0.5f, 1f)) {
            val y = size.height - f * (size.height - 4.dp.toPx())
            drawLine(p.line, Offset(0f, y), Offset(size.width, y))
        }
        val group = size.width / maxOf(1, series.size)
        val bar = minOf((if (series.size <= 4) 34 else 22).dp.toPx(), group / 2.6f)
        series.forEachIndexed { i, point ->
            val center = group * i + group / 2
            fun draw(value: Long, x: Float, color: Color) {
                val h = value.toFloat() / max * (size.height - 4.dp.toPx())
                drawRoundRect(color, Offset(x, size.height - h), Size(bar, h), CornerRadius(3.dp.toPx()))
            }
            draw(point.totals.income, center - bar - 1, p.accent)
            draw(point.totals.expense, center + 1, p.text)
        }
    }
    Row(Modifier.fillMaxWidth()) {
        val step = (series.size + 11) / 12
        series.chunked(step).forEach { chunk ->
            Text(chunk.first().label, Modifier.weight(chunk.size.toFloat()), color = p.muted, fontSize = 11.sp, textAlign = TextAlign.Center, maxLines = 1, softWrap = false)
        }
    }
}
