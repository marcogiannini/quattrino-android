package com.marcosbox.quattrino.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.marcosbox.quattrino.data.ImportReceipt
import com.marcosbox.quattrino.data.Book
import com.marcosbox.quattrino.data.BookException
import com.marcosbox.quattrino.data.Category
import com.marcosbox.quattrino.data.SHARED_PERSON
import com.marcosbox.quattrino.data.Storage
import com.marcosbox.quattrino.data.formatCents
import com.marcosbox.quattrino.notify.DueAlerts
import com.marcosbox.quattrino.scan.Scanner
import com.marcosbox.quattrino.sync.SyncController
import com.marcosbox.quattrino.sync.SyncHost
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

class Toast(val message: String, val undo: (() -> Unit)?)

/** Stato dell'app: il registro, la sua revisione (per ridisegnare) e le preferenze di questo dispositivo. */
class AppState(val storage: Storage, private val context: android.content.Context) : SyncHost {
    val sync by lazy { SyncController(context, this) }
    val scanner by lazy { Scanner(context) }
    override var book by mutableStateOf<Book?>(null)
        private set
    var rev by mutableIntStateOf(0)
        private set
    var locked by mutableStateOf(storage.isLocked())
        private set
    var saveError by mutableStateOf(false)
    var toast by mutableStateOf<Toast?>(null)
    var theme by mutableStateOf(storage.prefs.getString("theme", "dark")!!)
        private set
    /** Richiesta della scorciatoia "Nuovo movimento". */
    var newRequested by mutableStateOf(false)
    /** Richiesta del tasto o della scorciatoia "Dividi il conto". */
    var splitRequested by mutableStateOf(false)

    init { if (!locked) open(storage.load()) }

    private fun open(b: Book) {
        book = b
        locked = false
        recurring()
    }

    fun unlock(passphrase: String): Book = storage.unlock(passphrase)
    fun unlocked(b: Book) {
        open(b)
        sync.unlocked()
    }

    override val deviceId get() = storage.device
    override val lockEnabled get() = storage.lockEnabled
    override fun receipt(id: String) = storage.readReceipt(id)
    override fun receiptIds() = storage.receiptIds()

    /** Sono arrivate modifiche da un altro dispositivo. */
    override fun applied() {
        book?.generateRecurring(LocalDate.now())
        persist()
        rev++
    }

    fun lock() {
        sync.locked()
        storage.lock()
        book = null
        toast = null
        locked = true
    }

    fun recurring() {
        val b = book ?: return
        if (b.generateRecurring(LocalDate.now()) > 0) {
            persist()
            sync.changed()
        }
        rev++
    }

    private fun persist() {
        val b = book ?: return
        saveError = try {
            storage.save(b)
            DueAlerts.remember(context, b)
            false
        } catch (e: Exception) {
            true
        }
    }

    /** Applica una modifica e salva. Restituisce il messaggio d'errore, o `null` se è andata. */
    fun edit(change: (Book) -> Unit): String? {
        val b = book ?: return null
        return try {
            change(b)
            b.generateRecurring(LocalDate.now())
            persist()
            rev++
            sync.changed()
            null
        } catch (e: BookException) {
            errorText(e)
        }
    }

    /** Sostituisce il registro intero (importazione). */
    fun replace(b: Book) {
        book = b
        persist()
        rev++
        sync.changed()
    }

    /** L'ultima importazione fatta da questo telefono: resta solo qui, non si sincronizza. */
    var lastImport by mutableStateOf(ImportReceipt.decode(storage.prefs.getString("lastImport", null)))
        private set

    fun rememberImport(r: ImportReceipt?) {
        lastImport = r
        storage.prefs.edit().putString("lastImport", r?.encode()).apply()
    }

    /** Al primo avvio, finché non ci sono movimenti. */
    var tutorial by mutableStateOf(!storage.isLocked() && !storage.prefs.getBoolean("tutorial", false) && book?.transactions().isNullOrEmpty())

    /** Le schede di novità non ancora viste da chi usava già l'app: si mostrano una alla volta, una volta sola. */
    var news by mutableStateOf(listOf("newsScan", "newsPeople").filter { !storage.prefs.getBoolean(it, false) })
        private set

    fun closeTutorial() {
        tutorial = false
        storage.prefs.edit().putBoolean("tutorial", true).apply()
        while (news.isNotEmpty()) closeNews()
    }

    fun closeNews() {
        val seen = news.firstOrNull() ?: return
        news = news.drop(1)
        storage.prefs.edit().putBoolean(seen, true).apply()
    }

    // --------------------------------------------------------------------- persone

    private var meId by mutableStateOf(storage.prefs.getString("me", null))

    /** Chi usa questo telefono: resta solo qui, non si sincronizza. */
    val me: String? get() { rev; return meId?.takeIf { id -> book?.people().orEmpty().any { it.id == id } } }

    fun chooseMe(id: String?) {
        meId = id
        storage.prefs.edit().putString("me", id).apply()
    }

    val hasPeople: Boolean get() { rev; return book?.people().orEmpty().isNotEmpty() }

    /** Vuoto se il movimento non ha una persona (o è stata eliminata). */
    fun personName(id: String?): String {
        val people = book?.people().orEmpty()
        return if (id == null || people.isEmpty()) "" else if (id == SHARED_PERSON) t("pe.shared") else people.firstOrNull { it.id == id }?.name ?: ""
    }

    /** Prima le persone, poi quella comune. */
    fun personOptions(): List<Pair<String, String>> = book?.people().orEmpty().map { it.id to it.name } + (SHARED_PERSON to t("pe.shared"))

    fun chooseTheme(value: String) {
        theme = value
        storage.prefs.edit().putString("theme", value).apply()
    }

    // ------------------------------------------------------------ lingua e formati

    val lang: String get() = langOf(localeTag)
    private val localeTag: String get() {
        rev
        return book?.locale ?: defaultLocale(Locale.getDefault().language)
    }
    val locale: Locale get() = Locale.forLanguageTag(localeTag)
    val currency: String get() { rev; return book?.currency ?: "EUR" }

    fun t(key: String, vararg args: Pair<String, Any?>): String {
        var s = TEXTS.getValue(lang)[key] ?: key
        for ((k, v) in args) s = s.replace("{$k}", v.toString())
        return s
    }

    /** Testi che esistono solo nell'app Android. */
    fun tr(it: String, en: String): String = when (lang) {
        "it" -> it
        "en" -> en
        else -> ONLY[lang]?.get(en) ?: en
    }

    fun money(cents: Long): String = formatCents(cents, currency, locale.toLanguageTag())

    fun monthLabel(m: YearMonth, short: Boolean = false): String =
        m.atDay(1).format(DateTimeFormatter.ofPattern(if (short) "LLL yy" else "LLLL yyyy", locale))
    fun dayLabel(d: LocalDate): String = d.format(DateTimeFormatter.ofPattern("EEEE d MMMM", locale))
    fun dateLabel(d: LocalDate): String = d.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale))

    fun categoryName(c: Category?): String {
        if (c == null) return t("common.removedCategory")
        if (c.builtin && c.id.startsWith("cat-")) {
            val key = "cat." + c.id.removePrefix("cat-")
            if (c.name == IT[key]) return t(key)
        }
        return c.name
    }

    fun paymentName(code: String): String = t("pay.$code")

    fun errorText(e: Exception): String {
        val code = (e as? BookException)?.code ?: return t("common.unexpected")
        return when (code) {
            "amount" -> t("sheet.amountInvalid")
            "payment" -> tr("Metodo di pagamento non valido.", "Invalid payment method.")
            "category" -> tr("Categoria non adatta o non disponibile.", "Category not suitable or not available.")
            "not-found" -> tr("La voce non esiste più.", "This item no longer exists.")
            "note" -> t("im.e.note-too-long")
            "name" -> tr("Il nome deve avere da 1 a 40 caratteri.", "The name must be 1 to 40 characters long.")
            "person-taken" -> t("pe.taken")
            "name-taken" -> tr("Esiste già una categoria con questo nome.", "A category with this name already exists.")
            "end-before-start" -> tr("La data di fine non può precedere quella di inizio.", "The end date can’t be before the start date.")
            "frequency" -> tr("Frequenza non valida.", "Invalid frequency.")
            "date" -> tr("Data non valida.", "Invalid date.")
            "account" -> tr("Conto inesistente.", "Account does not exist.")
            "same-account" -> tr("Scegli due conti diversi.", "Choose two different accounts.")
            "backup-foreign" -> tr("Il file non è un backup di Quattrino.", "This file is not a Quattrino backup.")
            "backup-corrupt", "backup-invalid" -> tr("File di backup non valido.", "Invalid backup file.")
            "backup-newer" -> tr("I dati provengono da una versione più recente dell’app.", "The data comes from a newer version of the app.")
            "wrong-passphrase" -> tr("Passphrase errata oppure file alterato.", "Wrong passphrase or tampered file.")
            "xlsx" -> t("im.xlsInvalid")
            "xls-old" -> t("im.xlsOld")
            else -> t("common.unexpected")
        }
    }
}
