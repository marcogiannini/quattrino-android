@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.marcosbox.quattrino.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.marcosbox.quattrino.data.Book
import com.marcosbox.quattrino.data.Storage
import java.time.LocalDate
import java.time.YearMonth

private val TABS = listOf("Mese" to "◔", "Movimenti" to "☰", "Altro" to "⋯")

@Composable
fun App(storage: Storage) = QuattrinoTheme {
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    var message by remember { mutableStateOf<String?>(null) }
    // Il registro è mutabile: `version` fa ridisegnare le schermate dopo ogni modifica.
    var version by remember { mutableIntStateOf(0) }
    val book: Book = remember {
        storage.load().also {
            if (it.generateRecurring(LocalDate.now()) > 0) storage.save(it)
            message = storage.problem
        }
    }
    val change: ((Book) -> Unit) -> Unit = { action ->
        action(book)
        runCatching { storage.save(book) }.onFailure { message = "Salvataggio non riuscito: controlla lo spazio libero." }
        version++
    }

    var tab by rememberSaveable { mutableIntStateOf(0) }
    var month by rememberSaveable { mutableStateOf(YearMonth.now().toString()) }
    // null = chiuso, "" = nuovo movimento, altrimenti l'id da modificare.
    var editing by rememberSaveable { mutableStateOf<String?>(null) }

    val txs = remember(version) { book.transactions() }
    val categories = remember(version) { book.categories() }

    LaunchedEffect(message) {
        message?.let { snackbar.showSnackbar(it); message = null }
    }
    BackHandler(enabled = editing != null || tab != 0) { if (editing != null) editing = null else tab = 0 }

    val open = editing
    if (open != null) {
        Editor(
            tx = txs.find { it.id == open },
            categories = categories,
            onClose = { editing = null },
            onSave = { income, cents, category, date, note, payment ->
                change { it.save(open.ifEmpty { null }, income, cents, category, date, note, payment) }
                month = YearMonth.from(date).toString()
                editing = null
            },
            onDelete = { change { it.delete(open) }; editing = null },
        )
    } else {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbar) },
            floatingActionButton = {
                if (tab != 2) FloatingActionButton(onClick = { editing = "" }) { Text("+", fontSize = 30.sp) }
            },
            bottomBar = {
                NavigationBar {
                    TABS.forEachIndexed { i, (label, icon) ->
                        NavigationBarItem(selected = tab == i, onClick = { tab = i }, icon = { Text(icon, fontSize = 20.sp) }, label = { Text(label) })
                    }
                }
            },
        ) { padding ->
            Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                Box(Modifier.widthIn(max = 640.dp).fillMaxSize()) {
                    val current = YearMonth.parse(month)
                    val setMonth: (YearMonth) -> Unit = { month = it.toString() }
                    when (tab) {
                        0 -> MonthScreen(current, setMonth, txs, categories, book.currency)
                        1 -> ListScreen(current, setMonth, txs, categories, book.currency) { editing = it }
                        else -> MoreScreen(context, book, change) { message = it }
                    }
                }
            }
        }
    }
}
