package com.marcosbox.quattrino.data

import org.json.JSONException
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.UUID

class BackupException(message: String) : Exception(message)

private val TABLES = listOf("transactions", "categories", "budgets", "recurring", "accounts", "transfers", "goals")
private val ID = Regex("[A-Za-z0-9_-]{1,100}")
private val HLC = Regex("(\\d{13})-(\\d{5})-[A-Za-z0-9]+")
private val COLOR = Regex("#[0-9a-fA-F]{6}")

/**
 * Il registro: lo stesso formato dati (schema 4) della web app, tenuto come JSON.
 * Ciò che questa versione non mostra (conti, obiettivi, budget) viene conservato intatto.
 */
class Book(private val snapshot: JSONObject, private val device: String, private val now: () -> Long = System::currentTimeMillis) {

    companion object {
        fun empty(device: String, now: () -> Long = System::currentTimeMillis): Book {
            val s = JSONObject().put("schema", 4)
            TABLES.forEach { s.put(it, JSONObject()) }
            s.put("settings", JSONObject().put("currency", "EUR").put("locale", "it-IT").put("updatedAt", SEED_HLC))
            return Book(s, device, now).also { it.seed() }
        }

        fun parse(text: String, device: String, now: () -> Long = System::currentTimeMillis): Book =
            Book(validate(JSONObject(text)), device, now).also { it.seed() }
    }

    fun serialize(): String = snapshot.toString()

    private fun table(name: String): JSONObject = snapshot.getJSONObject(name)
    private fun records(name: String): List<JSONObject> =
        table(name).let { t -> t.keys().asSequence().map { t.getJSONObject(it) }.filterNot { it.optBoolean("deleted") }.toList() }

    private fun seed() {
        val cats = table("categories")
        DEFAULT_CATEGORIES.filterNot { cats.has(it.id) }.forEach { cats.put(it.id, it.json(SEED_HLC, builtin = true)) }
    }

    private fun Category.json(stamp: String, builtin: Boolean) = JSONObject()
        .put("id", id).put("name", name).put("kind", kind).put("icon", icon).put("color", color)
        .put("builtin", builtin).put("archived", archived).put("updatedAt", stamp)

    val currency: String get() = snapshot.getJSONObject("settings").getString("currency")

    fun categories(): List<Category> {
        val order = DEFAULT_CATEGORIES.map { it.id }.withIndex().associate { it.value to it.index }
        return records("categories").map {
            Category(it.getString("id"), it.getString("name"), it.getString("kind"), it.getString("icon"), it.getString("color"), it.getBoolean("archived"))
        }.sortedWith(compareBy({ order[it.id] ?: Int.MAX_VALUE }, { it.name.lowercase() }))
    }

    /** Dal più recente. */
    fun transactions(): List<Tx> = records("transactions").map {
        Tx(
            it.getString("id"), it.getString("type") == "income", it.getLong("amountCents"), it.getString("categoryId"),
            LocalDate.parse(it.getString("date")), it.optString("note"), it.optString("payment").ifEmpty { null }, it.getString("createdAt"),
        )
    }.sortedWith(compareByDescending<Tx> { it.date }.thenByDescending { it.createdAt })

    /** Orologio logico ibrido: sempre maggiore di ogni modifica già presente. */
    private fun stamp(): String {
        var wall = now()
        var counter = 0
        val latest = TABLES.flatMap { name -> table(name).let { t -> t.keys().asSequence().map { t.getJSONObject(it).getString("updatedAt") }.toList() } }.maxOrNull()
        val m = latest?.let { HLC.matchEntire(it) }
        if (m != null) {
            val lw = m.groupValues[1].toLong()
            // Un orologio avanti di oltre un giorno è considerato sbagliato e non ci trascina.
            if (lw >= wall && lw <= wall + 86_400_000) {
                wall = lw
                counter = m.groupValues[2].toInt() + 1
                if (counter > 99999) { wall += 1; counter = 0 }
            }
        }
        return "${wall.toString().padStart(13, '0')}-${counter.toString().padStart(5, '0')}-$device"
    }

    /** `id` nullo = nuovo movimento. Modificando, i campi non mostrati (conto, scontrino) restano. */
    fun save(id: String?, income: Boolean, cents: Long, categoryId: String, date: LocalDate, note: String, payment: String?) {
        require(cents in 1..MAX_CENTS)
        val stamp = stamp()
        val key = id ?: UUID.randomUUID().toString()
        val r = table("transactions").optJSONObject(key) ?: JSONObject().put("id", key).put("createdAt", stamp)
        r.put("type", if (income) "income" else "expense").put("amountCents", cents).put("categoryId", categoryId)
            .put("date", date.toString()).put("note", note.trim().take(500)).put("updatedAt", stamp)
        if (payment == null) r.remove("payment") else r.put("payment", payment)
        table("transactions").put(key, r)
    }

    /** Cancellazione logica, come nella web app. */
    fun delete(id: String) {
        table("transactions").optJSONObject(id)?.put("deleted", true)?.put("updatedAt", stamp())
    }

    fun addCategory(name: String, income: Boolean) {
        val clean = name.trim().take(60)
        if (clean.isEmpty()) return
        val id = "cat-" + UUID.randomUUID().toString()
        table("categories").put(id, Category(id, clean, if (income) "income" else "expense", "🏷️", "#ff6a00", false).json(stamp(), builtin = false))
    }

    /** Crea le occorrenze scadute delle spese ricorrenti, con gli stessi id della web app. */
    fun generateRecurring(today: LocalDate): Int {
        var added = 0
        val txs = table("transactions")
        for (rule in records("recurring")) {
            val start = LocalDate.parse(rule.getString("startDate"))
            val end = rule.optString("endDate").takeIf { it.isNotEmpty() && !rule.isNull("endDate") }?.let(LocalDate::parse)
            val last = if (end != null && end < today) end else today
            for (k in 0L until 1000L) {
                val date = when (rule.getString("frequency")) {
                    "weekly" -> start.plusWeeks(k)
                    "monthly" -> start.plusMonths(k)
                    else -> start.plusYears(k)
                }
                if (date > last) break
                val id = "${rule.getString("id")}-$date"
                if (txs.has(id)) continue
                val wall = maxOf(1, date.minusDays(2).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli())
                val stamp = "${wall.toString().padStart(13, '0')}-00000-recurring"
                val r = JSONObject().put("id", id).put("date", date.toString()).put("createdAt", stamp).put("updatedAt", stamp)
                    .put("recurringId", rule.getString("id")).put("note", rule.optString("note"))
                for (field in listOf("type", "amountCents", "categoryId", "payment", "accountId")) if (rule.has(field)) r.put(field, rule.get(field))
                txs.put(id, r)
                added++
            }
        }
        return added
    }

    /** Backup leggibile anche dalla web app. */
    fun exportBackup(): String {
        val clean = JSONObject(snapshot.toString())
        TABLES.forEach { name ->
            val t = clean.getJSONObject(name)
            t.keys().asSequence().toList().filter { t.getJSONObject(it).optBoolean("deleted") }.forEach { t.remove(it) }
        }
        return JSONObject().put("app", "quattrino").put("format", 1)
            .put("exportedAt", Instant.ofEpochMilli(now()).toString()).put("snapshot", clean).toString()
    }

    /** Unisce un backup: per ogni voce vince la modifica più recente. Restituisce le voci aggiunte o aggiornate. */
    fun importBackup(text: String): Int {
        val incoming = try {
            val doc = JSONObject(text)
            if (doc.optString("app") != "quattrino") throw BackupException("Il file non è un backup di Quattrino.")
            validate(doc.getJSONObject("snapshot"))
        } catch (e: JSONException) {
            throw BackupException("File non leggibile. Se il backup è protetto da passphrase, esportalo senza.")
        }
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
        if (incoming.getJSONObject("settings").getString("updatedAt") > snapshot.getJSONObject("settings").getString("updatedAt")) {
            snapshot.put("settings", incoming.getJSONObject("settings"))
        }
        return changed
    }
}

/** I dati che arrivano da un file non sono fidati: si controlla ciò che l'app userà. */
private fun validate(s: JSONObject): JSONObject {
    fun check(ok: Boolean) { if (!ok) throw BackupException("Il backup contiene dati non validi.") }
    fun cents(r: JSONObject, key: String) = check(r.get(key).let { (it is Int || it is Long) && (it as Number).toLong() in 1..MAX_CENTS })
    fun day(value: String) = check(runCatching { LocalDate.parse(value) }.getOrNull()?.year in 1900..9999)

    val schema = s.optInt("schema")
    if (schema > 4) throw BackupException("Il backup viene da una versione più recente: aggiorna l'app.")
    check(schema >= 1)
    TABLES.forEach { if (!s.has(it)) s.put(it, JSONObject()) }
    for (name in TABLES) {
        val t = s.getJSONObject(name)
        for (id in t.keys()) {
            val r = t.getJSONObject(id)
            check(ID.matches(id) && r.getString("id") == id && HLC.matches(r.getString("updatedAt")))
            when (name) {
                "transactions", "recurring" -> {
                    check(r.getString("type") in listOf("income", "expense") && r.getString("categoryId").length <= 100)
                    check(!r.has("payment") || r.getString("payment") in PAYMENTS)
                    cents(r, "amountCents")
                    if (name == "transactions") {
                        day(r.getString("date"))
                        check(HLC.matches(r.getString("createdAt")))
                    } else {
                        day(r.getString("startDate"))
                        check(r.getString("startDate") >= "2000-01-01")
                        check(r.getString("frequency") in listOf("weekly", "monthly", "yearly"))
                        if (!r.isNull("endDate")) day(r.getString("endDate"))
                    }
                }
                "categories" -> {
                    check(r.getString("kind") in listOf("income", "expense", "both") && COLOR.matches(r.getString("color")))
                    check(r.getString("name").length <= 60 && r.getString("icon").length <= 16)
                    r.getBoolean("archived"); r.getBoolean("builtin")
                }
            }
        }
    }
    val settings = s.getJSONObject("settings")
    check(Regex("[A-Z]{3}").matches(settings.getString("currency")) && HLC.matches(settings.getString("updatedAt")))
    check(runCatching { java.util.Currency.getInstance(settings.getString("currency")) }.isSuccess)
    return s.put("schema", 4)
}
