package com.marcosbox.quattrino.data

import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

const val MAX_CENTS = 99_999_999_999L

/** Importo digitato a mano (come nella web app): virgola e punto solo per i decimali, niente migliaia. */
fun parseCents(input: String): Long? {
    val s = input.filterNot { it.isWhitespace() || it in "€$£" }
    val (whole, dec) = Regex("(\\d{1,12})(?:[.,](\\d{0,2}))?").matchEntire(s)?.destructured ?: return null
    val cents = whole.toLong() * 100 + dec.padEnd(2, '0').toLong()
    return cents.takeIf { it in 1..MAX_CENTS }
}

/** Importo letto da un file, dove le migliaia possono esserci: "1.234,56", "1.234" (= milleduecentotrentaquattro). */
fun parseFileCents(input: String): Long? {
    val s = input.filterNot { it.isWhitespace() || it in "€$£" }
    if (!Regex("\\d[\\d.,]*").matches(s)) return null
    val comma = s.lastIndexOf(',')
    val dot = s.lastIndexOf('.')
    var whole = s
    var dec = ""
    if (comma >= 0 && dot >= 0) {
        val i = maxOf(comma, dot)
        whole = s.substring(0, i).replace(".", "").replace(",", "")
        dec = s.substring(i + 1)
    } else if (comma >= 0) {
        if (s.count { it == ',' } > 1) return null
        whole = s.substring(0, comma)
        dec = s.substring(comma + 1)
    } else if (dot >= 0) {
        if (Regex("\\d{1,3}(\\.\\d{3})+").matches(s)) {
            whole = s.replace(".", "")
        } else {
            if (s.count { it == '.' } > 1) return null
            whole = s.substring(0, dot)
            dec = s.substring(dot + 1)
        }
    }
    if (!Regex("\\d{1,12}").matches(whole) || !Regex("\\d{0,2}").matches(dec)) return null
    val cents = whole.toLong() * 100 + dec.padEnd(2, '0').toLong()
    return cents.takeIf { it in 1..MAX_CENTS }
}

fun formatCents(cents: Long, currency: String = "EUR", locale: String = "it-IT"): String =
    NumberFormat.getCurrencyInstance(Locale.forLanguageTag(locale)).apply { this.currency = Currency.getInstance(currency) }
        .format(java.math.BigDecimal.valueOf(cents, 2))

/** Testo per il campo importo: 1250 -> "12,50". */
fun centsToInput(cents: Long): String {
    val a = kotlin.math.abs(cents)
    return "${if (cents < 0) "-" else ""}${a / 100},${(a % 100).toString().padStart(2, '0')}"
}

/** Saldo di partenza: accetta anche zero, vuoto e importi negativi. */
fun parseBalance(text: String): Long? {
    val raw = text.trim()
    val negative = raw.startsWith("-") || raw.startsWith("−")
    val body = if (negative) raw.drop(1).trim() else raw
    if (body.isEmpty() || Regex("0([.,]0{1,2})?").matches(body)) return 0
    val cents = parseCents(body) ?: return null
    return if (negative) -cents else cents
}
