package com.marcosbox.quattrino.data

import java.time.LocalDate

/** Movimenti come tabella tipizzata, comune a .xls, .ods e .odt (come nella web app). */
sealed interface ExportCell
data class TextCell(val text: String) : ExportCell
data class DateCell(val date: LocalDate) : ExportCell
data class AmountCell(val cents: Long) : ExportCell

class ExportTable(val header: List<String>, val rows: List<List<ExportCell>>) {
    /** Larghezza delle colonne, in caratteri. */
    val widths = listOf(12, 10, 24, 12, 18, 40, 18).take(header.size)
}

fun exportTable(
    txs: List<Tx>, header: String, income: String, expense: String,
    category: (String) -> String, payment: (String) -> String,
    person: ((Tx) -> String)? = null,
) = ExportTable(
    header.split(';'),
    txs.sortedWith(compareBy<Tx> { it.date }.thenBy { it.createdAt }).map { x ->
        listOf(
            DateCell(x.date), TextCell(if (x.income) income else expense), TextCell(category(x.categoryId)),
            AmountCell(if (x.income) x.cents else -x.cents), TextCell(x.payment?.let(payment) ?: ""), TextCell(x.note),
        ) + listOfNotNull(person?.let { TextCell(it(x)) })
    },
)
