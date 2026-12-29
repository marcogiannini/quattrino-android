package com.marcosbox.quattrino

import org.junit.Assert.assertFalse
import com.marcosbox.quattrino.data.parseRemoteDocument
import org.json.JSONObject
import com.marcosbox.quattrino.data.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class BookTest {
    private val day = LocalDate.parse("2026-12-23")
    private fun book(device: String = "aaaa1111") = Book.empty(device) { 1_798_000_000_000 }
    private fun spend(cents: Long, cat: String = "cat-alimentari", date: LocalDate = day, account: String? = null) =
        TxInput(false, cents, cat, date, accountId = account)

    @Test fun amounts() {
        assertEquals(1250L, parseCents("12,5"))
        assertEquals(123456L, parseCents("1234,56"))
        assertEquals(1250L, parseCents("12.50"))
        assertNull(parseCents("1.234,56"))
        assertEquals(123456L, parseFileCents("1.234,56"))
        assertNull(parseCents("1.234"))
        assertEquals(123400L, parseFileCents("1.234"))
        assertNull(parseCents("0"))
        assertNull(parseCents("abc"))
        assertNull(parseCents("1,234"))
        assertEquals(-500L, parseBalance("-5"))
        assertEquals(0L, parseBalance(""))
    }

    @Test fun transfersAmongMovements() {
        val b = book()
        b.saveAccount(null, "Banca", 0, day)
        b.saveAccount(null, "Contanti", 0, day)
        val (x, y) = b.accounts().map { it.id }
        val first = b.save(null, spend(100))
        b.saveTransfer(null, x, y, 500, day, "")
        val last = b.save(null, spend(200))
        val tr = b.transfers().single().id
        assertEquals(listOf(last, tr, first), movements(b.transactions(), b.transfers()).map { it.tx?.id ?: it.transfer!!.id })
        b.saveTransfer(tr, y, x, 700, day.plusDays(1), "x")
        assertEquals(listOf(y, x, 700L), b.transfers().single().let { listOf(it.fromId, it.toId, it.cents) })
        b.deleteTransfer(tr)
        assertEquals(0, b.transfers().size)
        assertThrows(BookException::class.java) { b.saveTransfer(tr, x, y, 1, day, "") }
        b.restoreTransfer(tr)
        b.deleteAccount(y)
        b.saveTransfer(tr, y, x, 800, day, "")
        assertEquals(800L, b.transfers().single().cents)
        assertThrows(BookException::class.java) { b.saveTransfer(tr, x, y, 1, day, "") }
        assertThrows(BookException::class.java) { b.saveTransfer(null, y, x, 1, day, "") }
        assertEquals(1, Book.parse(b.serialize(), "aaaa1111").transfers().size)
    }

    @Test fun saveEditDeleteRestoreAndReload() {
        val b = book()
        val id = b.save(null, TxInput(false, 500, "cat-alimentari", day, " pane ", "cash"))
        b.save(id, spend(700, "cat-casa"))
        val reloaded = Book.parse(b.serialize(), "aaaa1111")
        assertEquals(700L, reloaded.transactions().single().cents)
        assertNull(reloaded.transactions().single().payment)
        reloaded.delete(id)
        assertEquals(0, reloaded.transactions().size)
        reloaded.restore(id)
        assertEquals(1, reloaded.transactions().size)
        assertThrows(BookException::class.java) { reloaded.save(null, spend(100, "cat-stipendio")) }
    }

    @Test fun accountsBudgetsAndGoals() {
        val b = book()
        b.saveAccount(null, "Banca", 100_000, day.minusDays(10))
        b.saveAccount(null, "Contanti", 0, day.minusDays(10))
        val (bank, cash) = b.accounts()
        b.save(null, spend(2_000, account = bank.id))
        b.saveTransfer(null, bank.id, cash.id, 5_000, day, "prelievo")
        assertEquals(93_000L, accountBalance(bank, b.transactions(), b.transfers(), day))
        assertEquals(5_000L, accountBalance(cash, b.transactions(), b.transfers(), day))
        b.setBudget(null, 2_400)
        b.setBudget("cat-alimentari", 1_000)
        val s = budgetStatuses(b.budgets(), b.transactions(), YearMonth.from(day)).associateBy { it.budget.categoryId }
        assertEquals("warning", s[null]!!.state)
        assertEquals("over", s["cat-alimentari"]!!.state)
        b.setArchived("cat-alimentari", true)
        assertEquals(1, b.budgets().size)
        b.saveGoal(null, "Vacanze", 30_000, 0, LocalDate.parse("2027-02-10"))
        assertEquals(10_000L, goalStatus(b.goals().single(), day).monthly)
        assertThrows(BookException::class.java) { b.saveTransfer(null, bank.id, bank.id, 1, day, "") }
    }

    @Test fun monthlyRuleOnTheThirtyFirst() {
        val b = book()
        b.saveRule(Rule("", false, 1000, "cat-casa", "", "monthly", LocalDate.parse("2026-01-31"), null))
        assertEquals(3, b.generateRecurring(LocalDate.parse("2026-03-31")))
        assertEquals(0, b.generateRecurring(LocalDate.parse("2026-03-31")))
        val id = b.rules().single().id
        assertEquals(listOf("$id-2026-03-31", "$id-2026-02-28", "$id-2026-01-31"), b.transactions().map { it.id })
        assertEquals(LocalDate.parse("2026-04-30"), upcoming(b.rules(), b.knownIds(), LocalDate.parse("2026-04-01")).single().date)
    }

    @Test fun backupGoesToAnotherPhoneOnceAndCanReplace() {
        val a = book()
        a.save(null, TxInput(true, 160000, "cat-stipendio", day, payment = "transfer"))
        a.addCategory("Orto", "expense")
        val b = book("bbbb2222")
        assertEquals(2, b.importBackup(a.exportBackup()))
        assertEquals(0, b.importBackup(a.exportBackup()))
        b.save(null, spend(5))
        b.replaceAll(a.exportBackup())
        assertEquals(160000L, b.transactions().single().cents)
    }

    @Test fun rejectsForeignAndBrokenFiles() {
        val b = book()
        assertThrows(BookException::class.java) { b.importBackup("{\"app\":\"altro\"}") }
        assertThrows(BookException::class.java) { b.importBackup("non json") }
    }

    @Test fun encryption() {
        val blob = Vault("una frase lunga", 1000).encrypt("ciao".toByteArray())
        assertTrue(Vault.isEncrypted(blob))
        assertEquals("ciao", String(Vault("una frase lunga", 1000).decrypt(blob)))
        assertThrows(BookException::class.java) { Vault("sbagliata", 1000).decrypt(blob) }
    }

    @Test fun csvRoundTrip() {
        val a = book()
        a.save(null, TxInput(false, 1234, "cat-casa", day, "=SOMMA(1)", "cash"))
        val csv = toCsv(a.transactions(), "Data;Tipo;Categoria;Importo;Pagamento;Nota", "Entrata", "Uscita", { "Casa" }, { "Contanti" })
        val b = book("bbbb2222")
        val plan = planImport(findTable(parseCsv(csv))!!, b.categories(), b.transactions(), false, true)
        val (next, n) = commitImport(b, plan, true)
        assertEquals(1, n)
        val tx = next.transactions().single()
        assertEquals("=SOMMA(1)", tx.note)
        assertEquals("cash", tx.payment)
        assertEquals(0, b.transactions().size)
        assertTrue(planImport(findTable(parseCsv(csv))!!, next.categories(), next.transactions(), false, true).items.single().duplicate)
    }

    @Test fun readsExcel() {
        val files = mapOf(
            "xl/workbook.xml" to "<workbook xmlns:r=\"r\"><sheets><sheet name=\"Conto\" r:id=\"rId1\"/></sheets></workbook>",
            "xl/_rels/workbook.xml.rels" to "<Relationships><Relationship Id=\"rId1\" Target=\"worksheets/sheet1.xml\"/></Relationships>",
            "xl/styles.xml" to "<styleSheet><cellXfs><xf numFmtId=\"0\"/><xf numFmtId=\"14\"/></cellXfs></styleSheet>",
            "xl/sharedStrings.xml" to "<sst><si><t>Data</t></si><si><t>Importo</t></si></sst>",
            "xl/worksheets/sheet1.xml" to "<worksheet><sheetData><row><c r=\"A1\" t=\"s\"><v>0</v></c><c r=\"B1\" t=\"s\"><v>1</v></c></row>" +
                "<row><c r=\"A2\" s=\"1\"><v>46379</v></c><c r=\"B2\"><v>-12.5</v></c></row></sheetData></worksheet>",
        )
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z -> files.forEach { (n, c) -> z.putNextEntry(ZipEntry(n)); z.write(c.toByteArray()) } }
        val table = findTable(readXlsx(out.toByteArray()).single().rows)!!
        val item = planImport(table, book().categories(), emptyList(), false, true).items.single()
        assertEquals(1250L, item.input.cents)
        assertEquals(false, item.input.income)
        assertEquals(excelDate(46379.0), item.input.date)
    }

    /** Il file prodotto viene poi letto in CI dal lettore della web app. */
    @Test fun writesSampleBackup() {
        val b = book()
        b.saveAccount(null, "Banca", 100, day)
        b.save(null, TxInput(false, 123, "cat-salute", day, "prova", "debit", b.accounts().single().id))
        b.addCategory("Orto", "expense")
        b.setBudget(null, 50_000)
        b.saveGoal(null, "Bici", 30_000, 100, null)
        b.saveRule(Rule("", false, 999, "cat-casa", "affitto", "monthly", day, null))
        File("build").mkdirs()
        File("build/sample-backup.json").writeText(b.exportBackup())
        File("build/sample-backup.quattrino").writeBytes(Vault("passphrase di prova", 1000).encrypt(b.exportBackup().toByteArray()))
    }

    @Test
    fun mergeKeepsNewestAndReportsConflicts() {
        var clock = 1_800_000_000_000L
        val a = Book.empty("aaaaaaaa") { clock }
        a.setBudget(null, 10_000)
        val b = Book(JSONObject(a.serialize()), "bbbbbbbb") { clock }
        val lastSync = a.currentStamp()
        clock += 1000
        a.setBudget(null, 20_000)
        clock += 1000
        b.setBudget(null, 30_000)
        val (changed, conflicts) = a.merge(parseRemoteDocument(b.syncDocument()), lastSync)
        assertTrue(changed)
        assertEquals(1, conflicts.size)
        assertTrue(conflicts[0].remoteWon)
        fun total() = JSONObject(a.serialize()).getJSONObject("budgets").getJSONObject("budget-total").getLong("amountCents")
        assertEquals(30_000L, total())
        a.restoreRecord(conflicts[0].table, conflicts[0].loser)
        assertEquals(20_000L, total())
        assertFalse(a.merge(parseRemoteDocument(a.syncDocument()), lastSync).first)
    }

    @Test
    fun duplicatesProposeHalfOfIdenticalEntries() {
        val b = book()
        repeat(4) { b.save(null, TxInput(false, 900, "cat-alimentari", day, "Taralli", null)) }
        b.save(null, TxInput(false, 901, "cat-alimentari", day, "Taralli", null))
        val groups = duplicateTransactions(b.transactions(), b.categories())
        assertEquals(1, groups.size)
        assertEquals(4, groups[0].items.size)
        assertEquals(2, groups[0].extra.size)
        groups[0].extra.forEach { b.delete(it) }
        assertEquals(3, b.transactions().size)
    }
}
