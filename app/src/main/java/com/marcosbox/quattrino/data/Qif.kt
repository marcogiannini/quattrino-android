package com.marcosbox.quattrino.data

/**
 * Importazione QIF (Quicken e programmi compatibili: GnuCash, HomeBank, Money Manager EX…), come nella web app.
 * Il file diventa una tabella come quella dei CSV: validazione, categorie, doppioni e anteprima sono gli stessi.
 */
class Qif(
    val table: Table,
    /** Conto di ogni riga (vuoto se il file non lo dice). */
    val accounts: List<String>,
    /** Vero se le date sono mese/giorno, falso se giorno/mese, nullo se sono tutte ambigue. */
    val monthFirst: Boolean?,
    val transfers: Int,
    val zero: Int,
    val investments: Int,
) {
    /** Il nome del conto, se serve: qualche riga è senza nota. */
    val accountName: String? = accounts.withIndex().firstOrNull { (i, a) -> a.isNotEmpty() && table.rows[i][3].isEmpty() }?.value

    /** Usa il nome del conto come nota nelle righe che non ne hanno una. */
    fun withAccountNotes(): Table =
        table.copy(rows = table.rows.mapIndexed { i, r -> if (r[3].isEmpty()) r.take(3) + accounts[i].take(200) else r })
}

fun isQif(text: String) = Regex("^\\uFEFF?\\s*!(type|account|option|clear)\\b", RegexOption.IGNORE_CASE).containsMatchIn(text)

private val ZERO = Regex("[-+]?0+([.,]0*)?")

/** Porta le varianti di Quicken ("1/15'26", "1/ 5/26", "12/31/98") a una data con l'anno completo. */
fun normalizeQifDate(raw: String): String {
    val s = raw.filterNot { it.isWhitespace() }
    val (a, b, sep, y) = Regex("(\\d{1,2})[/.-](\\d{1,2})(['/.-])(\\d{1,4})").matchEntire(s)?.destructured ?: return s
    // L'apostrofo indica gli anni dal 2000; senza, due cifre alte sono del Novecento.
    val year = y.toInt() + if (y.length > 2) 0 else if (sep != "'" && y.toInt() >= 70) 1900 else 2000
    return "$a/$b/$year"
}

fun parseQif(input: String): Qif {
    class Split(val category: String, var memo: String = "", var amount: String = "")

    val rows = mutableListOf<List<String>>()
    val lines = mutableListOf<Int>()
    val accounts = mutableListOf<String>()
    var transfers = 0
    var zero = 0
    var investments = 0
    var first = 0
    var second = 0

    var section = "other"
    var account = ""
    var start = 0
    val fields = HashMap<Char, String>()
    val splits = mutableListOf<Split>()

    fun add(date: String, amount: String, category: String, note: String) {
        if (Regex("^\\[.*]").containsMatchIn(category)) transfers++
        else if (ZERO.matches(amount)) zero++
        else {
            rows += listOf(date, amount, category, note)
            lines += start
            accounts += account
        }
    }
    fun cents(s: String): Long? = if (ZERO.matches(s)) 0 else parseSigned(s)?.let { (c, negative) -> if (negative) -c else c }
    fun flush() {
        if (fields.isEmpty() && splits.isEmpty()) return
        when (section) {
            "account" -> account = fields['N'] ?: ""
            "invest" -> investments++
            "tx" -> {
                val date = normalizeQifDate(fields['D'] ?: "")
                Regex("^(\\d{1,2})/(\\d{1,2})/").find(date)?.let {
                    first = maxOf(first, it.groupValues[1].toInt())
                    second = maxOf(second, it.groupValues[2].toInt())
                }
                val amount = fields['T'] ?: fields['U'] ?: ""
                val payee = fields['P'] ?: ""
                val memo = fields['M'] ?: ""
                fun note(m: String) = listOf(payee, m).filter { it.isNotEmpty() }.distinct().joinToString(" — ")
                // Si divide solo se le parti fanno il totale: altrimenti si tiene il movimento intero.
                val parts = splits.map { cents(it.amount) }
                if (parts.isNotEmpty() && null !in parts && parts.sumOf { it!! } == cents(amount)) {
                    for (s in splits) add(date, s.amount, s.category, note(s.memo.ifEmpty { memo }))
                } else add(date, amount, fields['L'] ?: splits.firstOrNull()?.category ?: "", note(memo))
            }
        }
        fields.clear()
        splits.clear()
    }

    input.removePrefix("\uFEFF").split(Regex("\r\n|\n|\r")).forEachIndexed { i, raw ->
        val line = raw.trim()
        when {
            line.isEmpty() -> Unit
            line[0] == '!' -> {
                flush()
                val h = line.drop(1).lowercase()
                section = when {
                    Regex("^account\\b").containsMatchIn(h) -> "account"
                    Regex("^type:\\s*(bank|cash|ccard|oth [al])\\b").containsMatchIn(h) -> "tx"
                    Regex("^type:\\s*(invst|port)\\b").containsMatchIn(h) -> "invest"
                    h.startsWith("type:") -> "other"
                    else -> section
                }
            }
            line == "^" -> flush()
            else -> {
                if (fields.isEmpty() && splits.isEmpty()) start = i + 1
                val value = line.drop(1).trim()
                when {
                    line[0] == 'S' -> splits += Split(value)
                    line[0] == 'E' && splits.isNotEmpty() -> splits.last().memo = value
                    line[0] == '$' && splits.isNotEmpty() -> splits.last().amount = value
                    else -> fields.putIfAbsent(line[0], value)
                }
            }
        }
    }
    flush()

    val table = Table(listOf("Data", "Importo", "Categoria", "Nota"), rows, Columns(0, 1, null, 2, 3, null), lines)
    return Qif(table, accounts, if (first > 12) false else if (second > 12) true else null, transfers, zero, investments)
}
