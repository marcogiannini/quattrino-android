package com.marcosbox.quattrino.data

import org.json.JSONException
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.UUID

/** `loser` è la versione scartata. */
data class Conflict(val table: String, val id: String, val loser: JSONObject, val remoteWon: Boolean, val key: String)

/** Valida i dati arrivati dal server o da Drive. */
fun parseRemoteDocument(text: String): JSONObject = try {
    validate(JSONObject(text).getJSONObject("snapshot"))
} catch (e: JSONException) {
    throw BookException("backup-corrupt")
}

/** Errore da mostrare all'utente: `code` diventa un messaggio nella sua lingua. */
class BookException(val code: String) : Exception(code)

internal val TABLES = listOf("transactions", "categories", "budgets", "recurring", "accounts", "transfers", "goals", "people")
private val ID = Regex("[A-Za-z0-9_-]{1,100}")
private val HLC = Regex("(\\d{13})-(\\d{5})-[A-Za-z0-9]+")
private val COLOR = Regex("#[0-9a-fA-F]{6}")
private val CATEGORY_COLORS = listOf("#2f9e44", "#1c7ed6", "#e8590c", "#e03131", "#9c36b5", "#f08c00", "#0b7285", "#5c940d", "#c2255c", "#5f3dc4", "#868e96")

private fun JSONObject.text(key: String): String? = if (has(key) && !isNull(key)) getString(key).ifEmpty { null } else null

/**
 * Il registro: lo stesso formato dati (schema 5) della web app, tenuto come JSON.
 * Le modifiche seguono le regole della web app, così i backup si uniscono senza doppioni.
 */
class Book(private var snapshot: JSONObject, private val device: String, private val now: () -> Long = System::currentTimeMillis) {

    companion object {
        fun empty(device: String, now: () -> Long = System::currentTimeMillis): Book {
            val s = JSONObject().put("schema", 5)
            TABLES.forEach { s.put(it, JSONObject()) }
            s.put("settings", JSONObject().put("currency", "EUR").put("locale", "it-IT").put("updatedAt", SEED_HLC))
            return Book(s, device, now).also { it.seed() }
        }

        fun parse(text: String, device: String, now: () -> Long = System::currentTimeMillis): Book =
            Book(validate(JSONObject(text)), device, now).also { it.seed() }

        /** Legge un backup (già decifrato) e restituisce lo snapshot validato. */
        fun readBackup(text: String): JSONObject = try {
            val doc = JSONObject(text)
            if (doc.optString("app") != "quattrino") throw BookException("backup-foreign")
            validate(doc.getJSONObject("snapshot"))
        } catch (e: JSONException) {
            throw BookException("backup-corrupt")
        }
    }

    fun serialize(): String = snapshot.toString()

    /** Copia indipendente, per provare una modifica senza toccare l'originale. */
    fun copy(): Book = Book(JSONObject(serialize()), device, now)

    // ------------------------------------------------------------------ interni

    private fun table(name: String): JSONObject = snapshot.getJSONObject(name)
    private fun records(name: String): List<JSONObject> =
        table(name).let { t -> t.keys().asSequence().map { t.getJSONObject(it) }.filterNot { it.optBoolean("deleted") }.toList() }

    private fun active(name: String, id: String): JSONObject? = table(name).optJSONObject(id)?.takeUnless { it.optBoolean("deleted") }

    private fun seed() {
        val cats = table("categories")
        DEFAULT_CATEGORIES.filterNot { cats.has(it.id) }.forEach { cats.put(it.id, it.json(SEED_HLC)) }
    }

    private fun Category.json(stamp: String) = JSONObject()
        .put("id", id).put("name", name).put("kind", kind).put("icon", icon).put("color", color)
        .put("builtin", builtin).put("archived", archived).put("updatedAt", stamp)

    private var lastStamp: Pair<Long, Int>? = null

    /** Orologio logico ibrido: sempre maggiore di ogni modifica già presente. */
    private fun stamp(): String {
        var last = lastStamp
        if (last == null) {
            val latest = TABLES.flatMap { n -> table(n).let { t -> t.keys().asSequence().map { t.getJSONObject(it).getString("updatedAt") }.toList() } }.maxOrNull()
            val m = latest?.let { HLC.matchEntire(it) }
            if (m != null) last = m.groupValues[1].toLong() to m.groupValues[2].toInt()
        }
        var wall = now()
        var counter = 0
        // Un orologio avanti di oltre un giorno è considerato sbagliato e non ci trascina.
        if (last != null && last.first >= wall && last.first <= wall + 86_400_000) {
            wall = last.first
            counter = last.second + 1
            if (counter > 99999) { wall += 1; counter = 0 }
        }
        lastStamp = wall to counter
        return "${wall.toString().padStart(13, '0')}-${counter.toString().padStart(5, '0')}-$device"
    }

    private fun put(name: String, r: JSONObject) {
        table(name).put(r.getString("id"), r.put("updatedAt", stamp()))
    }

    private fun drop(name: String, id: String) {
        val r = active(name, id) ?: return
        put(name, r.put("deleted", true))
    }

    private fun JSONObject.optional(key: String, value: String?) = apply { if (value.isNullOrEmpty()) remove(key) else put(key, value) }

    private fun cleanNote(note: String): String = note.trim().also { if (it.length > 200) throw BookException("note") }

    private fun checkAmount(cents: Long) { if (cents !in 1..MAX_CENTS) throw BookException("amount") }

    private fun cleanName(name: String): String = name.trim().also { if (it.length !in 1..40) throw BookException("name") }

    // ------------------------------------------------------------- impostazioni

    private val settings: JSONObject get() = snapshot.getJSONObject("settings")
    val currency: String get() = settings.getString("currency")
    val locale: String get() = settings.optString("locale", "it-IT")

    fun updateSettings(currency: String = this.currency, locale: String = this.locale) {
        snapshot.put("settings", JSONObject().put("currency", currency).put("locale", locale).put("updatedAt", stamp()))
    }

    // ---------------------------------------------------------------- movimenti

    /** Dal più recente. */
    fun transactions(): List<Tx> = records("transactions").map {
        Tx(
            it.getString("id"), it.getString("type") == "income", it.getLong("amountCents"), it.getString("categoryId"),
            LocalDate.parse(it.getString("date")), it.optString("note"), it.text("payment"), it.getString("createdAt"),
            it.text("accountId"), it.text("receiptId"), it.text("recurringId"), it.text("personId"),
        )
    }.sortedWith(compareByDescending<Tx> { it.date }.thenByDescending { it.createdAt })

    /** Id di tutti i movimenti, anche eliminati: un'occorrenza cancellata non si ripropone. */
    fun knownIds(): Set<String> = table("transactions").keys().asSequence().toSet()

    /** `id` nullo = nuovo movimento. Restituisce l'id. */
    fun save(id: String?, x: TxInput): String {
        checkAmount(x.cents)
        if (x.payment != null && x.payment !in PAYMENTS) throw BookException("payment")
        val cat = category(x.categoryId) ?: throw BookException("category")
        val old = id?.let { active("transactions", it) ?: throw BookException("not-found") }
        if (!cat.suits(x.income) || (cat.archived && old?.getString("categoryId") != cat.id)) throw BookException("category")
        val note = cleanNote(x.note)
        val key = id ?: UUID.randomUUID().toString()
        val r = old ?: JSONObject().put("id", key)
        r.put("type", if (x.income) "income" else "expense").put("amountCents", x.cents).put("categoryId", x.categoryId)
            .put("date", x.date.toString()).put("note", note)
            .optional("payment", x.payment).optional("accountId", x.accountId).optional("receiptId", x.receiptId)
            .optional("personId", x.personId)
        val stamp = stamp()
        if (!r.has("createdAt")) r.put("createdAt", stamp)
        table("transactions").put(key, r.put("updatedAt", stamp))
        return key
    }

    /** Un istante dell'orologio logico, per ricordare quali movimenti vengono dopo. */
    fun mark(): String = stamp()

    private fun importedRecords(r: ImportReceipt): List<JSONObject> {
        val node = r.from.substringAfterLast('-')
        return records("transactions").filter { x -> x.getString("createdAt").let { it > r.from && it < r.to && it.substringAfterLast('-') == node } }
    }

    private val JSONObject.untouched get() = getString("createdAt") == getString("updatedAt")

    /** Movimenti di un'importazione ancora presenti: quelli intatti, che si possono togliere, e quelli modificati dopo. */
    fun importedBy(r: ImportReceipt): Pair<Int, Int> = importedRecords(r).partition { it.untouched }.let { (a, b) -> a.size to b.size }

    /** Annulla un'importazione: toglie i movimenti non modificati e archivia le categorie che aveva creato e che restano vuote. */
    fun undoImport(r: ImportReceipt): Int {
        val gone = importedRecords(r).filter { it.untouched }
        if (gone.isEmpty()) return 0
        for (x in gone) put("transactions", x.put("deleted", true))
        val used = (transactions().map { it.categoryId } + rules().map { it.categoryId } + budgets().mapNotNull { it.categoryId }).toSet()
        for (c in categories()) if (c.id in r.categories && !c.archived && c.id !in used) setArchived(c.id, true)
        return gone.size
    }

    /** Spesa divisa: un movimento per parte. O entrano tutti, o nessuno. */
    fun saveSplit(parts: List<TxInput>) {
        val trial = copy()
        parts.forEach { trial.save(null, it) }
        snapshot = trial.snapshot
        lastStamp = trial.lastStamp
    }

    /** Cancellazione logica, come nella web app. */
    fun delete(id: String) = drop("transactions", id)

    fun restore(id: String) {
        val r = table("transactions").optJSONObject(id) ?: return
        r.remove("deleted")
        put("transactions", r)
    }

    // ---------------------------------------------------------------- categorie

    fun categories(): List<Category> {
        val order = DEFAULT_CATEGORIES.map { it.id }.withIndex().associate { it.value to it.index }
        return records("categories").map {
            Category(it.getString("id"), it.getString("name"), it.getString("kind"), it.getString("icon"), it.getString("color"), it.getBoolean("archived"), it.getBoolean("builtin"))
        }.sortedWith(compareBy({ order[it.id] ?: Int.MAX_VALUE }, { it.name.lowercase() }))
    }

    fun category(id: String): Category? = categories().firstOrNull { it.id == id }

    private fun checkCategoryName(raw: String, kind: String, self: String?): String {
        val name = cleanName(raw)
        val clash = categories().any {
            !it.archived && it.id != self && it.name.equals(name, ignoreCase = true) && (it.kind == "both" || kind == "both" || it.kind == kind)
        }
        if (clash) throw BookException("name-taken")
        return name
    }

    fun addCategory(rawName: String, kind: String, icon: String = "🏷️"): String {
        val name = checkCategoryName(rawName, kind, null)
        val color = CATEGORY_COLORS[categories().size % CATEGORY_COLORS.size]
        val id = "cat-" + UUID.randomUUID()
        put("categories", Category(id, name, kind, icon.trim().take(16).ifEmpty { "🏷️" }, color, false).json(SEED_HLC))
        return id
    }

    fun renameCategory(id: String, rawName: String) {
        val r = active("categories", id) ?: throw BookException("not-found")
        put("categories", r.put("name", checkCategoryName(rawName, r.getString("kind"), id)))
    }

    /** Archiviando si rimuove anche il budget della categoria. */
    fun setArchived(id: String, archived: Boolean) {
        val r = active("categories", id) ?: throw BookException("not-found")
        if (archived) removeBudget(id) else checkCategoryName(r.getString("name"), r.getString("kind"), id)
        put("categories", r.put("archived", archived))
    }

    // ------------------------------------------------------------------- budget

    private fun budgetKey(categoryId: String?) = if (categoryId == null) "budget-total" else "budget-$categoryId"

    fun budgets(): List<Budget> = records("budgets").map { Budget(it.text("categoryId"), it.getLong("amountCents")) }

    fun setBudget(categoryId: String?, cents: Long) {
        checkAmount(cents)
        if (categoryId != null) {
            val c = category(categoryId)
            if (c == null || c.archived || c.kind == "income") throw BookException("category")
        }
        put("budgets", JSONObject().put("id", budgetKey(categoryId)).put("categoryId", categoryId ?: JSONObject.NULL).put("amountCents", cents))
    }

    fun removeBudget(categoryId: String?) = drop("budgets", budgetKey(categoryId))

    // ----------------------------------------------- conti, trasferimenti, obiettivi

    fun accounts(): List<Account> = records("accounts").map {
        Account(it.getString("id"), it.getString("name"), it.getLong("openingCents"), LocalDate.parse(it.getString("since")))
    }.sortedBy { it.name.lowercase() }

    fun saveAccount(id: String?, name: String, openingCents: Long, since: LocalDate) {
        val clean = cleanName(name)
        if (openingCents !in -MAX_CENTS..MAX_CENTS) throw BookException("amount")
        put("accounts", JSONObject().put("id", id ?: "acc-${UUID.randomUUID()}").put("name", clean).put("openingCents", openingCents).put("since", since.toString()))
    }

    /** I movimenti restano, senza più un conto visibile. */
    fun deleteAccount(id: String) = drop("accounts", id)

    fun transfers(): List<Transfer> = records("transfers").map {
        Transfer(it.getString("id"), it.getString("fromId"), it.getString("toId"), it.getLong("amountCents"), LocalDate.parse(it.getString("date")), it.optString("note"), it.getString("updatedAt"))
    }.sortedWith(compareByDescending<Transfer> { it.date }.thenByDescending { it.updatedAt })

    /** Con `id` modifica un trasferimento già registrato; un suo conto nel frattempo eliminato può restare com'è. */
    fun saveTransfer(id: String?, fromId: String, toId: String, cents: Long, date: LocalDate, note: String) {
        val old = id?.let { active("transfers", it) ?: throw BookException("account") }
        if (active("accounts", fromId) == null && fromId != old?.optString("fromId")) throw BookException("account")
        if (active("accounts", toId) == null && toId != old?.optString("toId")) throw BookException("account")
        if (fromId == toId) throw BookException("same-account")
        checkAmount(cents)
        put("transfers", JSONObject().put("id", id ?: "tr-${UUID.randomUUID()}").put("fromId", fromId).put("toId", toId)
            .put("amountCents", cents).put("date", date.toString()).put("note", cleanNote(note)))
    }

    fun deleteTransfer(id: String) = drop("transfers", id)

    fun restoreTransfer(id: String) {
        val r = table("transfers").optJSONObject(id) ?: return
        r.remove("deleted")
        put("transfers", r)
    }

    fun goals(): List<Goal> = records("goals").map {
        Goal(it.getString("id"), it.getString("name"), it.getLong("targetCents"), it.getLong("savedCents"), it.text("dueDate")?.let(LocalDate::parse))
    }.sortedWith(compareBy<Goal> { it.due ?: LocalDate.MAX }.thenBy { it.name.lowercase() })

    fun saveGoal(id: String?, name: String, targetCents: Long, savedCents: Long, due: LocalDate?) {
        val clean = cleanName(name)
        checkAmount(targetCents)
        if (savedCents !in 0..MAX_CENTS) throw BookException("amount")
        put("goals", JSONObject().put("id", id ?: "goal-${UUID.randomUUID()}").put("name", clean).put("targetCents", targetCents)
            .put("savedCents", savedCents).put("dueDate", due?.toString() ?: JSONObject.NULL))
    }

    fun deleteGoal(id: String) = drop("goals", id)

    // ------------------------------------------------------------------ persone

    fun people(): List<Person> = records("people").map { Person(it.getString("id"), it.getString("name"), it.getString("color")) }.sortedBy { it.name.lowercase() }

    /** Persone a cui può essere assegnato un movimento, compresa quella comune. */
    fun personIds(): Set<String> = people().map { it.id }.toSet() + SHARED_PERSON

    fun savePerson(id: String?, rawName: String): String {
        val name = cleanName(rawName)
        if (people().any { it.id != id && it.name.equals(name, ignoreCase = true) }) throw BookException("person-taken")
        val old = id?.let { active("people", it) ?: throw BookException("not-found") }
        val key = id ?: "per-${UUID.randomUUID()}"
        val color = old?.getString("color") ?: CATEGORY_COLORS[table("people").length() % CATEGORY_COLORS.size]
        put("people", JSONObject().put("id", key).put("name", name).put("color", color))
        return key
    }

    /** I movimenti restano, senza più una persona. */
    fun deletePerson(id: String) = drop("people", id)

    /** Assegna in un colpo solo i movimenti senza persona (o di una persona eliminata). Restituisce quanti ne ha cambiati. */
    fun assignUnassigned(personId: String): Int {
        val known = personIds()
        if (personId !in known) throw BookException("not-found")
        val list = records("transactions").filter { it.text("personId") !in known }
        list.forEach { put("transactions", it.put("personId", personId)) }
        return list.size
    }

    // --------------------------------------------------------------- ricorrenze

    fun rules(): List<Rule> = records("recurring").map {
        Rule(
            it.getString("id"), it.getString("type") == "income", it.getLong("amountCents"), it.getString("categoryId"), it.optString("note"),
            it.getString("frequency"), LocalDate.parse(it.getString("startDate")), it.text("endDate")?.let(LocalDate::parse),
            it.text("payment"), it.text("accountId"), it.text("personId"),
        )
    }.sortedWith(compareBy({ it.start }, { it.id }))

    /** Frequenza, tipo e prima data di una regola esistente non cambiano. */
    fun saveRule(x: Rule) {
        checkAmount(x.cents)
        val old = if (x.id.isEmpty()) null else active("recurring", x.id) ?: throw BookException("not-found")
        val cat = category(x.categoryId) ?: throw BookException("category")
        val income = old?.let { it.getString("type") == "income" } ?: x.income
        if (!cat.suits(income)) throw BookException("category")
        val start = old?.let { LocalDate.parse(it.getString("startDate")) } ?: x.start
        if (start.year !in 2000..9999) throw BookException("date")
        if (x.end != null && x.end < start) throw BookException("end-before-start")
        if (x.frequency !in FREQUENCIES) throw BookException("frequency")
        val r = old ?: JSONObject().put("id", "rule-${UUID.randomUUID()}").put("type", if (income) "income" else "expense")
            .put("frequency", x.frequency).put("startDate", start.toString())
        r.put("amountCents", x.cents).put("categoryId", x.categoryId).put("note", cleanNote(x.note))
            .put("endDate", x.end?.toString() ?: JSONObject.NULL)
            .optional("payment", x.payment).optional("accountId", x.accountId).optional("personId", x.personId)
        put("recurring", r)
    }

    /** I movimenti già creati restano. */
    fun deleteRule(id: String) = drop("recurring", id)

    /** Crea le occorrenze scadute, con gli stessi id della web app. */
    fun generateRecurring(today: LocalDate): Int {
        var added = 0
        val txs = table("transactions")
        val cats = categories().map { it.id }.toSet()
        val accounts = accounts().map { it.id }.toSet()
        for (rule in rules()) {
            if (rule.categoryId !in cats) continue
            for (date in occurrences(rule.frequency, rule.start, rule.end, today)) {
                val id = "${rule.id}-$date"
                if (txs.has(id)) continue
                val wall = maxOf(1, date.minusDays(2).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli())
                val stamp = "${wall.toString().padStart(13, '0')}-00000-recurring"
                val r = JSONObject().put("id", id).put("type", if (rule.income) "income" else "expense").put("amountCents", rule.cents)
                    .put("categoryId", rule.categoryId).put("date", date.toString()).put("note", rule.note)
                    .put("createdAt", stamp).put("updatedAt", stamp).put("recurringId", rule.id)
                    .optional("payment", rule.payment).optional("accountId", rule.accountId?.takeIf { it in accounts })
                    .optional("personId", rule.personId)
                txs.put(id, r)
                added++
            }
        }
        return added
    }

    // ------------------------------------------------------------------- backup

    /**
     * Ciò che esce dal telefono (sincronizzazione e backup). Finché nessuno usa le persone resta lo schema 4,
     * così i dispositivi non ancora aggiornati continuano a leggerlo.
     */
    private fun outgoing(s: JSONObject): JSONObject {
        fun tagged(name: String) = s.getJSONObject(name).let { t -> t.keys().asSequence().any { t.getJSONObject(it).has("personId") } }
        if (s.getJSONObject("people").length() > 0 || tagged("transactions") || tagged("recurring")) return s
        val out = JSONObject()
        for (key in s.keys()) if (key != "people") out.put(key, s.get(key))
        return out.put("schema", 4)
    }

    /** Backup leggibile anche dalla web app (in chiaro: l'eventuale cifratura è a parte). */
    fun exportBackup(): String {
        val clean = JSONObject(snapshot.toString())
        TABLES.forEach { name ->
            val t = clean.getJSONObject(name)
            t.keys().asSequence().toList().filter { t.getJSONObject(it).optBoolean("deleted") }.forEach { t.remove(it) }
        }
        return JSONObject().put("app", "quattrino").put("format", 1)
            .put("exportedAt", Instant.ofEpochMilli(now()).toString()).put("snapshot", outgoing(clean)).toString()
    }

    /** Unisce un backup: per ogni voce vince la modifica più recente. Restituisce le voci aggiunte o aggiornate. */
    fun importBackup(text: String): Int {
        val incoming = readBackup(text)
        var changed = 0
        for (name in TABLES) {
            val from = incoming.getJSONObject(name)
            val to = table(name)
            for (id in from.keys()) {
                val r = from.getJSONObject(id)
                val mine = to.optJSONObject(id)
                if (mine == null || r.getString("updatedAt") > mine.getString("updatedAt")) {
                    to.put(id, r)
                    changed++
                }
            }
        }
        if (incoming.getJSONObject("settings").getString("updatedAt") > settings.getString("updatedAt")) {
            snapshot.put("settings", incoming.getJSONObject("settings"))
        }
        lastStamp = null
        return changed
    }

    // ----------------------------------------------------------- sincronizzazione

    /** Tutti i dati, anche le cancellazioni: è il contenuto del file di questo dispositivo. */
    fun syncDocument(): String = JSONObject().put("v", 1).put("snapshot", outgoing(snapshot)).toString()

    /** L'istante attuale del registro: le modifiche successive sono "dopo l'ultima sincronizzazione". */
    fun currentStamp(): String = stamp()

    /**
     * Unisce i dati di un altro dispositivo (già validati): per ogni voce vince la modifica più recente.
     * Se entrambe le parti l'hanno cambiata dopo `lastSync`, la versione scartata è un conflitto.
     */
    fun merge(incoming: JSONObject, lastSync: String): Pair<Boolean, List<Conflict>> {
        var changed = false
        val conflicts = mutableListOf<Conflict>()
        for (name in TABLES) {
            val from = incoming.getJSONObject(name)
            val to = table(name)
            for (id in from.keys()) {
                val theirs = from.getJSONObject(id)
                val mine = to.optJSONObject(id)
                if (mine == null) {
                    to.put(id, theirs)
                    changed = true
                    continue
                }
                val a = mine.getString("updatedAt")
                val b = theirs.getString("updatedAt")
                if (a == b) {
                    // Stessa occorrenza di una ricorrenza creata anche da una versione che non conosce le persone: si tiene l'etichetta.
                    if (!mine.has("personId") && theirs.has("personId")) {
                        to.put(id, theirs)
                        changed = true
                    }
                    continue
                }
                val remoteWins = b > a
                if (a > lastSync && b > lastSync && content(mine) != content(theirs)) {
                    conflicts += Conflict(name, id, JSONObject((if (remoteWins) mine else theirs).toString()), remoteWins, "$a/$b")
                }
                if (remoteWins) {
                    to.put(id, theirs)
                    changed = true
                }
            }
        }
        if (incoming.getJSONObject("settings").getString("updatedAt") > settings.getString("updatedAt")) {
            snapshot.put("settings", incoming.getJSONObject("settings"))
            changed = true
        }
        lastStamp = null
        return changed to conflicts
    }

    private fun content(r: JSONObject) = r.keys().asSequence().filter { it != "updatedAt" }.sorted().joinToString("|") { "$it=${r.get(it)}" }

    /** Rimette la versione scartata di un conflitto. */
    /** La voce com'è adesso, anche se cancellata (serve a confrontare i conflitti). */
    fun record(name: String, id: String): JSONObject? = table(name).optJSONObject(id)

    fun restoreRecord(table: String, record: JSONObject) = put(table, JSONObject(record.toString()))

    /** "Sostituisci tutto": i dati diventano quelli del backup, ri-datati adesso come fa la web app. */
    fun replaceAll(text: String) {
        val incoming = readBackup(text)
        lastStamp = null
        for (name in TABLES) {
            val from = incoming.getJSONObject(name)
            val cur = table(name)
            val out = JSONObject()
            for (id in from.keys()) out.put(id, from.getJSONObject(id).put("updatedAt", stamp()))
            for (id in cur.keys()) {
                if (out.has(id)) continue
                // Le categorie predefinite che un vecchio backup non conosce non vanno cancellate.
                if (name == "categories" && DEFAULT_CATEGORIES.any { it.id == id }) out.put(id, cur.getJSONObject(id))
                else out.put(id, cur.getJSONObject(id).put("deleted", true).put("updatedAt", stamp()))
            }
            snapshot.put(name, out)
        }
        snapshot.put("settings", incoming.getJSONObject("settings").put("updatedAt", stamp()))
    }
}

/** I dati che arrivano da un file non sono fidati: si controlla ciò che l'app userà. */
private fun validate(s: JSONObject): JSONObject {
    fun check(ok: Boolean) { if (!ok) throw BookException("backup-invalid") }
    fun integer(r: JSONObject, key: String, range: LongRange) =
        check(r.get(key).let { (it is Int || it is Long) && (it as Number).toLong() in range })
    fun day(value: String) = check(runCatching { LocalDate.parse(value) }.getOrNull()?.year in 1900..9999)
    fun short(r: JSONObject, key: String, max: Int) = check(r.getString(key).length <= max)

    val schema = s.optInt("schema")
    if (schema > 5) throw BookException("backup-newer")
    check(schema >= 1)
    TABLES.forEach { if (!s.has(it)) s.put(it, JSONObject()) }
    for (name in TABLES) {
        val t = s.getJSONObject(name)
        for (id in t.keys()) {
            val r = t.getJSONObject(id)
            check(ID.matches(id) && r.getString("id") == id && HLC.matches(r.getString("updatedAt")))
            if (r.optBoolean("deleted")) continue
            for (ref in listOf("accountId", "receiptId", "recurringId", "personId")) if (r.has(ref)) check(ID.matches(r.getString(ref)))
            if (r.has("note")) short(r, "note", 500)
            when (name) {
                "transactions", "recurring" -> {
                    check(r.getString("type") in listOf("income", "expense"))
                    short(r, "categoryId", 100)
                    check(!r.has("payment") || r.getString("payment") in PAYMENTS)
                    integer(r, "amountCents", 1..MAX_CENTS)
                    if (name == "transactions") {
                        day(r.getString("date"))
                        check(HLC.matches(r.getString("createdAt")))
                    } else {
                        day(r.getString("startDate"))
                        check(r.getString("startDate") >= "2000-01-01")
                        check(r.getString("frequency") in FREQUENCIES)
                        if (!r.isNull("endDate")) day(r.getString("endDate"))
                    }
                }
                "categories" -> {
                    check(r.getString("kind") in listOf("income", "expense", "both") && COLOR.matches(r.getString("color")))
                    short(r, "name", 60)
                    short(r, "icon", 16)
                    r.getBoolean("archived"); r.getBoolean("builtin")
                }
                "people" -> { short(r, "name", 60); check(COLOR.matches(r.getString("color"))) }
                "budgets" -> integer(r, "amountCents", 1..MAX_CENTS)
                "accounts" -> { short(r, "name", 60); integer(r, "openingCents", -MAX_CENTS..MAX_CENTS); day(r.getString("since")) }
                "transfers" -> { short(r, "fromId", 100); short(r, "toId", 100); integer(r, "amountCents", 1..MAX_CENTS); day(r.getString("date")) }
                "goals" -> {
                    short(r, "name", 60)
                    integer(r, "targetCents", 1..MAX_CENTS)
                    integer(r, "savedCents", 0..MAX_CENTS)
                    if (!r.isNull("dueDate")) day(r.getString("dueDate"))
                }
            }
        }
    }
    val settings = s.getJSONObject("settings")
    check(Regex("[A-Z]{3}").matches(settings.getString("currency")) && HLC.matches(settings.getString("updatedAt")))
    check(runCatching { java.util.Currency.getInstance(settings.getString("currency")) }.isSuccess)
    return s.put("schema", 5)
}
