package com.marcosbox.quattrino.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.marcosbox.quattrino.data.Category
import com.marcosbox.quattrino.data.Tx
import com.marcosbox.quattrino.data.formatCents
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private val monthName = DateTimeFormatter.ofPattern("LLLL yyyy", Locale.ITALY)
private val dayName = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.ITALY)

@Composable
private fun MonthBar(month: YearMonth, onChange: (YearMonth) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = { onChange(month.minusMonths(1)) }, Modifier.semantics { contentDescription = "Mese precedente" }) { Text("‹", fontSize = 28.sp) }
        Text(
            month.format(monthName).replaceFirstChar { it.uppercase() },
            Modifier.weight(1f), fontWeight = FontWeight.Bold, fontSize = 18.sp,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        TextButton(onClick = { onChange(month.plusMonths(1)) }, Modifier.semantics { contentDescription = "Mese successivo" }) { Text("›", fontSize = 28.sp) }
    }
}

@Composable
fun MonthScreen(month: YearMonth, onMonth: (YearMonth) -> Unit, txs: List<Tx>, categories: List<Category>, currency: String) {
    val inMonth = txs.filter { YearMonth.from(it.date) == month }
    val income = inMonth.filter { it.income }.sumOf { it.cents }
    val spent = inMonth.filterNot { it.income }.sumOf { it.cents }
    val byCategory = inMonth.filterNot { it.income }.groupBy { it.categoryId }
        .mapValues { (_, list) -> list.sumOf { it.cents } }.entries.sortedByDescending { it.value }
    val names = categories.associateBy { it.id }

    LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
        item { MonthBar(month, onMonth) }
        item {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                Text("Saldo del mese", color = Muted)
                Text(formatCents(income - spent, currency), fontSize = 44.sp, fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                    Column { Text("Entrate", color = Muted); Text("+" + formatCents(income, currency), fontSize = 20.sp) }
                    Column { Text("Uscite", color = Muted); Text("−" + formatCents(spent, currency), fontSize = 20.sp) }
                }
                Spacer(Modifier.height(24.dp))
                Text(if (byCategory.isEmpty()) "Nessuna uscita in questo mese." else "Dove sono andati", fontWeight = FontWeight.Bold)
            }
        }
        items(byCategory, key = { it.key }) { (id, total) ->
            val category = names[id]
            Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                Row {
                    Text("${category?.icon ?: "❔"}  ${category?.name ?: "Categoria rimossa"}", Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(formatCents(total, currency))
                }
                Spacer(Modifier.height(6.dp))
                Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(MaterialTheme.colorScheme.outlineVariant)) {
                    Box(Modifier.fillMaxWidth((total.toDouble() / spent).toFloat()).fillMaxHeight().background(Orange))
                }
            }
        }
    }
}

@Composable
fun ListScreen(month: YearMonth, onMonth: (YearMonth) -> Unit, txs: List<Tx>, categories: List<Category>, currency: String, onOpen: (String) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val names = categories.associateBy { it.id }
    // Con una ricerca si guarda in tutto lo storico, non solo nel mese.
    val shown = if (query.isBlank()) {
        txs.filter { YearMonth.from(it.date) == month }
    } else {
        txs.filter { it.note.contains(query.trim(), true) || names[it.categoryId]?.name?.contains(query.trim(), true) == true }
    }

    LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
        item { MonthBar(month, onMonth) }
        item {
            OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp), label = { Text("Cerca in tutti i mesi") }, singleLine = true)
        }
        if (shown.isEmpty()) item { Text("Nessun movimento. Tocca + per aggiungerne uno.", Modifier.padding(20.dp), color = Muted) }
        shown.groupBy { it.date }.forEach { (date, list) ->
            item(key = date.toString()) {
                val label = date.format(dayName) + if (query.isBlank()) "" else " ${date.year}"
                Text(label.replaceFirstChar { it.uppercase() }, Modifier.padding(start = 20.dp, top = 20.dp, bottom = 4.dp), color = Muted, fontSize = 13.sp)
            }
            items(list, key = { it.id }) { tx ->
                val category = names[tx.categoryId]
                Row(Modifier.fillMaxWidth().clickable { onOpen(tx.id) }.padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(category?.icon ?: "❔", fontSize = 22.sp)
                    Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                        Text(category?.name ?: "Categoria rimossa", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (tx.note.isNotEmpty()) Text(tx.note, color = Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text((if (tx.income) "+" else "−") + formatCents(tx.cents, currency), color = if (tx.income) Orange else MaterialTheme.colorScheme.onSurface)
                }
                HorizontalDivider()
            }
        }
    }
}
