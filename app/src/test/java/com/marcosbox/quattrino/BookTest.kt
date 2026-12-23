package com.marcosbox.quattrino

import com.marcosbox.quattrino.data.BackupException
import com.marcosbox.quattrino.data.Book
import com.marcosbox.quattrino.data.parseCents
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.File
import java.time.LocalDate

class BookTest {
    private val day = LocalDate.parse("2026-12-23")
    private fun book(device: String = "aaaa1111") = Book.empty(device) { 1_798_000_000_000 }

    @Test fun amounts() {
        assertEquals(1250L, parseCents("12,5"))
        assertEquals(123456L, parseCents("1.234,56"))
        assertEquals(123400L, parseCents("1.234"))
        assertNull(parseCents("0"))
        assertNull(parseCents("abc"))
        assertNull(parseCents("1,234"))
    }

    @Test fun saveEditDeleteAndReload() {
        val b = book()
        b.save(null, false, 500, "cat-alimentari", day, " pane ", "cash")
        val id = b.transactions().single().id
        b.save(id, false, 700, "cat-casa", day, "", null)
        val reloaded = Book.parse(b.serialize(), "aaaa1111")
        assertEquals(700L, reloaded.transactions().single().cents)
        assertNull(reloaded.transactions().single().payment)
        reloaded.delete(id)
        assertEquals(0, reloaded.transactions().size)
    }

    @Test fun backupGoesToAnotherPhoneOnce() {
        val a = book()
        a.save(null, true, 160000, "cat-stipendio", day, "", "transfer")
        a.addCategory("Orto", false)
        val b = book("bbbb2222")
        assertEquals(2, b.importBackup(a.exportBackup()))
        assertEquals(0, b.importBackup(a.exportBackup()))
        assertEquals(160000L, b.transactions().single().cents)
    }

    @Test fun rejectsForeignAndBrokenFiles() {
        val b = book()
        assertThrows(BackupException::class.java) { b.importBackup("{\"app\":\"altro\"}") }
        assertThrows(BackupException::class.java) { b.importBackup("non json") }
    }

    @Test fun monthlyRuleOnTheThirtyFirst() {
        val b = book()
        val rule = """{"app":"quattrino","snapshot":{"schema":4,"settings":{"currency":"EUR","locale":"it-IT","updatedAt":"0000000000000-00000-seed"},
            "recurring":{"r1":{"id":"r1","type":"expense","amountCents":1000,"categoryId":"cat-casa","note":"","frequency":"monthly",
            "startDate":"2026-01-31","endDate":null,"updatedAt":"1767000000000-00000-web"}}}}"""
        b.importBackup(rule)
        assertEquals(3, b.generateRecurring(LocalDate.parse("2026-03-31")))
        assertEquals(0, b.generateRecurring(LocalDate.parse("2026-03-31")))
        assertEquals(listOf("r1-2026-03-31", "r1-2026-02-28", "r1-2026-01-31"), b.transactions().map { it.id })
    }

    /** Il file prodotto viene poi letto in CI dal lettore della web app. */
    @Test fun writesSampleBackup() {
        val b = book()
        b.save(null, false, 123, "cat-salute", day, "prova", "debit")
        b.addCategory("Orto", false)
        File("build").mkdirs()
        File("build/sample-backup.json").writeText(b.exportBackup())
    }
}
