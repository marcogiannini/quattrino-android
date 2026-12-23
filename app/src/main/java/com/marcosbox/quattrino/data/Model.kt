package com.marcosbox.quattrino.data

import java.time.LocalDate

data class Tx(
    val id: String,
    val income: Boolean,
    val cents: Long,
    val categoryId: String,
    val date: LocalDate,
    val note: String,
    val payment: String?,
    val createdAt: String,
)

data class Category(
    val id: String,
    val name: String,
    val kind: String,
    val icon: String,
    val color: String,
    val archived: Boolean,
) {
    fun fits(income: Boolean) = !archived && (kind == "both" || kind == if (income) "income" else "expense")
}

/** Elenco fisso, con gli stessi codici della web app. */
val PAYMENTS = linkedMapOf(
    "cash" to "Contanti", "debit" to "Bancomat", "credit" to "Carta di credito",
    "transfer" to "Bonifico", "direct-debit" to "Addebito", "wallet" to "Portafoglio digitale", "other" to "Altro",
)
