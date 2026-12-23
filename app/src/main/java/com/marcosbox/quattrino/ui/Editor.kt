@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.marcosbox.quattrino.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.marcosbox.quattrino.data.Category
import com.marcosbox.quattrino.data.PAYMENTS
import com.marcosbox.quattrino.data.Tx
import com.marcosbox.quattrino.data.centsToInput
import com.marcosbox.quattrino.data.parseCents
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private const val DAY_MS = 86_400_000L

@Composable
fun Editor(
    tx: Tx?,
    categories: List<Category>,
    onClose: () -> Unit,
    onSave: (Boolean, Long, String, LocalDate, String, String?) -> Unit,
    onDelete: () -> Unit,
) {
    var income by rememberSaveable { mutableStateOf(tx?.income ?: false) }
    var amount by rememberSaveable { mutableStateOf(tx?.let { centsToInput(it.cents) } ?: "") }
    var category by rememberSaveable { mutableStateOf(tx?.categoryId) }
    var day by rememberSaveable { mutableStateOf((tx?.date ?: LocalDate.now()).toString()) }
    var note by rememberSaveable { mutableStateOf(tx?.note ?: "") }
    var payment by rememberSaveable { mutableStateOf(tx?.payment) }
    var picking by remember { mutableStateOf(false) }
    var confirming by remember { mutableStateOf(false) }

    val cents = parseCents(amount)
    val choices = categories.filter { it.fits(income) || (it.id == tx?.categoryId && income == tx.income) }
    val valid = cents != null && choices.any { it.id == category }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (tx == null) "Nuovo movimento" else "Modifica") },
                navigationIcon = { TextButton(onClick = onClose) { Text("Annulla") } },
                actions = {
                    TextButton(enabled = valid, onClick = { onSave(income, cents!!, category!!, LocalDate.parse(day), note, payment) }) { Text("Salva") }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).imePadding().fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(!income, { if (income) { income = false; category = null } }, label = { Text("Uscita") })
                FilterChip(income, { if (!income) { income = true; category = null } }, label = { Text("Entrata") })
            }
            OutlinedTextField(
                amount, { amount = it.take(16) }, Modifier.fillMaxWidth(), label = { Text("Importo") },
                textStyle = LocalTextStyle.current.copy(fontSize = 32.sp), singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                isError = amount.isNotBlank() && cents == null,
            )
            Text("Categoria", color = Muted)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                choices.forEach { c -> FilterChip(category == c.id, { category = c.id }, label = { Text("${c.icon} ${c.name}") }) }
            }
            OutlinedButton(onClick = { picking = true }) {
                Text("Data: " + LocalDate.parse(day).format(DateTimeFormatter.ofPattern("dd/MM/yyyy")))
            }
            Text("Pagamento (facoltativo)", color = Muted)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PAYMENTS.forEach { (key, label) -> FilterChip(payment == key, { payment = if (payment == key) null else key }, label = { Text(label) }) }
            }
            OutlinedTextField(note, { note = it.take(500) }, Modifier.fillMaxWidth(), label = { Text("Nota") })
            if (tx != null) TextButton(onClick = { confirming = true }) { Text("Elimina movimento") }
        }
    }

    if (picking) {
        val state = rememberDatePickerState(initialSelectedDateMillis = LocalDate.parse(day).toEpochDay() * DAY_MS)
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { day = LocalDate.ofEpochDay(Math.floorDiv(it, DAY_MS)).toString() }
                    picking = false
                }) { Text("OK") }
            },
        ) { DatePicker(state) }
    }
    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text("Eliminare il movimento?") },
            text = { Text("Non si può annullare.") },
            confirmButton = { TextButton(onClick = onDelete) { Text("Elimina") } },
            dismissButton = { TextButton(onClick = { confirming = false }) { Text("Annulla") } },
        )
    }
}
