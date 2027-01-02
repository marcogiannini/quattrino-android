package com.marcosbox.quattrino.scan

import java.text.Normalizer
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Ciò che si ricava da uno scontrino. `sure`: almeno due righe indicano lo stesso totale. `pay`: "card", "cash" o nullo. */
class Receipt(val total: Int?, val sure: Boolean, val candidates: List<Int>, val date: String?, val pay: String?, val shop: String?, val lines: List<String>, val score: Int, val slip: Boolean = false, val refused: Boolean = false) {
    /** Rileggere la foto non aggiungerebbe nulla: su una ricevuta POS l'importo compare una volta sola. */
    val complete get() = sure || slip && total != null
}

private fun lev(a: String, b: String): Int {
    val d = IntArray(b.length + 1) { it }
    for (i in 1..a.length) {
        var p = d[0]; d[0] = i
        for (j in 1..b.length) { val q = d[j]; d[j] = min(min(d[j] + 1, d[j - 1] + 1), p + if (a[i - 1] == b[j - 1]) 0 else 1); p = q }
    }
    return d[b.length]
}

private fun norm(s: String) = Normalizer.normalize(s.uppercase(), Normalizer.Form.NFD).replace(Regex("[^A-Z0-9 ]"), "").replace(Regex(" +"), " ").trim()

/** Cerca `key` nella riga tollerando qualche lettera sbagliata. */
fun like(line: String, key: String, tol: Double = .25): Boolean {
    val l = norm(line).replace(" ", ""); val k = key.replace(" ", "")
    val limit = (k.length * tol).toInt()
    for (i in 0..max(0, l.length - k.length + 2)) for (n in k.length - 1..k.length + 1)
        if (lev(l.substring(min(i, l.length), min(i + n, l.length)), k) <= limit) return true
    return false
}

private class Row(val t: String, val y: Float)

private fun rows(words: List<Word>): List<Row> {
    if (words.isEmpty()) return emptyList()
    val h = words.map { it.y1 - it.y0 }.sorted()[words.size / 2]
    fun mid(w: Word) = (w.y0 + w.y1) / 2
    val out = ArrayList<ArrayList<Word>>()
    for (w in words.sortedBy { it.x0 }) {
        var r: ArrayList<Word>? = null; var best = Float.MAX_VALUE
        for (q in out) {
            val l = q.last()
            if (w.x0 < l.x1 - h) continue
            // Si segue la pendenza della riga, per le foto un po' storte.
            val slope = if (q.size > 2) (mid(l) - mid(q[0])) / max(1f, l.x0 - q[0].x0) else 0f
            val d = abs(mid(l) + slope * (w.x0 - l.x0) - mid(w))
            if (d < h * .6f && d < best) { best = d; r = q }
        }
        if (r != null) r.add(w) else out.add(arrayListOf(w))
    }
    return out.map { r -> Row(r.joinToString(" ") { it.t }, r.map(::mid).average().toFloat()) }.sortedBy { it.y }
}

private val GAP = Regex("""(\d)\s*([.,])\s*(\d)""")
private val AMOUNT = Regex("""(?<![\d.,\-/:])(\d{1,3}(?:[.]\d{3})+|\d{1,5})[.,](\d{2})(?![\d%.,\-/]|\s*%)""")
private val DATE = Regex("""(?<!\d)(\d{2})\s*[-/.]?\s*(\d{2})\s*[-/.]\s*(20\d{2}|\d{2}(?!\d))""")
private val NOT_SHOP = Regex("""P\.? ?IVA|TEL|^VIA |^PIAZZA """, RegexOption.IGNORE_CASE)

private val TOTAL = Regex("^TOTALE\\b")
private val NOT_TOTAL = Regex("SCONT|RISPARM|ARTICOL|PEZZI|PUNTI|IVA|IMPONIBIL|PARZIAL")
private val CARD = Regex("^(CARTA|CARTE|BANCOMAT|PAGOBANCOMAT|MASTERCARD|VISA|MAESTRO|BANCONOTA ELETTR|POS|SATISPAY)\\b")
private val CASH = Regex("^CONTANT[IE]\\b")

private val SLIP = listOf(Regex("TRANSAZIONE"), Regex("^ACQUISTO"), Regex("\\bSTAN\\b"), Regex("\\bTML\\b|\\bTID\\b"), Regex("^AIIC\\b"), Regex("^AUT ?\\d|\\bAUT\\b"), Regex("BANCOMAT|MASTERCARD|\\bVISA\\b|MAESTRO"))
private val SLIP_AMOUNT = Regex("^(IMPORTO|TOTALE|EURO?)\\b")
// Pagamento non riuscito o annullato: non è una spesa.
private val REFUSED = Regex("NEGATA|RIFIUTATA|NON ESEGUITA|NON AUTORIZZATA|ANNULLATA|STORNO")

/**
 * Le righe d'intestazione, senza le scritte che stanno di fianco allo scontrino (tastiera, fogli, confezioni):
 * si tiene solo ciò che è in colonna con "Documento commerciale", più mezza larghezza per lato.
 */
private fun header(words: List<Word>): List<String> {
    fun isTitle(l: String) = like(l, "DOCUMENTO COMMERCIALE", .35) || like(l, "DI VENDITA O PRESTAZIONE", .35)
    val titles = words.filter { isTitle(it.t) }
    val column = if (titles.isEmpty()) words else {
        val x0 = titles.minOf { it.x0 }; val x1 = titles.maxOf { it.x1 }
        val margin = (x1 - x0) / 2
        words.filter { it.x1 > x0 - margin && it.x0 < x1 + margin }
    }
    val t = rows(column).map { it.t }
    return t.take(max(0, t.indexOfFirst { isTitle(it) || like(it, "DESCRIZIONE") }))
}

fun amounts(t: String): List<Int> = AMOUNT.findAll(GAP.replace(t, "$1$2$3")).map { it.groupValues[1].replace(".", "").toInt() * 100 + it.groupValues[2].toInt() }.toList()

fun parse(words: List<Word>, today: String): Receipt {
    val t = rows(words).map { it.t }
    fun find(k: String, tol: Double = .25) = t.indexOfFirst { like(it, k, tol) }
    fun value(i: Int) = if (i < 0) null else amounts(t[i]).lastOrNull()?.takeIf { it > 0 }
    val iTot = find("TOTALE COMPLESSIVO"); val iE = find("PAGAMENTO ELETTRONICO"); val iC = find("PAGAMENTO CONTANTE")
    val change = find("RESTO", .0) >= 0
    val strict = listOfNotNull(value(find("TOTALE COMPLESSIVO", .3)), value(find("IMPORTO PAGATO")), value(iE), if (!change) value(iC) else null)
    // Diverse catene scrivono solo "TOTALE" e "Carta" o "Contanti": valgono se le righe del modello standard non bastano.
    val loose = t.filter { l ->
        val n = norm(l)
        TOTAL.containsMatchIn(n) && !NOT_TOTAL.containsMatchIn(n) || CARD.containsMatchIn(n) || !change && CASH.containsMatchIn(n)
    }.mapNotNull { l -> amounts(l).lastOrNull()?.takeIf { it > 0 } }
    fun winner(v: List<Int>) = v.distinct().maxByOrNull { x -> v.count { it == x } }
    fun agreed(v: List<Int>) = winner(v)?.let { w -> v.count { it == w } >= 2 && v.distinct().none { x -> x != w && v.count { it == x } == v.count { it == w } } } ?: false
    val votes = if (agreed(strict)) strict else strict + loose
    val top = winner(votes)
    val sure = agreed(votes)
    val date = t.firstNotNullOfOrNull { l ->
        DATE.find(l)?.let { m ->
            val (d, mo, y) = m.destructured
            val iso = "${if (y.length == 2) "20$y" else y}-$mo-$d"
            iso.takeIf { runCatching { LocalDate.parse(it) }.isSuccess && it <= today && it > "2015" }
        }
    }
    // Alcune casse stampano sempre le due righe, con 0,00 su quella non usata.
    fun used(i: Int) = i >= 0 && amounts(t[i]).lastOrNull() != 0
    val pay = if (used(iE) && !used(iC)) "card" else if (used(iC) && !used(iE)) "cash" else {
        fun paid(r: Regex) = t.any { l -> r.containsMatchIn(norm(l)) && amounts(l).any { it > 0 } }
        val card = paid(CARD); val cash = paid(CASH)
        if (card && !cash) "card" else if (cash && !card) "cash" else null
    }
    val doc = find("DOCUMENTO COMMERCIALE")
    val shop = header(words).firstOrNull { l -> norm(l).count { it in 'A'..'Z' } >= 4 && !NOT_SHOP.containsMatchIn(l) }
    val keys = listOf("TOTALE COMPLESSIVO", "IMPORTO PAGATO", "DOCUMENTO COMMERCIALE", "DI CUI IVA", "DESCRIZIONE").count { k -> find(k) >= 0 }
    val score = keys * 2 + (if (sure) 5 else 0) + (if (date != null) 2 else 0) + (if (pay != null) 1 else 0) + (if (doc >= 0 && iTot > doc) 6 else 0)
    if (doc < 0 && find("DI VENDITA O PRESTAZIONE") < 0 && !sure) {
        val n = t.map(::norm)
        if (SLIP.count { r -> n.any { r.containsMatchIn(it) } } >= 3) {
            val refused = n.any { REFUSED.containsMatchIn(it) }
            val found = if (refused) emptyList() else t.filterIndexed { i, _ -> SLIP_AMOUNT.containsMatchIn(n[i]) }.mapNotNull { l -> amounts(l).lastOrNull()?.takeIf { it > 0 } }.distinct()
            // Il negozio sta sotto "ACQUISTO"; sopra ci sono la banca e il circuito.
            val name = t.drop(n.indexOfFirst { it.startsWith("ACQUISTO") } + 1).firstOrNull { l -> norm(l).count { it in 'A'..'Z' } >= 4 && !NOT_SHOP.containsMatchIn(l) }
            return Receipt(found.singleOrNull(), false, found, date, "card", name, t, 8, slip = true, refused = refused)
        }
    }
    return Receipt(top, sure, votes.distinct(), date, pay, shop, t, score)
}
