package com.marcosbox.quattrino.sync

import com.marcosbox.quattrino.data.BookException
import com.marcosbox.quattrino.data.Vault
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/** Come si trasformano i dati prima di lasciarli al server o a Drive. */
interface Codec {
    fun encode(plain: ByteArray): ByteArray
    /** `null` = file che in questa modalità si ignora. */
    fun decode(blob: ByteArray): ByteArray?
}

/** Con passphrase: cifrato come fa la web app. */
class CipherCodec(passphrase: String) : Codec {
    private val vault = Vault(passphrase)
    override fun encode(plain: ByteArray) = vault.encrypt(plain)
    override fun decode(blob: ByteArray) = vault.decrypt(blob)
}

private const val MAX_PLAIN = 40 * 1024 * 1024

/** Sito con accesso: i dati sono solo compressi, li protegge l'accesso. */
object GzipCodec : Codec {
    override fun encode(plain: ByteArray): ByteArray = ByteArrayOutputStream().also { out -> GZIPOutputStream(out).use { it.write(plain) } }.toByteArray()

    override fun decode(blob: ByteArray): ByteArray? {
        if (Vault.isEncrypted(blob)) return null
        val out = ByteArrayOutputStream()
        GZIPInputStream(ByteArrayInputStream(blob)).use { input ->
            val chunk = ByteArray(32 * 1024)
            while (true) {
                val n = input.read(chunk)
                if (n < 0) break
                out.write(chunk, 0, n)
                if (out.size() > MAX_PLAIN) throw BookException("backup-corrupt")
            }
        }
        return out.toByteArray()
    }
}
