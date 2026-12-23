package com.marcosbox.quattrino.data

import android.content.Context
import android.util.AtomicFile
import java.io.File
import java.util.UUID

/** Un solo file nella memoria privata dell'app, scritto in modo atomico. */
class Storage(context: Context) {
    private val file = File(context.filesDir, "quattrino.json")
    private val atomic = AtomicFile(file)
    private val prefs = context.getSharedPreferences("app", Context.MODE_PRIVATE)
    private val device: String = prefs.getString("device", null)
        ?: UUID.randomUUID().toString().take(8).also { prefs.edit().putString("device", it).apply() }

    /** Messaggio se il file c'era ma non si leggeva (ne resta una copia). */
    var problem: String? = null
        private set

    fun load(): Book {
        val bytes = try { atomic.readFully() } catch (e: java.io.FileNotFoundException) { return Book.empty(device) }
        return try {
            Book.parse(String(bytes, Charsets.UTF_8), device)
        } catch (e: Exception) {
            File(file.parentFile, "quattrino-illeggibile-${System.currentTimeMillis()}.json").writeBytes(bytes)
            problem = "I dati salvati non si leggono. Ne ho conservata una copia: importa un backup."
            Book.empty(device)
        }
    }

    fun save(book: Book) {
        val out = atomic.startWrite()
        try {
            out.write(book.serialize().toByteArray(Charsets.UTF_8))
            atomic.finishWrite(out)
        } catch (e: Exception) {
            atomic.failWrite(out)
            throw e
        }
    }
}
