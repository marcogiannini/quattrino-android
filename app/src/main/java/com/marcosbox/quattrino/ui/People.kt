package com.marcosbox.quattrino.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.marcosbox.quattrino.data.Person

internal fun personColor(p: Person?): Color? = p?.let { Color(android.graphics.Color.parseColor(it.color)) }

/** Chi ha pagato; non compare finché non esiste almeno una persona. Toccando di nuovo si torna a "nessuno". */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PersonPicker(app: AppState, income: Boolean, value: String?, onChange: (String?) -> Unit) {
    if (!app.hasPeople) return
    Muted(app.t(if (income) "pe.received" else "pe.paid"))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((id, name) in app.personOptions()) Chip(name, value == id) { onChange(if (value == id) null else id) }
    }
}

@Composable
fun PeoplePanel(app: AppState) {
    val book = app.book ?: return
    val rev = app.rev
    val people = remember(rev) { book.people() }
    val missing = remember(rev) { book.personIds().let { known -> book.transactions().count { it.personId !in known } } }
    var editing by remember { mutableStateOf<Pair<Boolean, Person?>>(false to null) }
    var target by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf(false) }
    val options = app.personOptions()
    val chosen = options.firstOrNull { it.first == target } ?: options.first()
    Card {
        H2(app.t("pe.title"))
        Muted(app.t("pe.help"))
        for (p in people) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(14.dp).clip(CircleShape).background(personColor(p)!!))
            Text(p.name, color = C.text, modifier = Modifier.weight(1f))
            Btn(app.t("common.edit"), small = true) { editing = true to p }
        }
        Btn(app.t("pe.add"), primary = people.isEmpty()) { editing = true to null }
        if (people.isNotEmpty()) {
            Select(app.t("pe.me"), listOf<Pair<String?, String>>(null to app.t("pe.meNone")) + people.map { it.id to it.name }, app.me) { app.chooseMe(it) }
            Muted(app.t("pe.meHelp"))
            if (missing > 0) {
                Select(app.t("pe.missing", "n" to missing), options, chosen.first) { target = it }
                Btn(app.t("pe.assign")) { confirm = true }
            }
        }
    }
    if (editing.first) PersonSheet(app, editing.second) { editing = false to null }
    if (confirm) Confirm(app, app.t("pe.assignConfirm", "n" to missing, "name" to chosen.second), { confirm = false }) {
        confirm = false
        app.edit { it.assignUnassigned(chosen.first) }
    }
}

@Composable
private fun PersonSheet(app: AppState, person: Person?, onClose: () -> Unit) {
    var name by remember { mutableStateOf(person?.name ?: "") }
    var error by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf(false) }
    Sheet(app.t(if (person != null) "pe.edit" else "pe.add"), onClose) {
        Field(app.t("pe.name"), name, { name = it }, max = 40)
        ErrorText(error)
        FormButtons(app, onClose, if (person != null) ({ confirm = true }) else null) {
            val problem = app.edit { it.savePerson(person?.id, name) }
            if (problem == null) onClose() else error = problem
        }
    }
    if (confirm) Confirm(app, app.t("pe.delete"), { confirm = false }) {
        app.edit { it.deletePerson(person!!.id) }
        onClose()
    }
}
