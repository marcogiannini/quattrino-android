package com.marcosbox.quattrino.data

import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.text.Normalizer
import java.time.LocalDate

/** Importazione ed esportazione CSV, con le stesse regole della web app. Il testo dei file è non fidato. */

const val MAX_IMPORT_BYTES = 5 * 1024 * 1024
const val MAX_IMPORT_ROWS = 20_000

data class Columns(val date: Int, val amount: Int, val type: Int?, val category: Int?, val note: Int?, val payment: Int?)
data class Table(
    val header: List<String>,
    val rows: List<List<String>>,
    val columns: Columns,
    /** Riga del file da cui viene ogni riga della tabella, quando non è la posizione più due (QIF). */
    val lines: List<Int>? = null,
)

fun parseCsv(input: String): List<List<String>> {
    val text = input.removePrefix("\uFEFF")
    val first = text.lineSequence().firstOrNull() ?: ""
    val delim = listOf(';', ',', '\t').maxByOrNull { d ->
        var quoted = false
        first.count { c -> if (c == '"') quoted = !quoted; c == d && !quoted }
    }!!
    val all = mutableListOf<List<String>>()
    var row = mutableListOf<String>()
    val field = StringBuilder()
    var quoted = false
    fun endField() { row.add(field.toString()); field.setLength(0) }
    fun endRow() {
        endField()
        if (!(row.size == 1 && row[0].isBlank())) all.add(row)
        row = mutableListOf()
    }
    var i = 0
    while (i < text.length && all.size <= MAX_IMPORT_ROWS + 1) {
        val c = text[i]
        if (quoted) {
            if (c != '"') field.append(c)
            else if (text.getOrNull(i + 1) == '"') { field.append('"'); i++ }
            else quoted = false
        } else if (c == '"' && field.isEmpty()) quoted = true
        else if (c == delim) endField()
        else if (c == '\n') endRow()
        else if (c == '\r') { if (text.getOrNull(i + 1) == '\n') i++; endRow() }
        else field.append(c)
        i++
    }
    if (field.isNotEmpty() || row.isNotEmpty()) endRow()
    return all
}

private fun norm(s: String) = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("[^a-z]"), "")

/** Cerca l'intestazione nelle prime righe (gli estratti conto hanno titoli sopra la tabella). */
fun findTable(rows: List<List<String>>): Table? {
    for (i in 0 until minOf(rows.size, 30)) {
        val header = rows[i].map { it.trim() }
        val names = header.map(::norm)
        fun find(vararg keys: String) = names.indexOfFirst { it in keys }.takeIf { it >= 0 }
        val date = find("data", "date", "giorno", "day", "fecha", "datum", "jour", "dia", "tag") ?: continue
        val amount = find("importo", "amount", "valore", "value", "totale", "total", "ammontare", "montant", "importe", "betrag", "cantidad", "summe") ?: continue
        val cols = Columns(
            date, amount, find("tipo", "type", "segno", "art", "typ"), find("categoria", "category", "categorie", "kategorie"),
            find("nota", "note", "notes", "descrizione", "description", "causale", "memo", "notiz", "descripcion", "libelle", "beschreibung", "verwendungszweck"),
            find("pagamento", "metodo", "metodopagamento", "payment", "paymentmethod", "method", "paiement", "moyendepaiement", "pago", "metododepago", "zahlung", "zahlungsart"),
        )
        return Table(header, rows.drop(i + 1), cols)
    }
    return null
}

private val PAYMENT_ALIASES = mapOf(
    "cash" to "contanti contante cash especes efectivo bargeld bar",
    "debit" to "bancomat debito cartadidebito debit debitcard pos cartededebit tarjetadedebito debitkarte eckarte",
    "credit" to "carta cartadicredito credito credit creditcard cartedecredit tarjetadecredito kreditkarte",
    "transfer" to "bonifico transfer banktransfer wire virement transferencia uberweisung",
    "direct-debit" to "addebito addebitodiretto rid sdd directdebit domiciliazione prelevement domiciliacion lastschrift",
    "wallet" to "paypal applepay googlepay satispay wallet portafoglio portafogliodigitale digitalwallet portefeuillenumerique monederodigital digitalegeldborse",
    "other" to "altro altrometodo other othermethod autremoyen otrometodo anderezahlungsart",
).flatMap { (code, words) -> words.split(' ').map { it to code } }.toMap()

fun parsePayment(raw: String): String? = PAYMENT_ALIASES[norm(raw)]

fun parseDate(raw: String, monthFirst: Boolean): LocalDate? {
    val s = raw.trim()
    fun make(y: Int, m: Int, d: Int) = runCatching { LocalDate.of(y, m, d) }.getOrNull()?.takeIf { y in 1900..9999 }
    Regex("(\\d{4})[-/.](\\d{1,2})[-/.](\\d{1,2})").matchEntire(s)?.let { val (y, m, d) = it.destructured; return make(y.toInt(), m.toInt(), d.toInt()) }
    val m = Regex("(\\d{1,2})[/.-](\\d{1,2})[/.-](\\d{2}|\\d{4})").matchEntire(s) ?: return null
    val (a, b, y) = m.destructured
    val year = y.toInt() + if (y.length == 2) 2000 else 0
    return if (monthFirst) make(year, a.toInt(), b.toInt()) else make(year, b.toInt(), a.toInt())
}

/** Importo con segno: "-12,50", "(12,50)", "12,50-", "+1.200,00". Restituisce (centesimi, negativo). */
fun parseSigned(raw: String): Pair<Long, Boolean>? {
    var s = raw.trim()
    var negative = false
    if (s.startsWith("(") && s.endsWith(")")) { negative = true; s = s.substring(1, s.length - 1) }
    s = s.replace(Regex("^[−–]"), "-")
    if (s.startsWith("-")) { negative = !negative; s = s.drop(1) } else if (s.startsWith("+")) s = s.drop(1)
    if (s.endsWith("-")) { negative = true; s = s.dropLast(1) }
    return parseFileCents(s)?.let { it to negative }
}

private val INCOME_WORDS = setOf("entrata", "entrate", "income", "credit", "credito", "accredito", "in", "+", "revenu", "revenus", "ingreso", "ingresos", "einnahme", "einnahmen")
private val EXPENSE_WORDS = setOf("uscita", "uscite", "spesa", "expense", "debit", "debito", "addebito", "out", "-", "dépense", "depense", "dépenses", "depenses", "gasto", "gastos", "ausgabe", "ausgaben")

/** Toglie l'apostrofo che l'esportazione mette davanti alle "formule". */
private fun unquote(s: String) = if (Regex("^'[=+\\-@\t\r].*").containsMatchIn(s)) s.drop(1) else s

data class ImportItem(val line: Int, val input: TxInput, val newCategory: String?, val duplicate: Boolean)
/** Categoria del file che non corrisponde a nessuna di Quattrino. */
data class UnmatchedCategory(val name: String, val income: Boolean, val count: Int) { val key get() = mappingKey(name, income) }
data class ImportPlan(
    val items: List<ImportItem>, val errors: List<Pair<Int, String>>, val newCategories: List<Pair<String, Boolean>>, val truncated: Boolean,
    /** Categorie non riconosciute, comprese quelle abbinate a mano. */
    val unmatched: List<UnmatchedCategory> = emptyList(),
)

fun mappingKey(name: String, income: Boolean) = "$income|${name.trim().lowercase()}"

/** Un foglio o una tabella del file; per CSV e QIF ce n'è una sola, senza nome. `table` è nullo se mancano data o importo. */
class ImportSource(val name: String, val table: Table?, val qif: Qif? = null)

/** Riconosce il formato dal contenuto (non dal nome) e riduce ogni file alla stessa tabella. */
fun readImportFile(bytes: ByteArray): List<ImportSource> {
    val sheets = when {
        isOdf(bytes) -> readOdf(bytes)
        isXlsx(bytes) -> readXlsx(bytes)
        isLegacyXls(bytes) -> readXls(bytes)
        else -> null
    }
    if (sheets != null) return sheets.map { ImportSource(it.name, findTable(it.rows)) }
    val text = decodeText(bytes)
    if (isQif(text)) return parseQif(text).let { listOf(ImportSource("", it.table, it)) }
    return listOf(ImportSource("", findTable(parseCsv(text))))
}

/** UTF-8 se valido, altrimenti Windows-1252 (tipico degli estratti conto). */
private fun decodeText(bytes: ByteArray): String = try {
    Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString()
} catch (e: java.nio.charset.CharacterCodingException) {
    String(bytes, charset("windows-1252"))
}

/**
 * `aliases`: altri nomi accettati per le categorie predefinite (nome → id).
 * `mapping`: abbinamenti scelti dall'utente per le categorie non riconosciute (mappingKey → id).
 */
fun planImport(
    table: Table,
    categories: List<Category>,
    existing: List<Tx>,
    monthFirst: Boolean,
    createCategories: Boolean,
    aliases: Map<String, String> = emptyMap(),
    mapping: Map<String, String> = emptyMap(),
): ImportPlan {
    val active = categories.filter { !it.archived }
    val names = active.map { it.name.trim().lowercase() to it } +
        aliases.mapNotNull { (name, id) -> active.firstOrNull { it.id == id }?.let { name.lowercase() to it } }
    fun key(date: LocalDate, income: Boolean, cents: Long, cat: String, note: String) = "$date|$income|$cents|$cat|$note"
    val seen = HashMap<String, Int>()
    for (t in existing) key(t.date, t.income, t.cents, t.categoryId, t.note).let { seen[it] = (seen[it] ?: 0) + 1 }

    val items = mutableListOf<ImportItem>()
    val errors = mutableListOf<Pair<Int, String>>()
    val fresh = LinkedHashMap<String, Pair<String, Boolean>>()
    val unmatched = LinkedHashMap<String, UnmatchedCategory>()
    table.rows.take(MAX_IMPORT_ROWS).forEachIndexed { i, row ->
        val line = table.lines?.getOrNull(i) ?: (i + 2)
        val cols = table.columns
        fun cell(c: Int?) = c?.let { row.getOrNull(it) }?.trim() ?: ""
        if (row.all { it.isBlank() }) return@forEachIndexed
        val date = parseDate(cell(cols.date), monthFirst) ?: run { errors += line to "date"; return@forEachIndexed }
        val amount = parseSigned(cell(cols.amount)) ?: run { errors += line to if (cell(cols.amount).isEmpty()) "missing" else "amount"; return@forEachIndexed }
        val word = cell(cols.type).lowercase()
        val income = when {
            word.isEmpty() -> !amount.second
            word in INCOME_WORDS -> true
            word in EXPENSE_WORDS -> false
            else -> { errors += line to "type"; return@forEachIndexed }
        }
        val note = unquote(cell(cols.note))
        if (note.length > 200) { errors += line to "note"; return@forEachIndexed }
        val wanted = unquote(cell(cols.category))
        var found = names.firstOrNull { it.first == wanted.lowercase() && it.second.suits(income) }?.second
        if (found == null && wanted.isNotEmpty()) {
            val k = mappingKey(wanted, income)
            unmatched[k] = unmatched[k]?.let { it.copy(count = it.count + 1) } ?: UnmatchedCategory(wanted, income, 1)
            found = active.firstOrNull { it.id == mapping[k] && it.suits(income) }
        }
        var id = found?.id
        var create: String? = null
        if (id == null && wanted.isNotEmpty() && createCategories && wanted.length <= 40) {
            create = wanted
            fresh.getOrPut("$income|${wanted.lowercase()}") { wanted to income }
        } else if (id == null) {
            val fallback = if (income) "cat-altre-entrate" else "cat-altro-spese"
            id = (active.firstOrNull { it.id == fallback } ?: active.firstOrNull { it.suits(income) })?.id
                ?: run { errors += line to "category"; return@forEachIndexed }
        }
        var duplicate = false
        if (id != null) {
            val k = key(date, income, amount.first, id, note)
            val n = seen[k] ?: 0
            if (n > 0) { duplicate = true; seen[k] = n - 1 }
        }
        items += ImportItem(line, TxInput(income, amount.first, id ?: "", date, note, parsePayment(cell(cols.payment))), create, duplicate)
    }
    return ImportPlan(items, errors, fresh.values.toList(), table.rows.size > MAX_IMPORT_ROWS, unmatched.values.toList())
}

/** Applica il piano tutto o niente: restituisce il registro aggiornato e quanti movimenti ha aggiunto. */
fun commitImport(book: Book, plan: ImportPlan, skipDuplicates: Boolean): Pair<Book, Int> {
    val next = book.copy()
    val chosen = plan.items.filter { !(skipDuplicates && it.duplicate) }
    val created = HashMap<String, String>()
    var added = 0
    for (item in chosen) {
        var input = item.input
        if (item.newCategory != null) {
            val key = "${input.income}|${item.newCategory.lowercase()}"
            val id = created.getOrPut(key) { next.addCategory(item.newCategory, if (input.income) "income" else "expense") }
            input = input.copy(categoryId = id)
        }
        next.save(null, input)
        added++
    }
    return next to added
}

/** CSV per Excel italiano: ";", decimali con virgola, BOM. Le "formule" nel testo vengono neutralizzate. */
fun toCsv(
    txs: List<Tx>,
    header: String,
    incomeWord: String,
    expenseWord: String,
    categoryName: (String) -> String,
    paymentName: (String) -> String,
    /** Nome della persona di un movimento; nullo se non si usano le persone (la colonna allora non c'è). */
    person: ((Tx) -> String)? = null,
): String {
    fun quote(v: String) = if (v.any { it in "\";\n\r" }) "\"${v.replace("\"", "\"\"")}\"" else v
    fun text(v: String) = quote(if (v.isNotEmpty() && v[0] in "=+-@\t\r") "'$v" else v)
    val lines = txs.sortedWith(compareBy<Tx> { it.date }.thenBy { it.createdAt }).map {
        (listOf(
            it.date.toString(), if (it.income) incomeWord else expenseWord, text(categoryName(it.categoryId)),
            centsToInput(if (it.income) it.cents else -it.cents), it.payment?.let(paymentName) ?: "", text(it.note),
        ) + listOfNotNull(person?.let { p -> text(p(it)) })).joinToString(";")
    }
    return "\uFEFF" + (listOf(header) + lines).joinToString("\r\n") + "\r\n"
}
