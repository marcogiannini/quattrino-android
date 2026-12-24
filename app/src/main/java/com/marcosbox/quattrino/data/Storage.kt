package com.marcosbox.quattrino.data

import android.content.Context
import android.util.AtomicFile
import java.io.File
import java.util.UUID

/** Un file nella memoria privata dell'app, scritto in modo atomico; con il blocco è cifrato. */
class Storage(context: Context) {
    private val file = File(context.filesDir, "quattrino.json")
    private val atomic = AtomicFile(file)
    private val receipts = File(context.filesDir, "receipts")
    val prefs = context.getSharedPreferences("app", Context.MODE_PRIVATE)
    // Fuori dal backup di Android: due telefoni non devono avere lo stesso identificativo.
    val device: String = File(context.noBackupFilesDir, "device").let { f ->
        f.takeIf { it.isFile }?.readText()?.takeIf { it.matches(Regex("[0-9a-f]{8}")) }
            ?: UUID.randomUUID().toString().take(8).also { f.writeText(it) }
    }

    private var vault: Vault? = null
    val lockEnabled: Boolean get() = vault != null

    /** Vero se il file c'era ma non si leggeva (ne resta una copia). */
    var unreadable = false
        private set

    private fun bytes(): ByteArray? = try { atomic.readFully() } catch (e: java.io.FileNotFoundException) { null }

    fun isLocked(): Boolean = vault == null && bytes()?.let(Vault::isEncrypted) == true

    fun load(): Book {
        val raw = bytes() ?: return Book.empty(device)
        return parse(raw, vault?.decrypt(raw) ?: raw)
    }

    /** Lancia `BookException("wrong-passphrase")` se la frase non è giusta. */
    fun unlock(passphrase: String): Book {
        val raw = bytes() ?: return Book.empty(device)
        val v = Vault(passphrase)
        val plain = v.decrypt(raw)
        v.adopt(raw)
        vault = v
        return parse(raw, plain)
    }

    private fun parse(raw: ByteArray, plain: ByteArray): Book = try {
        Book.parse(String(plain, Charsets.UTF_8), device)
    } catch (e: Exception) {
        File(file.parentFile, "quattrino-illeggibile-${System.currentTimeMillis()}.json").writeBytes(raw)
        unreadable = true
        Book.empty(device)
    }

    fun save(book: Book) {
        val plain = book.serialize().toByteArray(Charsets.UTF_8)
        write(vault?.encrypt(plain) ?: plain)
    }

    private fun write(data: ByteArray) {
        val out = atomic.startWrite()
        try {
            out.write(data)
            atomic.finishWrite(out)
        } catch (e: Exception) {
            atomic.failWrite(out)
            throw e
        }
    }

    /** Attiva, cambia (`passphrase` nuova) o toglie (`null`) il blocco, ricifrando anche le foto. */
    fun setLock(book: Book, passphrase: String?) {
        val old = vault
        val next = passphrase?.let { Vault(it) }
        val photos = receipts.listFiles()?.map { f ->
            val raw = f.readBytes()
            val plain = if (old != null && Vault.isEncrypted(raw)) old.decrypt(raw) else raw
            f to (next?.encrypt(plain) ?: plain)
        }.orEmpty()
        val data = book.serialize().toByteArray(Charsets.UTF_8)
        write(next?.encrypt(data) ?: data)
        photos.forEach { (f, b) -> f.writeBytes(b) }
        vault = next
    }

    /** Dimentica la chiave: i dati tornano leggibili solo con la frase. */
    fun lock() { vault = null }

    fun saveReceipt(jpeg: ByteArray): String {
        val id = "rx-" + UUID.randomUUID()
        receipts.mkdirs()
        File(receipts, id).writeBytes(vault?.encrypt(jpeg) ?: jpeg)
        return id
    }

    fun receiptIds(): List<String> = receipts.list()?.toList().orEmpty()

    fun putReceipt(id: String, jpeg: ByteArray) {
        receipts.mkdirs()
        File(receipts, id).writeBytes(vault?.encrypt(jpeg) ?: jpeg)
    }

    fun readReceipt(id: String): ByteArray? {
        if (!Regex("[A-Za-z0-9_-]{1,100}").matches(id)) return null
        val f = File(receipts, id)
        if (!f.isFile) return null
        val raw = f.readBytes()
        return if (Vault.isEncrypted(raw)) vault?.decrypt(raw) else raw
    }
}
