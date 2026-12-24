package com.marcosbox.quattrino.data

const val SEED_HLC = "0000000000000-00000-seed"

private fun c(id: String, name: String, kind: String, icon: String, color: String) =
    Category("cat-$id", name, kind, icon, color, false, true)

private fun out(id: String, name: String, icon: String, color: String) = c(id, name, "expense", icon, color)
private fun inc(id: String, name: String, icon: String, color: String) = c(id, name, "income", icon, color)

/** Stessi id, nomi e colori della web app: i backup si uniscono senza doppioni. */
val DEFAULT_CATEGORIES = listOf(
    out("alimentari", "Alimentari", "🛒", "#2f9e44"),
    out("ristoranti", "Ristoranti e bar", "🍽️", "#d9480f"),
    out("trasporti", "Trasporti", "🚌", "#1c7ed6"),
    out("auto", "Auto e carburante", "🚗", "#364fc7"),
    out("casa", "Casa", "🏠", "#e8590c"),
    out("utenze", "Utenze", "💡", "#f08c00"),
    out("telefono", "Telefono e internet", "📱", "#0c8599"),
    out("salute", "Salute", "💊", "#e03131"),
    out("cura-persona", "Cura della persona", "💇", "#d6336c"),
    out("abbigliamento", "Abbigliamento", "👕", "#7048e8"),
    out("shopping", "Shopping", "🛍️", "#ae3ec9"),
    out("svago", "Svago", "🎬", "#9c36b5"),
    out("abbonamenti", "Abbonamenti", "🔁", "#4263eb"),
    out("sport", "Sport e benessere", "🏋️", "#2b8a3e"),
    out("viaggi", "Viaggi e vacanze", "✈️", "#1098ad"),
    out("istruzione", "Istruzione", "🎓", "#5f3dc4"),
    out("figli", "Figli", "🧸", "#f76707"),
    out("animali", "Animali", "🐾", "#a9690b"),
    out("regali", "Regali e donazioni", "🎁", "#c2255c"),
    out("assicurazioni", "Assicurazioni", "🛡️", "#495057"),
    out("tasse", "Tasse e imposte", "🏛️", "#868e96"),
    out("banca", "Banca e commissioni", "💳", "#6741d9"),
    out("tecnologia", "Tecnologia", "💻", "#1864ab"),
    out("altro-spese", "Altre spese", "📦", "#868e96"),
    inc("stipendio", "Stipendio", "💼", "#0b7285"),
    inc("bonus", "Bonus e premi", "🏆", "#e67700"),
    inc("rimborsi", "Rimborsi", "↩️", "#2f9e44"),
    inc("investimenti", "Investimenti e interessi", "📈", "#1971c2"),
    inc("vendite", "Vendite", "🤝", "#c2255c"),
    inc("regali-ricevuti", "Regali ricevuti", "🎉", "#ae3ec9"),
    inc("altre-entrate", "Altre entrate", "💰", "#5c940d"),
)
