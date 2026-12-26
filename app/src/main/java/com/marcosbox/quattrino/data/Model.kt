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
    val accountId: String? = null,
    val receiptId: String? = null,
    val recurringId: String? = null,
    val personId: String? = null,
)

/** Ciò che l'utente scrive in un movimento. */
data class TxInput(
    val income: Boolean,
    val cents: Long,
    val categoryId: String,
    val date: LocalDate,
    val note: String = "",
    val payment: String? = null,
    val accountId: String? = null,
    val receiptId: String? = null,
    val personId: String? = null,
)

data class Category(
    val id: String,
    val name: String,
    val kind: String,
    val icon: String,
    val color: String,
    val archived: Boolean,
    val builtin: Boolean = false,
) {
    fun fits(income: Boolean) = !archived && suits(income)
    fun suits(income: Boolean) = kind == "both" || kind == if (income) "income" else "expense"
}

data class Account(val id: String, val name: String, val openingCents: Long, val since: LocalDate)

data class Transfer(val id: String, val fromId: String, val toId: String, val cents: Long, val date: LocalDate, val note: String, val updatedAt: String)

data class Goal(val id: String, val name: String, val targetCents: Long, val savedCents: Long, val due: LocalDate?)

data class Rule(
    val id: String,
    val income: Boolean,
    val cents: Long,
    val categoryId: String,
    val note: String,
    val frequency: String,
    val start: LocalDate,
    val end: LocalDate?,
    val payment: String? = null,
    val accountId: String? = null,
    val personId: String? = null,
)

/** Persona della famiglia: un'etichetta sui movimenti, non un account. */
data class Person(val id: String, val name: String, val color: String)

/** Persona speciale per le spese comuni: esiste sempre, non è un record. */
const val SHARED_PERSON = "shared"

/** categoryId nullo = tutte le uscite del mese. */
data class Budget(val categoryId: String?, val cents: Long)

/** Codici dei metodi di pagamento, gli stessi della web app. */
val PAYMENTS = listOf("cash", "debit", "credit", "transfer", "direct-debit", "wallet", "other")
val FREQUENCIES = listOf("weekly", "monthly", "yearly")
