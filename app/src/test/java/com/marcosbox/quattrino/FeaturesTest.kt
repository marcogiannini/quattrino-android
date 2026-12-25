package com.marcosbox.quattrino

import com.marcosbox.quattrino.data.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class FeaturesTest {
    private val day = LocalDate.parse("2026-12-23")
    private fun book() = Book.empty("aaaa1111") { 1_798_000_000_000 }
    private val all = setOf("cat-salute", "cat-casa", "cat-alimentari")

    @Test fun categoryComesFromPastNotes() {
        val b = book()
        b.save(null, TxInput(false, 900, "cat-salute", day, "Farmacia comunale"))
        b.save(null, TxInput(false, 900, "cat-casa", day, "Lampadina"))
        val past = b.transactions()
        assertEquals("cat-salute", suggestCategory("farmacia", false, past, all))
        assertNull(suggestCategory("farmacia", true, past, all))
        assertNull(suggestCategory("benzina", false, past, all))
    }

    @Test fun splitIsAllOrNothing() {
        val b = book()
        val main = TxInput(false, 3450, "cat-salute", day, "scontrino")
        b.saveSplit(listOf(main, main.copy(categoryId = "cat-alimentari", cents = 1550)))
        assertEquals(5000L, b.transactions().sumOf { it.cents })
        assertThrows(BookException::class.java) { b.saveSplit(listOf(main, main.copy(categoryId = "no"))) }
        assertEquals(2, b.transactions().size)
    }

    @Test fun excelExportCanBeImportedAgain() {
        val b = book()
        b.save(null, TxInput(false, 1234, "cat-salute", day, "a <b> & \"c\"", "cash"))
        val data = toXlsx(b.transactions(), "Data;Tipo;Categoria;Importo;Pagamento;Nota", "Entrata", "Uscita", { "Salute" }, { "Contanti" })
        assertTrue(isXlsx(data))
        val rows = readXlsx(data).single().rows
        assertEquals(2, rows.size)
        assertEquals("Categoria", rows[0][2])
        assertEquals("a <b> & \"c\"", rows[1][5])
    }

    @Test fun dueTodayAndTomorrowOnly() {
        fun rule(id: String, start: String, income: Boolean = false) =
            Rule(id, income, 100, "cat-casa", id, "monthly", LocalDate.parse(start), null)
        val rules = listOf(rule("oggi", "2026-11-23"), rule("domani", "2026-12-24"), rule("dopo", "2026-12-25"), rule("stipendio", "2026-12-23", true))
        assertEquals(listOf("oggi", "domani"), dueSoon(rules, day).map { it.rule.id })
        assertTrue("2026-12-25" in dueDays(rules, day))
    }
}
