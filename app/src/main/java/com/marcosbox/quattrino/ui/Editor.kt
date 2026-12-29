package com.marcosbox.quattrino.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.marcosbox.quattrino.data.*
import com.marcosbox.quattrino.scan.Receipt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.time.LocalDate

/** Categorie visibili prima di "Altro": con quel tasto fanno tre righe da tre. */
private const val CATEGORY_LIMIT = 8

/** Griglia di categorie: tre per riga. */
@Composable
fun CategoryPicker(app: AppState, options: List<Category>, selected: String, onSelect: (String) -> Unit) {
    var all by remember { mutableStateOf(false) }
    val long = options.size > CATEGORY_LIMIT + 1
    var shown = options
    if (long && !all) {
        shown = options.take(CATEGORY_LIMIT)
        // La categoria scelta resta sempre in vista, anche se è tra quelle nascoste.
        val chosen = options.firstOrNull { it.id == selected }
        if (chosen != null && chosen !in shown) shown = shown.dropLast(1) + chosen
    }
    // null = il tasto "Altro"/"Meno".
    val tiles: List<Category?> = if (long) shown + null else shown
    Muted(app.t("sheet.category"))
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (row in tiles.chunked(3)) Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (c in row) {
                if (c == null) {
                    val shape = RoundedCornerShape(12.dp)
                    Column(
                        Modifier.weight(1f).fillMaxHeight().heightIn(min = 72.dp).clip(shape).border(1.dp, C.line, shape)
                            .clickable { all = !all }.padding(6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                    ) {
                        Lucide("ellipsis", 22.dp, C.text)
                        Text(app.t(if (all) "cats.less" else "cats.more"), color = C.text, fontSize = 12.sp, lineHeight = 14.sp)
                    }
                    continue
                }
                val on = c.id == selected
                val shape = RoundedCornerShape(12.dp)
                Column(
                    Modifier.weight(1f).fillMaxHeight().heightIn(min = 72.dp).clip(shape).background(if (on) C.accent else Color.Transparent)
                        .border(1.dp, if (on) C.accent else C.line, shape).clickable { onSelect(c.id); all = false }.padding(6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                ) {
                    CategoryIcon(c, 22.dp, if (on) Color.Black else C.text)
                    Text(app.categoryName(c), color = if (on) Color.Black else C.text, fontSize = 12.sp, lineHeight = 14.sp, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal)
                }
            }
            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

/** Metodo di pagamento: toccando di nuovo la voce scelta si torna a "non indicato". */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PaymentPicker(app: AppState, value: String?, onChange: (String?) -> Unit) {
    Muted(app.t("sheet.payment"))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (p in PAYMENTS) Chip(app.paymentName(p), value == p, PAYMENT_ICON[p]) { onChange(if (value == p) null else p) }
    }
}

@Composable
fun AccountSelect(app: AppState, value: String?, onChange: (String?) -> Unit) {
    val accounts = app.book?.accounts().orEmpty()
    if (accounts.isEmpty()) return
    Select(app.t("ac.account"), listOf<Pair<String?, String>>(null to app.t("ac.none")) + accounts.map { it.id to it.name }, value, onSelect = onChange)
}

/** Le categorie adatte, nell'ordine predefinito. */
fun categoryOptions(book: Book, income: Boolean, current: String?): List<Category> {
    val all = book.categories()
    val list = all.filter { it.fits(income) }
    val kept = all.firstOrNull { it.id == current && it.suits(income) }
    return if (kept != null && list.none { it.id == kept.id }) listOf(kept) + list else list
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TransactionSheet(app: AppState, tx: Tx?, draft: BillDraft? = null, copy: Tx? = null, transfer: Transfer? = null, onDuplicate: (Tx) -> Unit = {}, onAccounts: () -> Unit = {}, onClose: () -> Unit) {
    // `copy`: il movimento di cui il nuovo è una copia, con la data di oggi.
    val src = tx ?: copy
    val book = app.book ?: return
    val previous = remember { book.transactions() }
    var income by remember { mutableStateOf(src?.income ?: false) }
    var amount by remember { mutableStateOf((src?.cents ?: transfer?.cents ?: draft?.cents)?.let { centsToInput(it) } ?: "") }
    var date by remember { mutableStateOf(tx?.date ?: transfer?.date ?: LocalDate.now()) }
    var note by remember { mutableStateOf(src?.note ?: transfer?.note ?: draft?.note ?: "") }
    // Per un movimento nuovo si propongono l'ultimo metodo e l'ultimo conto usati.
    var payment by remember { mutableStateOf(if (src != null) src.payment else previous.firstOrNull()?.payment) }
    var accountId by remember {
        val last = if (src != null) src.accountId else previous.firstOrNull { it.accountId != null }?.accountId
        mutableStateOf(last?.takeIf { id -> book.accounts().any { it.id == id } })
    }
    // Un movimento nuovo è di chi usa questo telefono.
    var personId by remember { mutableStateOf(if (src != null) src.personId?.takeIf { app.personName(it).isNotEmpty() } else app.me) }
    var receiptId by remember { mutableStateOf(tx?.receiptId) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    val options = remember(income, app.rev) {
        // Le categorie più usate per prime.
        val used = previous.filter { it.income == income }.groupingBy { it.categoryId }.eachCount()
        categoryOptions(book, income, src?.takeIf { it.income == income }?.categoryId).sortedByDescending { used[it.id] ?: 0 }
    }
    var categoryId by remember { mutableStateOf(src?.categoryId ?: "") }
    // Ciò che si è ricavato dallo scontrino, per dire che cosa controllare.
    var scanned by remember { mutableStateOf<Receipt?>(null) }
    // Per un movimento nuovo la nota suggerisce la categoria, finché non se ne sceglie una a mano.
    var picked by remember { mutableStateOf(src != null) }
    val suggested = remember(picked, note, income, options, scanned) {
        if (picked) null else suggestCategory(note, income, previous, options.map { it.id }.toSet())
            // Un negozio mai visto: si prova con le parole del nome ("Bar…", "Farmacia…").
            ?: if (scanned?.shop != null && !income) guessCategory(note, false, options)?.takeIf { id -> options.any { it.id == id } } else null
    }
    val effective = suggested ?: options.firstOrNull { it.id == categoryId }?.id ?: options.firstOrNull()?.id ?: ""
    fun nameOf(id: String) = app.categoryName(options.firstOrNull { it.id == id })
    // Spesa divisa: ogni parte è (categoria, importo); ciò che avanza va alla categoria scelta sopra.
    var parts by remember { mutableStateOf(listOf<Pair<String, String>>()) }
    val rest = (parseCents(amount) ?: 0L) - parts.sumOf { parseCents(it.second) ?: 0L }

    var moving by remember { mutableStateOf(transfer != null) }
    val accounts = remember(app.rev) { book.accounts() }
    var fromId by remember { mutableStateOf(transfer?.fromId ?: accounts.getOrNull(0)?.id ?: "") }
    var toId by remember { mutableStateOf(transfer?.toId ?: accounts.getOrNull(1)?.id ?: "") }
    val needAccounts = moving && transfer == null && accounts.size < 2
    val balances = remember(app.rev) {
        val transfers = book.transfers()
        accounts.map { it.id to "${it.name} · ${app.money(accountBalance(it, previous, transfers, LocalDate.now()))}" }
    }
    fun accountOptions(current: String) = (if (accounts.none { it.id == current }) listOf(current to "—") else emptyList()) + balances

    // Scontrino e ricevuta del POS dello stesso acquisto: si avvisa, non si blocca.
    val twin = scanned?.let { parseCents(amount) }?.let { c -> previous.firstOrNull { !it.income && it.cents == c && it.date == date } }

    Sheet(app.t(if (transfer != null) "tr.edit" else if (tx != null) "sheet.edit" else "sheet.new"), onClose) {
        if (tx?.recurringId != null) Muted(app.t("sheet.fromRecurring"))
        if (transfer == null) {
            val kinds = listOf("expense" to app.t("common.expenseSingle"), "income" to app.t("common.incomeSingle"))
            Segmented(if (src == null && draft == null) kinds + ("transfer" to app.t("tr.name")) else kinds, if (moving) "transfer" else if (income) "income" else "expense", fit = src == null && draft == null) {
                moving = it == "transfer"
                if (!moving) income = it == "income"
                error = ""
            }
        }
        if (needAccounts) {
            Muted(app.t("tr.need"))
            Btn(app.t("tr.create"), Modifier.fillMaxWidth(), primary = true, onClick = onAccounts)
            return@Sheet
        }
        if (src == null && draft == null && !moving && !income) {
            // Ciò che si scrive a mano mentre la lettura è in corso non viene sostituito.
            var before by remember { mutableStateOf(listOf<Any?>()) }
            ScanField(app, onStart = { before = listOf(amount, date, note, payment); scanned = null }, onPhoto = { receiptId = it }, onBusy = { busy = it }) { r ->
                scanned = r
                r.total?.let { if (amount == before[0]) amount = centsToInput(it.toLong()) }
                r.date?.let { if (date == before[1]) date = LocalDate.parse(it) }
                r.shop?.let { if (note == before[2] && note.isBlank()) note = shopName(it, app.locale) }
                if (payment == before[3]) when (r.pay) {
                    "cash" -> payment = "cash"
                    // Lo scontrino non dice quale carta: si tiene l'ultima usata.
                    "card" -> if (payment !in CARDS) payment = previous.firstOrNull { it.payment in CARDS }?.payment ?: "debit"
                }
            }
            scanned?.let { r ->
                Small(app.t(if (r.refused) "sc.refused" else if (r.total == null) "sc.noTotal" else if (r.sure) "sc.done" else "sc.check"), if (r.sure) C.text else C.accentInk)
                if (r.date == null) Muted(app.t("sc.noDate"))
                if (!r.sure && r.candidates.size > 1) {
                    Muted(app.t("sc.pick"))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (c in r.candidates) Chip(app.money(c.toLong()), parseCents(amount) == c.toLong()) { amount = centsToInput(c.toLong()) }
                    }
                }
            }
        }
        Field(app.t("sheet.amount", "currency" to app.currency), amount, { amount = it }, number = true, placeholder = "0,00", big = true, max = 16)
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DateField(app, app.t("sheet.date"), date, Modifier.weight(1f)) { it?.let { d -> date = d } }
            val today = LocalDate.now()
            Chip(app.t("sheet.today"), date == today) { date = today }
            Chip(app.t("sheet.yesterday"), date == today.minusDays(1)) { date = today.minusDays(1) }
        }
        if (moving) {
            // Scegliendo due volte lo stesso conto i due si scambiano.
            Select(app.t("ac.from"), accountOptions(fromId), fromId) {
                if (it == toId) toId = fromId
                fromId = it
            }
            Select(app.t("ac.to"), accountOptions(toId), toId) {
                if (it == fromId) fromId = toId
                toId = it
            }
        } else CategoryPicker(app, options, effective) {
            picked = true
            categoryId = it
        }
        if (tx == null && !moving) {
            parts.forEachIndexed { i, part ->
                Select(app.t("sheet.splitCategory", "n" to i + 2), options.map { it.id to app.categoryName(it) }, part.first) { id ->
                    parts = parts.mapIndexed { j, p -> if (j == i) id to p.second else p }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Field(app.t("sheet.splitAmount", "n" to i + 2), part.second, { v -> parts = parts.mapIndexed { j, p -> if (j == i) p.first to v else p } },
                        Modifier.weight(1f), number = true, placeholder = "0,00", max = 16)
                    Btn(app.t("sheet.splitRemove"), small = true) { parts = parts.filterIndexed { j, _ -> j != i } }
                }
            }
            if (parts.isNotEmpty() && rest > 0) Muted(app.t("sheet.splitRest", "name" to nameOf(effective), "amount" to app.money(rest)))
            Btn(app.t(if (parts.isEmpty()) "sheet.split" else "sheet.splitAdd"), small = true) {
                val used = parts.map { it.first } + effective
                parts = parts + ((options.firstOrNull { it.id !in used }?.id ?: effective) to "")
            }
        }
        if (!moving) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Select(app.t("sheet.payment"), listOf<Pair<String?, String>>(null to app.t("sheet.payNone")) + PAYMENTS.map { it to app.paymentName(it) }, payment, Modifier.weight(1f)) { payment = it }
            if (book.accounts().isNotEmpty()) Box(Modifier.weight(1f)) { AccountSelect(app, accountId) { accountId = it } }
        }
        if (!moving) PersonPicker(app, income, personId) { personId = it }
        Field(app.t("sheet.note"), note, { note = it }, max = 200)
        if (moving) Muted(app.t("tr.help"))
        else if (suggested != null) Muted(app.t("sheet.suggested", "name" to nameOf(suggested)))
        if (!moving) ReceiptField(app, receiptId, { receiptId = it }) { busy = it }
        if (tx != null) Btn(app.t("sheet.duplicate"), small = true) { onDuplicate(tx) }
        if (twin != null) ErrorText(app.t("sc.twice", "amount" to app.money(twin.cents), "name" to twin.note.ifEmpty { app.categoryName(book.categories().firstOrNull { it.id == twin.categoryId }) }))
        ErrorText(error)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (transfer != null) Btn(app.t("common.delete"), danger = true) {
                app.edit { it.deleteTransfer(transfer.id) }
                app.toast = Toast(app.t("app.deleted")) { app.edit { it.restoreTransfer(transfer.id) } }
                onClose()
            }
            if (tx != null) Btn(app.t("common.delete"), danger = true) {
                app.edit { it.delete(tx.id) }
                app.toast = Toast(app.t("app.deleted")) { app.edit { it.restore(tx.id) } }
                onClose()
            }
            Spacer(Modifier.weight(1f))
            Btn(app.t("common.cancel"), onClick = onClose)
            Btn(app.t("common.save"), primary = true, enabled = !busy) {
                val cents = parseCents(amount)
                if (cents == null) {
                    error = app.t("sheet.amountInvalid")
                } else if (moving) {
                    val problem = app.edit { it.saveTransfer(transfer?.id, fromId, toId, cents, date, note) }
                    if (problem == null) onClose() else error = problem
                } else {
                    val main = TxInput(income, cents, effective, date, note, payment, accountId, receiptId, personId)
                    val split = parts.map { main.copy(categoryId = it.first, cents = parseCents(it.second) ?: 0L, receiptId = null) }
                    if (split.isNotEmpty() && (split.any { it.cents <= 0 } || rest <= 0)) {
                        error = app.t("sheet.splitInvalid")
                    } else {
                        val problem = app.edit {
                            if (split.isEmpty()) it.save(tx?.id, main) else it.saveSplit(listOf(main.copy(cents = rest)) + split)
                        }
                        if (problem == null) onClose() else error = problem
                    }
                }
            }
        }
    }
}

/** Apre una foto riducendola, se serve, a `side` punti di lato. */
internal fun decode(context: Context, uri: Uri, side: Int): Bitmap =
    if (android.os.Build.VERSION.SDK_INT >= 28) {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
            val long = maxOf(info.size.width, info.size.height)
            if (long > side) decoder.setTargetSize(info.size.width * side / long, info.size.height * side / long)
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
    } else {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, bounds) }
        val opts = BitmapFactory.Options().apply { inSampleSize = maxOf(1, maxOf(bounds.outWidth, bounds.outHeight) / side) }
        context.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, opts)!! }
    }

/** Riduce la foto a 1600 px di lato e la comprime in JPEG (senza i dati di posizione dell'originale). */
internal fun shrink(context: Context, uri: Uri): ByteArray {
    val bitmap = decode(context, uri, 1600)
    // Il server accetta foto fino a 700 KB: se serve si riduce ancora.
    var picture = bitmap
    while (true) {
        val out = ByteArrayOutputStream().also { picture.compress(Bitmap.CompressFormat.JPEG, 75, it) }.toByteArray()
        if (out.size <= 680 * 1024 || maxOf(picture.width, picture.height) < 600) return out
        picture = Bitmap.createScaledBitmap(picture, picture.width * 3 / 4, picture.height * 3 / 4, true)
    }
}

@Composable
private fun ReceiptField(app: AppState, id: String?, onChange: (String?) -> Unit, onBusy: (Boolean) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf("") }
    var shown by remember { mutableStateOf(false) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            onBusy(true)
            status = app.t("rx.busy")
            val saved = withContext(Dispatchers.Default) { runCatching { app.storage.saveReceipt(shrink(context, uri)) }.getOrNull() }
            if (saved != null) {
                onChange(saved)
                app.sync.receiptAdded(saved)
            }
            status = if (saved == null) app.t("rx.fail") else ""
            onBusy(false)
        }
    }
    Muted(app.t("rx.label"))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (id == null) Btn(app.t("rx.add"), small = true) { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
        else {
            Btn(app.t(if (shown) "rx.hide" else "rx.show"), small = true) { shown = !shown }
            Btn(app.t("rx.remove"), small = true) { onChange(null); shown = false }
        }
    }
    if (status.isNotEmpty()) Muted(status)
    if (shown && id != null) {
        var downloaded by remember(id) { mutableStateOf(false) }
        LaunchedEffect(id) {
            if (app.storage.readReceipt(id) == null) app.sync.downloadReceipt(id)?.let {
                app.storage.putReceipt(id, it)
                downloaded = true
            }
        }
        val image = remember(id, downloaded) { app.storage.readReceipt(id)?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }?.asImageBitmap() }
        if (image != null) Image(image, app.t("rx.label"), Modifier.fillMaxWidth().heightIn(max = 420.dp), contentScale = ContentScale.Fit)
        else Muted(app.tr("Foto non disponibile su questo telefono.", "Photo not available on this phone."))
    }
}
