package com.marcosbox.quattrino.data

import java.text.Normalizer

private fun clean(s: String): String = Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{M}"), "").lowercase()
private fun words(s: String): Set<String> = clean(s).split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length >= 3 }.toSet()

/**
 * Categoria proposta per una descrizione, imparata dai movimenti passati (stessa regola della web app).
 * `txs` va dal più recente al più vecchio: a parità di punteggio vince la categoria usata più di recente.
 */
fun suggestCategory(note: String, income: Boolean, txs: List<Tx>, allowed: Set<String>): String? {
    val full = clean(note).trim()
    val wanted = words(note)
    if (wanted.isEmpty()) return null
    val score = LinkedHashMap<String, Int>()
    for (x in txs) {
        if (x.income != income || x.note.isEmpty() || x.categoryId !in allowed) continue
        val points = if (clean(x.note).trim() == full) 100 else words(x.note).count { it in wanted }
        if (points > 0) score[x.categoryId] = (score[x.categoryId] ?: 0) + points
    }
    return score.entries.maxByOrNull { it.value }?.key
}
