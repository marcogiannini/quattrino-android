package com.marcosbox.quattrino.ui

import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.marcosbox.quattrino.data.*
import org.json.JSONArray
import org.json.JSONObject

/** Movimento proposto da un conto diviso. */
class BillDraft(val cents: Long, val note: String)

private class Spent(val payer: Int, val amount: String, val what: String)

private const val KEY = "comitiva"

private fun loadGroup(raw: String?): Pair<List<String>, List<Spent>> = runCatching {
    val o = JSONObject(raw!!)
    val names = o.getJSONArray("names").let { a -> List(a.length()) { a.getString(it) } }
    val spent = o.getJSONArray("expenses").let { a ->
        List(a.length()) { a.getJSONObject(it).let { e -> Spent(e.getInt("payer"), e.getString("amount"), e.getString("what")) } }
    }
    names to spent
}.getOrDefault(listOf("", "") to emptyList())

private fun saveGroup(names: List<String>, spent: List<Spent>): String = JSONObject()
    .put("names", JSONArray(names))
    .put("expenses", JSONArray(spent.map { JSONObject().put("payer", it.payer).put("amount", it.amount).put("what", it.what) }))
    .toString()

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BillSheet(app: AppState, onClose: () -> Unit, onRecord: (BillDraft) -> Unit) {
    val context = LocalContext.current
    // La comitiva resta solo sul telefono, e non si salva se i dati sono protetti dalla passphrase.
    val keep = !app.storage.lockEnabled
    val saved = remember { loadGroup(if (keep) app.storage.prefs.getString(KEY, null) else null) }
    var group by rememberSaveable { mutableStateOf(false) }
    var amount by rememberSaveable { mutableStateOf("") }
    var people by rememberSaveable { mutableIntStateOf(2) }
    var tip by rememberSaveable { mutableIntStateOf(0) }
    var names by remember { mutableStateOf(saved.first) }
    var spent by remember { mutableStateOf(saved.second) }
    var clearing by remember { mutableStateOf(false) }

    LaunchedEffect(names, spent) {
        if (keep) app.storage.prefs.edit().putString(KEY, saveGroup(names, spent)).apply()
    }

    fun share(text: String) = context.startActivity(
        Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null),
    )

    Sheet(app.t("bill.open"), onClose) {
        Segmented(listOf(false to app.t("bill.quick"), true to app.t("bill.group")), group) { group = it }
        if (!group) {
            Field(app.t("bill.total", "currency" to app.currency), amount, { amount = it }, number = true, placeholder = "0,00", big = true, max = 16)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(Modifier.weight(1f)) { Small(app.t("bill.people")) }
                Btn("−", small = true, enabled = people > 2) { people-- }
                Text("$people", color = C.text, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                Btn("+", small = true, enabled = people < 99) { people++ }
            }
            Muted(app.t("bill.tip"))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (p in listOf(0, 5, 10, 15)) Chip("$p%", tip == p) { tip = p }
            }
            val total = withTip(parseCents(amount) ?: 0L, tip)
            if (total > 0) {
                val shares = equalShares(total, people)
                val low = shares.last()
                val higher = shares.count { it > low }
                Muted(app.t("bill.each"))
                BigAmount(app.money(low))
                if (higher > 0) Muted(app.t("bill.uneven", "n" to higher, "amount" to app.money(low + 1), "rest" to app.money(low)))
                Btn(app.t("bill.record"), Modifier.fillMaxWidth(), primary = true) {
                    onRecord(BillDraft(shares.first(), app.t("bill.note", "n" to people)))
                }
                Btn(app.t("bill.share"), Modifier.fillMaxWidth()) {
                    share(app.t("bill.summary", "total" to app.money(total), "n" to people, "each" to app.money(shares.first())))
                }
            }
        } else {
            fun nameOf(i: Int) = names.getOrNull(i)?.trim()?.ifEmpty { null } ?: if (i == 0) app.t("bill.me") else app.t("bill.person", "n" to i + 1)
            H3(app.t("bill.names"))
            names.forEachIndexed { i, name ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Field(nameOf(i), name, { v -> names = names.mapIndexed { j, n -> if (j == i) v else n } }, Modifier.weight(1f), max = 30)
                    if (i > 1) Btn("×", small = true) {
                        // Le spese di chi esce si tolgono; gli indici successivi scalano di uno.
                        spent = spent.filter { it.payer != i }.map { if (it.payer > i) Spent(it.payer - 1, it.amount, it.what) else it }
                        names = names.filterIndexed { j, _ -> j != i }
                    }
                }
            }
            Btn("+ " + app.t("bill.addPerson"), small = true) { names = names + "" }

            H3(app.t("bill.expenses"))
            spent.forEachIndexed { i, e ->
                fun change(next: Spent) { spent = spent.mapIndexed { j, x -> if (j == i) next else x } }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Select(null, names.indices.map { it to nameOf(it) }, e.payer, Modifier.weight(1f)) { change(Spent(it, e.amount, e.what)) }
                    Field(app.t("bill.amount"), e.amount, { change(Spent(e.payer, it, e.what)) }, Modifier.weight(1f), number = true, placeholder = "0,00", max = 16)
                    Btn("×", small = true) { spent = spent.filterIndexed { j, _ -> j != i } }
                }
                Field(app.t("bill.what"), e.what, { change(Spent(e.payer, e.amount, it)) }, max = 60)
            }
            Btn("+ " + app.t("bill.addExpense"), small = true) { spent = spent + Spent(0, "", "") }

            val result = settle(names.size, spent.map { GroupExpense(it.payer, parseCents(it.amount) ?: 0L) })
            if (result.total > 0) {
                val head = app.t("bill.summaryTotal", "total" to app.money(result.total), "each" to app.money(result.shares.last()))
                val lines = result.payments.map { app.t("bill.pays", "from" to nameOf(it.from), "to" to nameOf(it.to), "amount" to app.money(it.cents)) }
                    .ifEmpty { listOf(app.t("bill.even")) }
                Divider1()
                Muted(head)
                H3(app.t("bill.result"))
                for (line in lines) Small(line)
                Btn(app.t("bill.record"), Modifier.fillMaxWidth(), primary = true) {
                    onRecord(BillDraft(result.shares.first(), app.t("bill.groupNote")))
                }
                Btn(app.t("bill.share"), Modifier.fillMaxWidth()) { share((listOf(head) + lines).joinToString("\n")) }
                Muted(app.t("bill.meFirst"))
            }
            if (spent.isNotEmpty() || names.any { it.isNotEmpty() }) Btn(app.t("bill.clear"), danger = true) { clearing = true }
        }
    }
    if (clearing) Confirm(app, app.t("bill.clearAsk"), { clearing = false }) {
        clearing = false
        names = listOf("", "")
        spent = emptyList()
    }
}
