package com.marcosbox.quattrino.data

import java.nio.ByteBuffer
import java.security.SecureRandom
import java.text.Normalizer
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Cifratura con passphrase, nello stesso formato della web app:
 * "QTR1" | iterazioni (u32) | salt (16) | iv (12) | testo cifrato + tag (AES-256-GCM, PBKDF2-SHA256).
 */
class Vault(private val passphrase: String, private val iterations: Int = 600_000) {
    private val random = SecureRandom()
    private var salt = ByteArray(16).also { random.nextBytes(it) }
    private val keys = HashMap<String, SecretKeySpec>()

    companion object {
        private val MAGIC = "QTR1".toByteArray()
        private const val AAD = 24
        private const val HEADER = 36
        fun isEncrypted(b: ByteArray) = b.size > HEADER && b.copyOfRange(0, 4).contentEquals(MAGIC)
    }

    private fun key(salt: ByteArray, rounds: Int): SecretKeySpec = keys.getOrPut("$rounds:${salt.joinToString(",")}") {
        val chars = Normalizer.normalize(passphrase, Normalizer.Form.NFKC).toCharArray()
        val spec = PBEKeySpec(chars, salt, rounds, 256)
        SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded, "AES")
    }

    fun encrypt(plain: ByteArray): ByteArray {
        val iv = ByteArray(12).also { random.nextBytes(it) }
        val head = ByteBuffer.allocate(HEADER).put(MAGIC).putInt(iterations).put(salt).put(iv).array()
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key(salt, iterations), GCMParameterSpec(128, iv))
        c.updateAAD(head, 0, AAD)
        return head + c.doFinal(plain)
    }

    /** Lancia `BookException("wrong-passphrase")` se la frase è errata o il file è alterato. */
    fun decrypt(blob: ByteArray): ByteArray {
        if (!isEncrypted(blob)) throw BookException("backup-corrupt")
        val rounds = ByteBuffer.wrap(blob, 4, 4).int
        if (rounds !in 1_000..5_000_000) throw BookException("backup-corrupt")
        val fileSalt = blob.copyOfRange(8, AAD)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key(fileSalt, rounds), GCMParameterSpec(128, blob.copyOfRange(AAD, HEADER)))
        c.updateAAD(blob, 0, AAD)
        val plain = try {
            c.doFinal(blob, HEADER, blob.size - HEADER)
        } catch (e: java.security.GeneralSecurityException) {
            throw BookException("wrong-passphrase")
        }
        return plain
    }

    /** Riusa il salt di un file già aperto: la chiave si deriva una volta sola per sessione. */
    fun adopt(blob: ByteArray) {
        if (isEncrypted(blob) && ByteBuffer.wrap(blob, 4, 4).int == iterations) salt = blob.copyOfRange(8, AAD)
    }
}
