package com.marcosbox.quattrino.sync

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.marcosbox.quattrino.data.Book
import com.marcosbox.quattrino.data.BookException
import com.marcosbox.quattrino.data.Conflict
import com.marcosbox.quattrino.data.SEED_HLC
import com.marcosbox.quattrino.data.parseRemoteDocument
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

private val DEVICE_FILE = Regex("snap-[0-9a-f]{8}\\.quattrino")

/** Ciò che serve del resto dell'app. */
interface SyncHost {
    val book: Book?
    val deviceId: String
    val lockEnabled: Boolean
    fun applied()
    fun receipt(id: String): ByteArray?
    fun receiptIds(): List<String>
}

/**
 * Sincronizzazione "un file per dispositivo", come la web app: ognuno scrive solo il proprio file
 * e unisce quelli degli altri, voce per voce.
 */
class SyncController(private val context: Context, private val host: SyncHost) {
    private val prefs = context.getSharedPreferences("sync", Context.MODE_PRIVATE)
    private val secrets = Secrets(prefs)
    private val scope: CoroutineScope = MainScope()
    private val mutex = Mutex()
    private var pending: Job? = null
    private var revision = 0

    /** "off", "server" o "drive". */
    var provider by mutableStateOf(prefs.getString("provider", "off")!!)
        private set
    /** off, idle, syncing, offline, auth, error, passphrase (manca), wrong (passphrase errata). */
    var status by mutableStateOf("off")
        private set
    var message by mutableStateOf("")
        private set
    var lastAt by mutableStateOf(prefs.getLong("lastAt", 0))
        private set
    var conflicts by mutableStateOf(loadConflicts())
        private set

    val url: String get() = prefs.getString("url", "")!!
    /** L'account Google scelto dall'utente per Drive. */
    val account: String get() = prefs.getString("account", "")!!
    /** Sito con email e password: i dati vanno direttamente sul server. */
    val direct: Boolean get() = provider == "server" && prefs.getBoolean("login", false)
    val dirty: Boolean get() = prefs.getBoolean("dirty", false)

    private var passphrase = secrets.get("passphrase")
    private var codec: Codec? = null
    private var remote: Remote? = null
    private var pendingCookie = ""
    private var pendingBase = ""

    init {
        if (provider != "off") status = "idle"
    }

    fun close() = scope.cancel()

    /** Con il blocco attivo la passphrase resta solo in memoria: si chiede a ogni sblocco. */
    fun locked() {
        pending?.cancel()
        passphrase = ""
        codec = null
    }

    fun unlocked() {
        passphrase = secrets.get("passphrase")
        schedule(0)
    }

    fun lockChanged() = secrets.put("passphrase", if (host.lockEnabled) "" else passphrase)

    /** Dopo ogni modifica locale. */
    fun changed() {
        revision++
        prefs.edit().putBoolean("dirty", true).apply()
        schedule(1000)
    }

    fun schedule(afterMs: Long) {
        if (provider == "off") return
        pending?.cancel()
        pending = scope.launch {
            delay(afterMs)
            scope.launch { run() }
        }
    }

    // ---------------------------------------------------------------- collegamento

    /** Il sito ha l'accesso con email e password? */
    suspend fun hasLogin(rawUrl: String): Boolean = withContext(Dispatchers.IO) { Site.hasLogin(Site.clean(rawUrl)) }

    suspend fun login(rawUrl: String, email: String, password: String): LoginResult = withContext(Dispatchers.IO) {
        val base = Site.clean(rawUrl)
        val answer = Site.login(base, email, password, if (base == url) secrets.get("device") else "")
        if (answer.result == LoginResult.DONE) connected(base, answer.cookies)
        if (answer.result == LoginResult.CODE) {
            pendingCookie = answer.cookies.getValue(Site.PENDING)
            pendingBase = base
        }
        answer.result
    }

    /** Il codice di 6 cifre arrivato via email per un dispositivo nuovo. */
    suspend fun confirmCode(code: String): LoginResult = withContext(Dispatchers.IO) {
        val answer = Site.confirm(pendingBase, pendingCookie, code)
        if (answer.result == LoginResult.DONE) connected(pendingBase, answer.cookies)
        answer.result
    }

    private suspend fun connected(base: String, cookies: Map<String, String>) = withContext(Dispatchers.Main) {
        secrets.put("session", cookies.getValue(Site.SESSION))
        cookies[Site.DEVICE]?.takeIf { it.isNotEmpty() }?.let { secrets.put("device", it) }
        start("server", base, login = true)
        // Le foto già presenti sul telefono vanno mandate al server.
        prefs.edit().putStringSet("receipts", host.receiptIds().toSet()).apply()
    }

    fun connectKey(rawUrl: String, key: String, phrase: String) {
        secrets.put("accessKey", key.trim())
        setPassphrase(phrase)
        start("server", Site.clean(rawUrl), login = false)
    }

    fun connectDrive(phrase: String, googleAccount: String) {
        prefs.edit().putString("account", googleAccount).apply()
        setPassphrase(phrase)
        start("drive", url, login = false)
    }

    fun setPassphrase(phrase: String) {
        passphrase = phrase
        codec = null
        secrets.put("passphrase", if (host.lockEnabled) "" else phrase)
    }

    private fun start(name: String, base: String, login: Boolean) {
        provider = name
        remote = null
        codec = null
        // Alla (ri)connessione si rilegge tutto e si ripubblica il proprio file.
        prefs.edit().putString("provider", name).putString("url", base).putBoolean("login", login)
            .putBoolean("dirty", true).remove("versions").apply()
        status = "idle"
        message = ""
        schedule(0)
    }

    fun disconnect() {
        val base = url
        val session = secrets.get("session")
        if (direct && session.isNotEmpty()) scope.launch(Dispatchers.IO) { runCatching { Site.logout(base, session) } }
        pending?.cancel()
        listOf("session", "accessKey", "passphrase", "device").forEach { secrets.put(it, "") }
        passphrase = ""
        codec = null
        remote = null
        provider = "off"
        status = "off"
        message = ""
        conflicts = emptyList()
        prefs.edit().putString("provider", "off").putBoolean("login", false).remove("versions").remove("conflicts").remove("lastSync").remove("account").apply()
    }

    private fun remote(): Remote = remote ?: run {
        val made = if (provider == "drive") DriveRemote { GoogleDrive.token(context, account) }
        else if (direct) {
            val cookie = secrets.get("session")
            ServerRemote(url) { mapOf("Cookie" to "${Site.SESSION}=$cookie") }
        } else {
            val key = secrets.get("accessKey")
            ServerRemote(url) { mapOf("Authorization" to "Bearer $key") }
        }
        made.also { remote = it }
    }

    private fun codec(): Codec? = if (direct) GzipCodec else codec ?: passphrase.takeIf { it.isNotEmpty() }?.let { CipherCodec(it).also { c -> codec = c } }

    // ---------------------------------------------------------------- sincronizzazione

    /** Una alla volta. Restituisce `true` se tutto è andato a buon fine. */
    suspend fun run(): Boolean = mutex.withLock {
        if (provider == "off" || host.book == null) return false
        val codec = codec() ?: run {
            status = "passphrase"
            return false
        }
        status = "syncing"
        try {
            val remote = remote()
            val own = "snap-${host.deviceId}.quattrino"
            val files = withContext(Dispatchers.IO) { remote.list() }
            val versions = JSONObject(prefs.getString("versions", "{}")!!)
            val lastSync = prefs.getString("lastSync", SEED_HLC)!!
            var unreadable = false
            var newer = false
            for (f in files) {
                if (f.name == own || !DEVICE_FILE.matches(f.name) || versions.optString(f.name) == f.version) continue
                val bytes = withContext(Dispatchers.IO) { remote.read(f.name) }
                try {
                    val snapshot = withContext(Dispatchers.Default) { codec.decode(bytes)?.let { parseRemoteDocument(String(it, Charsets.UTF_8)) } } ?: continue
                    val book = host.book ?: return false
                    val (changed, found) = book.merge(snapshot, lastSync)
                    addConflicts(found)
                    if (changed) host.applied()
                    versions.put(f.name, f.version)
                } catch (e: BookException) {
                    // Passphrase errata: non si pubblica nulla, si creerebbero due archivi con chiavi diverse.
                    if (e.code == "wrong-passphrase") {
                        status = "wrong"
                        setPassphrase("")
                        return false
                    }
                    if (e.code == "backup-newer") newer = true else unreadable = true
                } catch (e: java.io.IOException) {
                    unreadable = true
                }
            }
            val book = host.book ?: return false
            val at = revision
            val stamp = book.currentStamp()
            if (dirty || files.none { it.name == own }) {
                val text = book.syncDocument()
                withContext(Dispatchers.IO) { remote.write(own, codec.encode(text.toByteArray())) }
                if (revision == at) prefs.edit().putBoolean("dirty", false).apply()
            }
            val clean = !unreadable && !newer
            lastAt = System.currentTimeMillis()
            prefs.edit().putString("versions", versions.toString()).putLong("lastAt", lastAt)
                .apply { if (clean) putString("lastSync", stamp) }.apply()
            status = if (clean) "idle" else "error"
            message = if (newer) "sy.newer" else if (unreadable) "sy.unreadable" else ""
            if (direct) flushReceipts()
            clean
        } catch (e: SyncError) {
            status = if (e.kind == "offline") "offline" else if (e.kind == "auth") "auth" else "error"
            message = e.message ?: ""
            false
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            status = "error"
            message = e.message ?: ""
            false
        }
    }

    /** Cancella i file dei dispositivi e li ricrea da questo telefono (passphrase dimenticata o da cambiare). */
    suspend fun reset(newPassphrase: String, collectFirst: Boolean): Boolean {
        // Cambiando frase prima si raccoglie tutto: se qualcosa non si legge, non si cancella nulla.
        if (collectFirst && !run()) return false
        return try {
            mutex.withLock {
                val remote = remote()
                withContext(Dispatchers.IO) { remote.list().filter { DEVICE_FILE.matches(it.name) }.forEach { remote.remove(it.name) } }
                setPassphrase(newPassphrase)
                prefs.edit().remove("versions").putBoolean("dirty", true).apply()
            }
            run()
        } catch (e: SyncError) {
            status = "error"
            message = e.message ?: ""
            false
        }
    }

    // ---------------------------------------------------------------- foto e copie giornaliere

    fun receiptAdded(id: String) {
        if (!direct) return
        prefs.edit().putStringSet("receipts", prefs.getStringSet("receipts", emptySet())!! + id).apply()
        schedule(1000)
    }

    private suspend fun flushReceipts() {
        val server = remote() as? ServerRemote ?: return
        for (id in prefs.getStringSet("receipts", emptySet())!!.toList()) {
            val data = host.receipt(id)
            if (data != null) withContext(Dispatchers.IO) { server.call("PUT", "receipts/$id", data) }
            prefs.edit().putStringSet("receipts", prefs.getStringSet("receipts", emptySet())!! - id).apply()
        }
    }

    /** Scarica dal server una foto che questo telefono non ha. */
    suspend fun downloadReceipt(id: String): ByteArray? {
        if (!direct) return null
        val server = remote() as? ServerRemote ?: return null
        return withContext(Dispatchers.IO) { runCatching { server.call("GET", "receipts/$id").body }.getOrNull() }
    }

    suspend fun copies(): List<Pair<String, String>> {
        val server = remote() as? ServerRemote ?: return emptyList()
        return withContext(Dispatchers.IO) { server.copies() }
    }

    /** I dati di una copia giornaliera, già validati. */
    suspend fun readCopy(day: String, name: String): JSONObject {
        val server = remote() as? ServerRemote ?: throw SyncError("remote", "Non disponibile.")
        val codec = codec() ?: throw SyncError("auth", "Manca la passphrase.")
        return withContext(Dispatchers.IO) {
            val plain = codec.decode(server.readCopy(day, name)) ?: throw SyncError("remote", "Copia non leggibile.")
            parseRemoteDocument(String(plain, Charsets.UTF_8))
        }
    }

    // ---------------------------------------------------------------- conflitti

    private fun loadConflicts(): List<Conflict> = runCatching {
        val a = JSONArray(prefs.getString("conflicts", "[]"))
        (0 until a.length()).map { a.getJSONObject(it) }
            .map { Conflict(it.getString("table"), it.getString("id"), it.getJSONObject("loser"), it.getBoolean("remoteWon"), it.getString("key")) }
    }.getOrDefault(emptyList())

    private fun saveConflicts(list: List<Conflict>) {
        conflicts = list
        val a = JSONArray()
        list.forEach { a.put(JSONObject().put("table", it.table).put("id", it.id).put("loser", it.loser).put("remoteWon", it.remoteWon).put("key", it.key)) }
        prefs.edit().putString("conflicts", a.toString()).apply()
    }

    private fun addConflicts(found: List<Conflict>) {
        if (found.isEmpty()) return
        val seen = conflicts.map { "${it.table}/${it.id}/${it.key}" }.toSet()
        saveConflicts((found.filter { "${it.table}/${it.id}/${it.key}" !in seen } + conflicts).take(50))
    }

    fun dismissAll() = saveConflicts(emptyList())

    fun dismiss(c: Conflict) = saveConflicts(conflicts - c)
}
