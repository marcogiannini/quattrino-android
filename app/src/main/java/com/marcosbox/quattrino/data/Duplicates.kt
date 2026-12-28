package com.marcosbox.quattrino.data

/**
 * Doppioni: voci con identificativo diverso ma stesso contenuto (tipo, importo, data, nota e nome della
 * categoria), come nella web app. `extra` sono gli id proposti per l'eliminazione: metà del gruppo,
 * così due spese uguali e vere, raddoppiate, restano due. Voci uguali su conti diversi sono movimenti diversi;
 * una voce senza conto può essere la copia di una che ce l'ha.
 */
data class DuplicateGroup<T>(val items: List<T>, val extra: List<String>)

private fun <T> group(list: List<T>, key: (T) -> Any, rank: (T) -> String, id: (T) -> String): List<DuplicateGroup<T>> =
    list.groupBy(key).values.filter { it.size > 1 }.map { same ->
        val sorted = same.sortedBy(rank)
        DuplicateGroup(sorted, sorted.takeLast(sorted.size / 2).map(id))
    }

private fun categoryNames(categories: List<Category>) = categories.associate { it.id to it.name.trim().lowercase() }

fun duplicateTransactions(list: List<Tx>, categories: List<Category>): List<DuplicateGroup<Tx>> {
    val names = categoryNames(categories)
    fun key(x: Tx) = listOf(x.income, x.cents, x.date, x.note.trim().lowercase(), names[x.categoryId] ?: x.categoryId, x.personId ?: "")
    val accounts = list.filter { it.accountId != null }.groupBy(::key).mapValues { (_, same) -> same.map { it.accountId }.toSet() }
    return group(
        list,
        { x -> key(x).let { if ((accounts[it]?.size ?: 0) > 1) it + (x.accountId ?: "") else it } },
        // Prima (quindi conservate) le voci con scontrino, poi quelle con il conto, poi le più vecchie.
        { "${if (it.receiptId != null) 0 else 1}|${if (it.accountId != null) 0 else 1}|${it.createdAt}|${it.id}" },
        { it.id },
    ).sortedByDescending { it.items[0].date }
}

fun duplicateRules(list: List<Rule>, categories: List<Category>): List<DuplicateGroup<Rule>> {
    val names = categoryNames(categories)
    return group(
        list,
        { listOf(it.income, it.cents, it.frequency, it.start, it.note.trim().lowercase(), names[it.categoryId] ?: it.categoryId) },
        { it.id },
        { it.id },
    )
}
