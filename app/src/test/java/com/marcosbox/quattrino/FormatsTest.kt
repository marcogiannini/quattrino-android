package com.marcosbox.quattrino

import com.marcosbox.quattrino.data.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class FormatsTest {
    private fun book() = Book.empty("aaaa1111") { 1_798_000_000_000 }
    private val names = mapOf("cat-casa" to "Casa", "cat-telefono" to "Telefono e internet", "cat-stipendio" to "Stipendio")
    private fun table(b: Book) = exportTable(b.transactions(), "Data;Tipo;Categoria;Importo;Pagamento;Nota", "Entrata", "Uscita", { names.getValue(it) }, { "Bonifico" })

    @Test fun everyFormatComesBackEqualAndWithoutDuplicates() {
        val b = book()
        b.save(null, TxInput(false, 123456, "cat-casa", LocalDate.parse("2026-01-31"), "Più  spazi & <tag> \"virgolette\" €", "transfer"))
        b.save(null, TxInput(true, 5, "cat-stipendio", LocalDate.parse("2026-02-28")))
        b.save(null, TxInput(false, 2790, "cat-telefono", LocalDate.parse("2024-02-29"), "=1+1"))
        val xlsx = toXlsx(b.transactions(), "Data;Tipo;Categoria;Importo;Pagamento;Nota", "Entrata", "Uscita", { names.getValue(it) }, { "Bonifico" })
        for (data in listOf(xlsx, toXls(table(b)), toOdf(table(b), false), toOdf(table(b), true))) {
            val plan = planImport(readImportFile(data).single().table!!, b.categories(), b.transactions(), false, true)
            assertEquals(emptyList<Any>(), plan.errors)
            assertEquals(listOf(2790L, 123456L, 5L), plan.items.map { it.input.cents })
            assertEquals("Più  spazi & <tag> \"virgolette\" €", plan.items[1].input.note)
            assertEquals("transfer", plan.items[1].input.payment)
            assertTrue(plan.items.all { it.duplicate })
        }
    }

    @Test fun bigXlsUsesMoreSheetsAndDifat() {
        val day = DateCell(LocalDate.parse("2026-03-01"))
        fun big(n: Int, note: String) = ExportTable("Data;Tipo;Categoria;Importo;Pagamento;Nota".split(';'), List(n) { listOf(day, TextCell("Uscita"), TextCell("Casa"), AmountCell(-1L - it), TextCell(""), TextCell("$it$note")) })
        assertEquals(listOf(2001, 1001), readXls(toXls(big(3000, "è"), 2000)).map { it.rows.size })
        val data = toXls(big(19000, "x".repeat(190)))
        assertTrue(data.size > 7_200_000)
        assertEquals("18999" + "x".repeat(190), readXls(data)[0].rows[19000][5])
    }

    @Test fun damagedFilesAreRejected() {
        val xls = toXls(table(book()))
        for (n in listOf(8, 100, 600, 3000)) assertThrows(BookException::class.java) { readXls(xls.copyOf(n)) }
        val random = java.util.Random(7)
        repeat(400) {
            val x = xls.copyOf()
            repeat(6) { x[random.nextInt(x.size)] = random.nextInt().toByte() }
            try { readXls(x) } catch (e: BookException) { assertEquals("xls", e.code.take(3)) }
        }
        val odt = toOdf(table(book()), true)
        for (n in listOf(100, 500)) assertThrows(BookException::class.java) { readOdf(odt.copyOf(n)) }
    }

    private val qif = "!Account\nNMy Vodafone\nTCash\n^\n!Type:Cash\nD18/04/24\nT-93,63\nLAbitazione:Telefono\n^\nD20/03/26\nT0,00\n^\n" +
        "D21/03/26\nT-50,00\nPStazione\nMpieno\nLAuto:Carburante\n^\nD22/03/26\nT-100,00\nL[Conto]\n^\n" +
        "D23/03/26\nT-30,00\nPSpesa\nSAlimentari\n$-20,00\nSCasa:Pulizia\nEdetersivi\n$-10,00\n^\nD24/03/26\nT1.500,00\nLStipendio"

    @Test fun qif() {
        val q = parseQif(qif)
        assertEquals(listOf("18/04/2024", "-93,63", "Abitazione:Telefono", ""), q.table.rows[0])
        assertEquals(listOf("23/03/2026", "-10,00", "Casa:Pulizia", "Spesa — detersivi"), q.table.rows[3])
        assertEquals(5, q.table.rows.size)
        assertEquals(listOf(1, 1, 0), listOf(q.transfers, q.zero, q.investments))
        assertEquals(false, q.monthFirst)
        assertEquals("My Vodafone", q.accountName)
        assertEquals("My Vodafone", q.withAccountNotes().rows[0][3])

        val b = book()
        val mapping = mapOf(mappingKey("Abitazione:Telefono", false) to "cat-telefono")
        val plan = planImport(q.table, b.categories(), emptyList(), false, true, mapping = mapping)
        assertEquals("cat-telefono", plan.items[0].input.categoryId)
        assertEquals(listOf("Abitazione:Telefono", "Auto:Carburante", "Casa:Pulizia"), plan.unmatched.map { it.name })
        val (next, n) = commitImport(b, plan, true)
        assertEquals(5, n)
        assertTrue(planImport(q.table, next.categories(), next.transactions(), false, true, mapping = mapping).items.all { it.duplicate })
        assertEquals(6, planImport(parseQif(qif.replace("D18/04/24", "Dieri")).table, b.categories(), emptyList(), false, true).errors.single().first)
    }

    @Test fun qifDatesAndGuesses() {
        assertEquals(listOf("1/15/2026", "1/5/2006", "12/31/1998", "15/1/2026", "2026-01-15"), listOf("1/15'26", "1/ 5' 6", "12/31/98", "15.1.26", "2026-01-15").map(::normalizeQifDate))
        assertEquals(true, parseQif("!Type:Bank\nD1/15'26\nT-1,234.56\n^").monthFirst)
        val source = readImportFile("!Type:Cash\r\nD21/07/21\r\nT-76,61\r\nLAbitazione:Elettricità\r\n^\r\n".toByteArray(charset("windows-1252"))).single()
        assertEquals("Abitazione:Elettricità", source.qif!!.table.rows.single()[2])
        val all = book().categories()
        assertEquals(
            listOf("cat-telefono", "cat-utenze", "cat-auto", "cat-casa", null),
            listOf("Abitazione:Telefono", "Abitazione:Elettricità", "Auto:Carburante", "Abitazione", "Xyz").map { guessCategory(it, false, all) },
        )
        assertEquals("cat-stipendio", guessCategory("Salary", true, all))
    }
}
