package com.marcosbox.quattrino.data

import java.text.Normalizer

/**
 * Proposta di abbinamento tra una categoria di un altro programma ("Abitazione:Telefono") e una di Quattrino.
 * È solo un suggerimento: l'utente lo vede e lo può cambiare prima di importare.
 * Stesse parole della web app, nelle cinque lingue; l'asterisco vale "comincia con".
 */
private val WORDS = listOf(
    "stipendio" to "stipend* salar* paycheck wages lohn gehalt nomina sueldo",
    "rimborsi" to "rimbors* refund* reimburs* rembours* reembols* erstattung*",
    "investimenti" to "investiment* interess* dividend* interest investment* invers* zinsen",
    "telefono" to "telefon* phone telephone cell* mobile mobil* internet adsl fibra",
    "utenze" to "elettric* luce gas acqua bollett* utenz* riscaldament* electric* water utilit* heating eau electricid* agua strom wasser heizung nebenkosten",
    "auto" to "carburant* benzina gasolio diesel fuel gasoline petrol auto automobil* car veicol* vehicle parchegg* parking kraftstoff tanken benzin coche combustible gasolina voiture essence",
    "alimentari" to "aliment* spesa supermercat* grocer* food lebensmittel supermarkt* supermarche courses comida",
    "ristoranti" to "ristorant* bar pizzeri* restaurant* dining caffe cafe gaststatte*",
    "trasporti" to "trasport* treno autobus metro taxi transport* train bus transit bahn",
    "salute" to "salute medic* farmac* dottor* dentist* health doctor pharmac* sante arzt apotheke gesundheit salud",
    "assicurazioni" to "assicura* insurance assurance* seguro* versicherung*",
    "tasse" to "tass* impost* tax* f24 imu tari impot* impuesto* steuer*",
    "banca" to "banc* commission* bank* fee* banque* gebuhr*",
    "abbonamenti" to "abbonament* subscription* abonnement* suscripcion* abo",
    "abbigliamento" to "abbigliament* vestit* scarpe cloth* vetement* ropa kleidung",
    "istruzione" to "istruzione scuola libri education school books ecole escuela schule bildung",
    "figli" to "figli bambin* child* kids enfant* hijos kinder",
    "animali" to "animal* veterinar* pet pets haustier*",
    "regali" to "regal* donazion* gift* donation* charity cadeau* geschenk*",
    "viaggi" to "viagg* vacanz* hotel travel vacation* holiday* voyage* viaje* reise*",
    "sport" to "sport* palestra gym fitness",
    "svago" to "svago cinema tempo hobby divertiment* entertainment leisure ocio loisir* freizeit",
    "tecnologia" to "tecnolog* informatic* computer elettronic* electronics software",
    "casa" to "casa affitto mutuo condomini* abitazion* mobili home house rent mortgage household maison loyer hogar alquiler haus wohnung miete",
)

private fun plain(s: String) = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("[\\u0300-\\u036f]"), "")

fun guessCategory(name: String, income: Boolean, categories: List<Category>, aliases: Map<String, String> = emptyMap()): String? {
    val active = categories.filter { it.fits(income) }
    val ids = active.map { it.id }.toSet()
    val byName = aliases.filterValues { it in ids }.mapKeys { plain(it.key.trim()) } + active.associate { plain(it.name.trim()) to it.id }
    // Prima la sottocategoria, più precisa, poi quella che la contiene.
    for (part in name.split(':').reversed()) {
        val p = plain(part.trim())
        byName[p]?.let { return it }
        val tokens = p.split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }
        for ((id, words) in WORDS) {
            if ("cat-$id" !in ids) continue
            if (words.split(' ').any { w -> if (w.endsWith('*')) tokens.any { it.startsWith(w.dropLast(1)) } else w in tokens }) return "cat-$id"
        }
    }
    return null
}
