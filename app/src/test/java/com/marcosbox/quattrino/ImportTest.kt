package com.marcosbox.quattrino

import com.marcosbox.quattrino.data.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class ImportTest {
    private val day = LocalDate.of(2026, 11, 1)
    private var clock = 1_793_520_000_000L

    private fun book(device: String = "aaaa1111") = Book.empty(device) { clock }.apply {
        saveAccount("acc-a", "Banca A", 0, LocalDate.of(2026, 1, 1))
        saveAccount("acc-b", "Banca B", 0, LocalDate.of(2026, 1, 1))
    }

    private fun file(body: String, account: String? = null, header: String = "Data;Importo;Nota") =
        ImportFile(findTable(parseCsv("$header\n$body"))!!, false) { account }

    private fun Book.plan(vararg f: ImportFile) = planFiles(f.toList(), categories(), transactions(), true, accountIds = accounts().map { it.id }.toSet())
    private fun Book.dups(f: ImportFile) = plan(f).single().items.map { it.duplicate }
    private fun Book.import(vararg f: ImportFile) = commitImport(this, plan(*f).flatMap { it.items }, true)

    @Test fun accountsAndDuplicates() {
        var b = book().import(file("01/11/2026;-5;Bar  Centrale", "acc-a")).book
        val tx = b.transactions().single()
        assertEquals("acc-a", tx.accountId)
        // La categoria cambiata dopo non conta; il conto sì, ma chi non ce l'ha vale per tutti.
        b.save(tx.id, TxInput(false, 500, "cat-casa", day, tx.note, accountId = "acc-a"))
        assertEquals(listOf(true), b.dups(file("01/11/2026;-5;bar centrale", "acc-a")))
        assertEquals(listOf(false), b.dups(file("01/11/2026;-5;bar centrale", "acc-b")))
        assertEquals(listOf(true, false), b.dups(file("01/11/2026;-5;bar centrale\n01/11/2026;-5;bar centrale")))
        b = b.import(file("02/11/2026;-5;bar")).book
        assertEquals(listOf(true), b.dups(file("02/11/2026;-5;bar", "acc-b")))
    }

    @Test fun withoutNoteTheCategoryStillCounts() {
        val h = "Data;Importo;Categoria"
        val b = book().import(file("01/11/2026;-5;Casa", header = h)).book
        assertEquals(listOf(false), b.dups(file("01/11/2026;-5;Alimentari", header = h)))
        assertEquals(listOf(true), b.dups(file("01/11/2026;-5;Casa", header = h)))
    }

    @Test fun overlappingFiles() {
        val one = "01/11/2026;-3;caffè\n01/11/2026;-3;caffè\n02/11/2026;-9;libro"
        val two = "01/11/2026;-3;caffè\n01/11/2026;-3;caffè\n03/11/2026;-4;pane"
        val (b, n) = book().import(file(one, "acc-a"), file(two, "acc-a"), file(one, "acc-b"))
        assertEquals(7, n)
        assertEquals(4, b.transactions().count { it.accountId == "acc-a" })
        assertEquals(0, b.import(file(two, "acc-a"), file(one, "acc-a"), file(one, "acc-b")).count)
    }

    @Test fun undo() {
        val start = book()
        start.save(null, TxInput(false, 100, "cat-casa", day, "mia"))
        val h = "Data;Importo;Nota;Categoria"
        val (b, n, receipt) = start.import(file("01/11/2026;-3;a;Cani\n01/11/2026;-4;b;Gatti\n01/11/2026;-5;c;gatti", header = h))
        assertEquals(3, n)
        val saved = ImportReceipt.decode(receipt!!.encode())!!
        assertEquals(receipt, saved)
        b.save(null, TxInput(false, 100, "cat-casa", day, "dopo"))
        val edited = b.transactions().first { it.note == "b" }
        b.save(edited.id, TxInput(false, 400, edited.categoryId, day, "b corretta"))
        assertEquals(2 to 1, b.importedBy(saved))
        assertEquals(2, b.undoImport(saved))
        assertEquals(setOf("mia", "dopo", "b corretta"), b.transactions().map { it.note }.toSet())
        assertTrue(b.categories().first { it.name == "Cani" }.archived)
        assertFalse(b.categories().first { it.name == "Gatti" }.archived)
        assertEquals(0, b.undoImport(saved))
        assertEquals(1, b.import(file("01/11/2026;-3;a;Cani", header = h)).count)
    }

    @Test fun duplicateFinderRespectsAccounts() {
        val b = book()
        val x = TxInput(false, 500, "cat-casa", day, "x")
        val bare = b.save(null, x)
        b.save(null, x.copy(accountId = "acc-a"))
        assertEquals(listOf(bare), duplicateTransactions(b.transactions(), b.categories()).single().extra)
        b.delete(bare)
        b.save(null, x.copy(accountId = "acc-b"))
        assertTrue(duplicateTransactions(b.transactions(), b.categories()).isEmpty())
    }
}
