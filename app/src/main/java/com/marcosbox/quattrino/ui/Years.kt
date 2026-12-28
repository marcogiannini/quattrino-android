package com.marcosbox.quattrino.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.marcosbox.quattrino.data.*
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.Month
import java.time.MonthDay
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import kotlin.math.abs

private const val SHOWN = 8

private fun signed(n: Long, text: String) = if (n > 0) "+$text" else if (n < 0) "−$text" else text
private fun percent(x: Double) = Math.round(x * 100).let { signed(it, "${abs(it)}%") }
private fun AppState.monthName(m: Int, style: TextStyle = TextStyle.FULL_STANDALONE): String = Month.of(m).getDisplayName(style, locale)
private fun AppState.dayMonth(d: MonthDay): String = d.atYear(2024).format(DateTimeFormatter.ofPattern("d MMM", locale))

/** Grafico ed elenco di tutti gli anni. */
@Composable
fun AllYears(app: AppState, txs: List<Tx>, history: History, onOpen: (Int) -> Unit) {
    val today = LocalDate.now()
    val rows = remember(txs, today) { yearRows(txs, history, today) }
    Card {
        H2(app.t("st.yearly"))
        BarsChart(app, rows.map { BarPoint("${it.year}", "${it.year}", it.totals) })
    }
    Card {
        H2(app.t("st.yearList"))
        rows.reversed().forEachIndexed { i, r ->
            if (i > 0) Divider1()
            Row(Modifier.fillMaxWidth().clickable { onOpen(r.year) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("${r.year}", color = C.text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Small("${app.t("common.income")} ${app.money(r.totals.income)}")
                    Small("${app.t("common.expenses")} ${app.money(r.totals.expense)}")
                    r.change?.let { Muted(app.t(if (r.samePeriod) "st.y.changeSame" else "st.y.change", "pct" to percent(it), "year" to r.year - 1)) }
                    if (r.previousPartial) Muted(app.t("st.y.noCompare", "year" to r.year - 1))
                    r.fromMonth?.let { Muted(app.t("st.y.from", "month" to app.monthName(it))) }
                }
                Text(signed(r.totals.net, app.money(abs(r.totals.net))), color = C.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Lucide("chevron-right", 20.dp, C.muted)
            }
        }
    }
}

/** Un importo per anno, con la differenza tra i due più recenti. */
@Composable
private fun YearValues(app: AppState, name: String, years: List<Int>, cents: List<Long?>, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        val (a, b) = cents
        val diff = if (a != null && b != null) signed(a - b, app.money(abs(a - b))) + if (b > 0) " (${percent((a - b).toDouble() / b)})" else "" else ""
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(name, Modifier.weight(1f), color = C.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text(diff, color = C.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
        // Con quattro anni gli importi non stanno su una riga: due per riga.
        for (line in years.indices.chunked(if (years.size == 4) 2 else years.size)) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (i in line) Column(Modifier.weight(1f)) {
                Text("${years[i]}", color = C.muted, fontSize = 13.sp)
                Small(cents[i]?.let(app::money) ?: "—")
            }
        }
    }
}

/** Confronto tra due, tre o quattro anni, mese per mese e per categoria. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun CompareYears(app: AppState, txs: List<Tx>, categories: Map<String, Category>, history: History) {
    val today = LocalDate.now()
    val scope = rememberCoroutineScope()
    val top = remember { BringIntoViewRequester() }
    var picked by remember { mutableStateOf<List<Int>>(emptyList()) }
    var income by remember { mutableStateOf(false) }
    var wanted by remember { mutableStateOf("") }
    var same by remember { mutableStateOf(true) }
    var all by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf(false) }

    val years = picked.filter { it in history.years }.takeIf { it.size >= MIN_YEARS } ?: defaultYears(history, today)
    val common = commonSpan(history, years, today)
    val span = common?.takeIf { same } ?: WHOLE_YEAR
    // La categoria scelta può sparire cambiando anni o periodo: in quel caso si torna al totale.
    val (data, category) = remember(txs, years, income, wanted, span, today) {
        val whole = compareYears(txs, history, years, income, null, span, today)
        if (whole.categories.any { it.categoryId == wanted }) compareYears(txs, history, years, income, wanted, span, today) to wanted else whole to ""
    }
    fun nameOf(id: String) = app.categoryName(categories[id])
    val diffText = app.t("cy.diff", "a" to years[0], "b" to years[1])

    Box(Modifier.bringIntoViewRequester(top)) {
        Card {
            H2(app.t("cy.title"))
            val perRow = if (history.years.size == 4) 2 else 3
            for (line in history.years.reversed().chunked(perRow)) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (y in line) {
                    val on = y in years
                    val enabled = if (on) years.size > MIN_YEARS else years.size < MAX_YEARS
                    val shape = RoundedCornerShape(12.dp)
                    Box(
                        Modifier.weight(1f).height(48.dp).alpha(if (on || enabled) 1f else 0.5f).clip(shape).background(if (on) C.text else Color.Transparent)
                            .border(1.dp, if (on) C.text else C.lineStrong, shape).semantics { selected = on }
                            .clickable(enabled = enabled) { picked = (if (on) years - y else years + y).sortedDescending() },
                        contentAlignment = Alignment.Center,
                    ) { Text(if (on) "✓ $y" else "$y", color = if (on) C.bg else C.muted, fontSize = 15.sp, fontWeight = FontWeight.Bold) }
                }
                if (history.years.size > perRow) repeat(perRow - line.size) { Spacer(Modifier.weight(1f)) }
            }
            if (history.years.size > MIN_YEARS) Muted(app.t("cy.pick"))
            Segmented(listOf(false to app.t("common.expenses"), true to app.t("common.income")), income) { income = it }
            Select(app.t("cy.category"), listOf("" to app.t("cy.all")) + data.categories.map { it.categoryId to nameOf(it.categoryId) }.sortedBy { it.second.lowercase() }, category) { wanted = it }
            if (common != null) Row(Modifier.clickable { same = !same }, verticalAlignment = Alignment.CenterVertically) {
                Checkbox(same, { same = it })
                Small(app.t("cy.same", "from" to app.dayMonth(common.from), "to" to app.dayMonth(common.to)))
            }
            if (data.categories.isEmpty()) Muted(app.t("st.none"))
            else {
                YearLines(app, years, data.months)
                YearValues(app, if (category.isEmpty()) app.t(if (income) "cy.totalIncome" else "cy.totalExpense") else nameOf(category), years, data.totals)
                val partial = history.partial?.takeIf { it in years && span.from == WHOLE_YEAR.from }
                Muted(diffText + if (partial == null) "" else " " + app.t("cy.partial", "year" to partial, "month" to app.monthName(history.firstMonth)))
            }
        }
    }
    if (category.isEmpty() && data.categories.isNotEmpty()) Card {
        H2(app.t("cy.changed"))
        Muted("$diffText ${app.t("cy.changedHelp")}")
        (if (all) data.categories else data.categories.take(SHOWN)).forEachIndexed { i, c ->
            if (i > 0) Divider1()
            YearValues(app, nameOf(c.categoryId), years, c.cents, Modifier.clickable {
                wanted = c.categoryId
                scope.launch { top.bringIntoView() }
            }.padding(vertical = 4.dp))
        }
        if (!all && data.categories.size > SHOWN) Btn(app.t("cy.more", "n" to data.categories.size)) { all = true }
    }
    if (data.categories.isNotEmpty()) Card {
        Row(Modifier.fillMaxWidth().clickable { open = !open }.heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
            H2(app.t("cy.months"), Modifier.weight(1f))
            Text(if (open) "−" else "+", color = C.accentInk, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        }
        if (open) (0 until 12).filter { m -> data.months.any { it[m] != null } }.forEachIndexed { i, m ->
            if (i > 0) Divider1()
            YearValues(app, app.monthName(m + 1).replaceFirstChar { it.titlecase(app.locale) }, years, data.months.map { it[m] })
        }
    }
}

/** Dal più recente. Il tratteggio distingue gli anni anche senza i colori. */
private fun DrawScope.yearStroke(i: Int, scale: Float = 1f): Stroke {
    val w = (if (i == 0) 3.dp else 2.dp).toPx() * scale
    val dash = when (i) { 2 -> floatArrayOf(6.dp.toPx(), 5.dp.toPx()); 3 -> floatArrayOf(0.5.dp.toPx(), 5.dp.toPx()); else -> null }
    return Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = dash?.let { PathEffect.dashPathEffect(it) })
}

/** I 12 mesi di più anni, una linea per anno. */
@Composable
private fun YearLines(app: AppState, years: List<Int>, months: List<List<Long?>>) {
    val p = C
    val colors = listOf(p.accent, p.text, p.muted, p.muted)
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        years.forEachIndexed { i, y ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Canvas(Modifier.size(22.dp, 10.dp)) {
                    val line = Path().apply { moveTo(2.dp.toPx(), size.height / 2); lineTo(size.width - 2.dp.toPx(), size.height / 2) }
                    drawPath(line, colors[i], style = yearStroke(i, 1.3f))
                }
                Text("$y", color = p.muted, fontSize = 13.sp, maxLines = 1)
            }
        }
    }
    val max = maxOf(1L, months.flatten().maxOfOrNull { it ?: 0L } ?: 1L)
    val summary = years.mapIndexed { i, y -> "$y: " + months[i].mapIndexedNotNull { m, v -> v?.let { "${app.monthName(m + 1)} ${app.money(it)}" } }.joinToString() }.joinToString("; ")
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(app.money(max), color = p.muted, fontSize = 11.sp)
        Canvas(Modifier.fillMaxWidth().height(170.dp).semantics { contentDescription = summary }) {
            val edge = 5.dp.toPx()
            fun y(v: Float) = size.height - edge - v * (size.height - 2 * edge)
            for (f in listOf(0f, 0.5f, 1f)) drawLine(p.line, Offset(0f, y(f)), Offset(size.width, y(f)))
            // Prima gli anni vecchi, così il più recente resta sopra.
            for (i in years.indices.reversed()) {
                val points = months[i].mapIndexedNotNull { m, v -> v?.let { Offset(size.width / 12 * (m + 0.5f), y(it.toFloat() / max)) } }
                val path = Path().apply { points.forEachIndexed { n, o -> if (n == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y) } }
                drawPath(path, colors[i], style = yearStroke(i))
                for (o in points) drawCircle(colors[i], 3.dp.toPx(), o)
            }
        }
        Row(Modifier.fillMaxWidth()) {
            for (m in 1..12) Text(app.monthName(m, TextStyle.NARROW_STANDALONE), Modifier.weight(1f), color = p.muted, fontSize = 12.sp, textAlign = TextAlign.Center, maxLines = 1)
        }
    }
}
