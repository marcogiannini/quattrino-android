@file:OptIn(ExperimentalFoundationApi::class)

package com.marcosbox.quattrino.ui

import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalUriHandler
import com.marcosbox.quattrino.BuildConfig
import com.marcosbox.quattrino.data.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

/** Le sezioni delle impostazioni, con la loro icona. */
private val SECTIONS = listOf(
    "accounts" to "wallet", "categories" to "tag", "data" to "package", "sync" to "cloud",
    "security" to "shield-check", "general" to "settings", "about" to "ellipsis",
)

/** Un menu di sezioni; `section` nullo = il menu. `focus` = "people" si ferma sulle persone. */
@Composable
fun Settings(app: AppState, section: String?, onSection: (String?) -> Unit, focus: String?, onFocused: () -> Unit) {
    if (section == null) {
        H1(app.t("se.title"))
        Card {
            SECTIONS.forEachIndexed { i, (id, icon) ->
                if (i > 0) Divider1()
                Row(
                    Modifier.fillMaxWidth().clickable { onSection(id) }.padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Lucide(icon, 22.dp, C.text)
                    Column(Modifier.weight(1f)) {
                        Text(app.t("se.s.$id"), color = C.text, fontWeight = FontWeight.Bold)
                        Muted(app.t("se.d.$id"))
                    }
                    Lucide("chevron-right", 20.dp, C.muted)
                }
            }
        }
        return
    }
    val people = remember { BringIntoViewRequester() }
    LaunchedEffect(focus) {
        if (focus == "people") {
            delay(100)
            people.bringIntoView()
        }
        if (focus != null) onFocused()
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(48.dp).clickable { onSection(null) }, contentAlignment = Alignment.Center) { Lucide("chevron-left", 24.dp, C.text, app.t("common.back")) }
        H2(app.t("se.s.$section"))
    }
    when (section) {
        "general" -> GeneralPanel(app)
        "accounts" -> {
            AccountsPanel(app)
            Box(Modifier.bringIntoViewRequester(people)) { PeoplePanel(app) }
        }
        "categories" -> {
            RecurringPanel(app)
            AlertsPanel(app)
            CategoriesPanel(app)
        }
        "sync" -> {
            SyncPanel(app)
            HistoryPanel(app)
        }
        "data" -> {
            BackupPanel(app)
            ImportPanel(app)
            DuplicatesPanel(app)
        }
        "security" -> {
            LockPanel(app)
            GuardPanel(app)
        }
        else -> {
            AboutCard(app)
            Btn(app.t("tut.again")) { app.tutorial = true }
            Muted(app.t("se.footer", "version" to BuildConfig.VERSION_NAME, "id" to app.storage.device))
        }
    }
}

@Composable
private fun GeneralPanel(app: AppState) = Card {
    H2(app.t("se.language"))
    Muted(app.t("se.languageHelp").substringBefore(". ") + ".")
    Select(null, LANGUAGES, LANGUAGES.first { it.first.startsWith(app.lang) }.first) { l -> app.edit { it.updateSettings(locale = l) } }
    H2(app.t("set.theme"))
    Segmented(listOf("dark", "light", "auto").map { it to app.t("theme.$it") }, app.theme) { app.chooseTheme(it) }
    H2(app.t("se.currency"))
    Muted(app.t("se.currencyHelp"))
    Select(null, listOf("EUR", "USD", "GBP", "CHF").map { it to it }, app.currency) { c -> app.edit { it.updateSettings(currency = c) } }
}

@Composable
private fun LockPanel(app: AppState) {
    val scope = rememberCoroutineScope()
    var on by remember { mutableStateOf(app.storage.lockEnabled) }
    var p1 by remember { mutableStateOf("") }
    var p2 by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }

    fun apply(passphrase: String?, done: String) {
        val book = app.book ?: return
        busy = true
        scope.launch {
            val ok = withContext(Dispatchers.Default) { runCatching { app.storage.setLock(book, passphrase) }.isSuccess }
            busy = false
            message = if (ok) done else app.t("sec.fail")
            if (ok) {
                app.sync.lockChanged()
                on = passphrase != null
                p1 = ""
                p2 = ""
            }
        }
    }
    Card {
        H2(app.t("sec.title"))
        Muted(app.tr(
            "Senza blocco i dati sono nella memoria privata dell’app, in chiaro. Con il blocco sono cifrati (AES-256) e si aprono solo con la passphrase.",
            "Without the lock the data sits unencrypted in the app’s private storage. With the lock it is encrypted (AES-256) and opens only with the passphrase.",
        ))
        Small(app.t(if (on) "sec.stateOn" else "sec.stateOff"))
        Field(app.t("sec.pass"), p1, { p1 = it }, password = true)
        Field(app.t("sec.pass2"), p2, { p2 = it }, password = true)
        Muted(app.t("sec.warn"))
        if (message.isNotEmpty()) Small(message, C.accentInk)
        Btn(app.t(if (on) "sec.change" else "sec.enable"), primary = true, enabled = !busy) {
            if (p1.length < 10) message = app.t("sec.short")
            else if (p1 != p2) message = app.t("sec.mismatch")
            else apply(p1, app.t(if (on) "sec.changed" else "sec.done"))
        }
        if (on) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Btn(app.t("sec.lockNow"), enabled = !busy) { app.lock() }
                Btn(app.t("sec.disable"), danger = true, enabled = !busy) { confirm = true }
            }
            Muted(app.t("sec.auto"))
        }
    }
    if (confirm) Confirm(app, app.t("sec.disable") + "?", { confirm = false }) {
        confirm = false
        apply(null, app.t("sec.removed"))
    }
}

@Composable
private fun AccountsPanel(app: AppState) {
    val book = app.book ?: return
    val rev = app.rev
    val accounts = remember(rev) { book.accounts() }
    val transfers = remember(rev) { book.transfers() }
    val txs = remember(rev) { book.transactions() }
    var editing by remember { mutableStateOf<Pair<Boolean, Account?>>(false to null) }
    var transfer by remember { mutableStateOf(false) }
    fun name(id: String) = accounts.firstOrNull { it.id == id }?.name ?: "—"
    Card {
        H2(app.t("ac.title"))
        Muted(app.t("ac.help"))
        for (a in accounts) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(a.name, color = C.text, modifier = Modifier.weight(1f))
            Text(app.money(accountBalance(a, txs, transfers, LocalDate.now())), color = C.text, fontWeight = FontWeight.Bold)
            Btn(app.t("common.edit"), small = true) { editing = true to a }
        }
        Btn(app.t("ac.add"), primary = true) { editing = true to null }
        if (accounts.size > 1) Btn(app.t("ac.transfer")) { transfer = true }
        if (transfers.isNotEmpty()) {
            H3(app.t("ac.transfers"))
            for (x in transfers.take(10)) {
                Line("${app.dateLabel(x.date)} · ${name(x.fromId)} → ${name(x.toId)}" + if (x.note.isEmpty()) "" else " · ${x.note}", app.money(x.cents))
                Btn(app.t("common.delete"), small = true) { app.edit { it.deleteTransfer(x.id) } }
            }
        }
    }
    if (editing.first) AccountSheet(app, editing.second) { editing = false to null }
    if (transfer) TransferSheet(app) { transfer = false }
}

@Composable
private fun AccountSheet(app: AppState, account: Account?, onClose: () -> Unit) {
    var name by remember { mutableStateOf(account?.name ?: "") }
    var opening by remember { mutableStateOf(account?.let { centsToInput(it.openingCents) } ?: "") }
    var since by remember { mutableStateOf(account?.since ?: LocalDate.now()) }
    var error by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf(false) }
    Sheet(app.t(if (account != null) "ac.edit" else "ac.add"), onClose) {
        Field(app.t("ac.name"), name, { name = it }, max = 40)
        Field(app.t("ac.opening", "currency" to app.currency), opening, { opening = it }, placeholder = "0,00", max = 16)
        DateField(app, app.t("ac.since"), since) { it?.let { d -> since = d } }
        ErrorText(error)
        FormButtons(app, onClose, if (account != null) ({ confirm = true }) else null) {
            val cents = parseBalance(opening)
            if (cents == null) {
                error = app.t("sheet.amountInvalid")
            } else {
                val problem = app.edit { it.saveAccount(account?.id, name, cents, since) }
                if (problem == null) onClose() else error = problem
            }
        }
    }
    if (confirm) Confirm(app, app.t("ac.delete"), { confirm = false }) {
        app.edit { it.deleteAccount(account!!.id) }
        onClose()
    }
}

@Composable
private fun TransferSheet(app: AppState, onClose: () -> Unit) {
    val accounts = app.book?.accounts().orEmpty()
    val options = accounts.map { it.id to it.name }
    var from by remember { mutableStateOf(accounts.getOrNull(0)?.id ?: "") }
    var to by remember { mutableStateOf(accounts.getOrNull(1)?.id ?: "") }
    var amount by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(LocalDate.now()) }
    var note by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    Sheet(app.t("ac.transfer"), onClose) {
        Select(app.t("ac.from"), options, from) { from = it }
        Select(app.t("ac.to"), options, to) { to = it }
        Field(app.t("sheet.amount", "currency" to app.currency), amount, { amount = it }, number = true, placeholder = "0,00", max = 16)
        DateField(app, app.t("sheet.date"), date) { it?.let { d -> date = d } }
        Field(app.t("sheet.note"), note, { note = it }, max = 200)
        ErrorText(error)
        FormButtons(app, onClose) {
            val cents = parseCents(amount)
            if (cents == null) {
                error = app.t("sheet.amountInvalid")
            } else {
                val problem = app.edit { it.addTransfer(from, to, cents, date, note) }
                if (problem == null) onClose() else error = problem
            }
        }
    }
}

@Composable
private fun RecurringPanel(app: AppState) {
    val book = app.book ?: return
    val rev = app.rev
    val rules = remember(rev) { book.rules() }
    val categories = remember(rev) { book.categories().associateBy { it.id } }
    var editing by remember { mutableStateOf<Pair<Boolean, Rule?>>(false to null) }
    Card {
        H2(app.t("rc.title"))
        Muted(app.t("rc.help"))
        if (rules.isEmpty()) Muted(app.t("rc.empty"))
        for (r in rules) {
            val next = nextOccurrence(r, LocalDate.now())
            val details = listOfNotNull(
                app.t("rc.f.${r.frequency}"),
                if (next != null) app.t("rc.next", "date" to app.dateLabel(next)) else app.t("rc.ended"),
                r.end?.takeIf { next != null }?.let { app.t("rc.until", "date" to app.dateLabel(it)) },
                r.payment?.let(app::paymentName),
                app.personName(r.personId).ifEmpty { null },
                r.note.ifEmpty { null },
            ).joinToString(" · ")
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CategoryIcon(categories[r.categoryId], 20.dp, C.text)
                    Text(app.categoryName(categories[r.categoryId]), color = C.text, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text((if (r.income) "+" else "−") + app.money(r.cents), color = if (r.income) C.accentInk else C.text, fontWeight = FontWeight.Bold)
                }
                Muted(details)
                Btn(app.t("common.edit"), small = true) { editing = true to r }
            }
            Divider1()
        }
        Btn(app.t("rc.add"), primary = true) { editing = true to null }
        Muted(app.t("rc.note"))
    }
    if (editing.first) RecurringSheet(app, editing.second) { editing = false to null }
}

@Composable
private fun RecurringSheet(app: AppState, rule: Rule?, onClose: () -> Unit) {
    val book = app.book ?: return
    var income by remember { mutableStateOf(rule?.income ?: false) }
    var amount by remember { mutableStateOf(rule?.let { centsToInput(it.cents) } ?: "") }
    var note by remember { mutableStateOf(rule?.note ?: "") }
    var frequency by remember { mutableStateOf(rule?.frequency ?: "monthly") }
    var start by remember { mutableStateOf(rule?.start ?: LocalDate.now()) }
    var end by remember { mutableStateOf(rule?.end) }
    var payment by remember { mutableStateOf(rule?.payment) }
    var accountId by remember { mutableStateOf(rule?.accountId) }
    var personId by remember { mutableStateOf(if (rule != null) rule.personId?.takeIf { app.personName(it).isNotEmpty() } else app.me) }
    var categoryId by remember { mutableStateOf(rule?.categoryId ?: "") }
    var error by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf(false) }
    val options = categoryOptions(book, income, rule?.categoryId)
    val effective = options.firstOrNull { it.id == categoryId }?.id ?: options.firstOrNull()?.id ?: ""

    Sheet(app.t(if (rule != null) "rc.edit" else "rc.new"), onClose) {
        Segmented(listOf(false to app.t("common.expenseSingle"), true to app.t("common.incomeSingle")), income, enabled = rule == null) { income = it }
        Field(app.t("sheet.amount", "currency" to app.currency), amount, { amount = it }, number = true, placeholder = "0,00", big = true, max = 16)
        CategoryPicker(app, options, effective) { categoryId = it }
        PersonPicker(app, income, personId) { personId = it }
        PaymentPicker(app, payment) { payment = it }
        AccountSelect(app, accountId) { accountId = it }
        Select(app.t("rc.freq"), FREQUENCIES.map { it to app.t("rc.f.$it") }, frequency, enabled = rule == null) { frequency = it }
        DateField(app, app.t("rc.start"), start, enabled = rule == null) { it?.let { d -> start = d } }
        DateField(app, app.t("rc.end"), end, clearable = true) { end = it }
        Field(app.t("sheet.note"), note, { note = it }, max = 200)
        if (rule != null) Muted(app.t("rc.fixed"))
        val past = if (rule != null || start >= LocalDate.now() || start.year < 2000) 0 else occurrences(frequency, start, end, LocalDate.now()).size
        if (past == 1) Muted(app.t("rc.preview.past1")) else if (past > 1) Muted(app.t("rc.preview.past", "n" to past))
        ErrorText(error)
        FormButtons(app, onClose, if (rule != null) ({ confirm = true }) else null) {
            val cents = parseCents(amount)
            if (cents == null) {
                error = app.t("sheet.amountInvalid")
            } else {
                val problem = app.edit { it.saveRule(Rule(rule?.id ?: "", income, cents, effective, note, frequency, start, end, payment, accountId, personId)) }
                if (problem == null) onClose() else error = problem
            }
        }
    }
    if (confirm) Confirm(app, app.t("rc.deleteConfirm"), { confirm = false }) {
        app.edit { it.deleteRule(rule!!.id) }
        onClose()
    }
}

@Composable
private fun CategoriesPanel(app: AppState) {
    val book = app.book ?: return
    val categories = remember(app.rev) { book.categories() }
    var open by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<String?>(null) }
    var newName by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var icon by remember { mutableStateOf("🏷️") }
    var kind by remember { mutableStateOf("expense") }
    var error by remember { mutableStateOf("") }
    Card {
        Row(Modifier.fillMaxWidth().clickable { open = !open }.heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
            H2("${app.t("se.categories")} (${categories.size})", Modifier.weight(1f))
            Text(if (open) "▴" else "▾", color = C.muted, fontSize = 20.sp)
        }
        if (open) for (c in categories) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CategoryIcon(c, 18.dp, if (c.archived) C.muted else C.text)
                Column(Modifier.weight(1f)) {
                    Small(app.categoryName(c), if (c.archived) C.muted else C.text)
                    Muted(app.t("se.kind.${c.kind}") + if (c.archived) " · " + app.t("se.archivedTag") else "")
                }
            }
            if (renaming == c.id) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Field(app.t("se.newName"), newName, { newName = it }, Modifier.weight(1f), max = 40)
                Btn("OK", primary = true, small = true) {
                    error = app.edit { it.renameCategory(c.id, newName) } ?: ""
                    if (error.isEmpty()) renaming = null
                }
            } else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Btn(app.t("se.rename"), small = true) { renaming = c.id; newName = c.name }
                Btn(app.t(if (c.archived) "se.restore" else "se.archive"), small = true) { error = app.edit { it.setArchived(c.id, !c.archived) } ?: "" }
            }
            Divider1()
        }
        H3(app.t("se.newCategory"))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Field(app.t("se.icon"), icon, { icon = it }, Modifier.width(84.dp), max = 16)
            Field(app.t("se.name"), name, { name = it }, Modifier.weight(1f), max = 40)
        }
        Select(app.t("se.kindLabel"), listOf("expense" to app.t("common.expenses"), "income" to app.t("common.income"), "both" to app.t("common.both")), kind) { kind = it }
        Btn(app.t("se.add"), primary = true) {
            error = app.edit { it.addCategory(name, kind, icon) } ?: ""
            if (error.isEmpty()) name = ""
        }
        ErrorText(error)
    }
}

/** Chi ha creato l'app e dove trovarlo. */
@Composable
private fun AboutCard(app: AppState) {
    val links = LocalUriHandler.current
    Card {
        H2(app.t("about.title"))
        Muted(app.t("about.text"))
        for ((label, url) in listOf(
            "${app.t("about.mail")} info@marcosbox.com" to "mailto:info@marcosbox.com",
            "${app.t("about.blog")}: marcosbox.com" to "https://marcosbox.com",
        )) {
            Text(
                label, color = C.text, fontWeight = FontWeight.SemiBold, textDecoration = TextDecoration.Underline,
                modifier = Modifier.clickable { runCatching { links.openUri(url) } }.padding(vertical = 8.dp),
            )
        }
    }
}
