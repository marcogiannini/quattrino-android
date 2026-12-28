package com.marcosbox.quattrino

import com.marcosbox.quattrino.data.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.MonthDay

/** Stessi casi di tests/years.test.ts della web app: 2024 da settembre, 2025 intero, 2026 in corso. */
class YearsTest {
    private val today = LocalDate.of(2026, 3, 15)
    private fun tx(date: String, cents: Long, cat: String = "cat-casa", income: Boolean = false) = Tx(date + cents, income, cents, cat, LocalDate.parse(date), "", null, "x")
    private val data = listOf(
        tx("2024-09-10", 100), tx("2024-12-01", 300, "cat-svago"),
        tx("2025-01-05", 1000), tx("2025-03-15", 200, "cat-svago"), tx("2025-03-16", 5000), tx("2025-10-01", 400), tx("2025-05-01", 9000, "cat-stipendio", true),
        tx("2026-01-05", 900), tx("2026-03-01", 500, "cat-svago"), tx("2026-06-01", 7000),
    )
    private val h = history(data)
    private fun span(a: Int, b: Int, c: Int, d: Int) = Span(MonthDay.of(a, b), MonthDay.of(c, d))

    @Test fun rows() {
        assertEquals(History(listOf(2024, 2025, 2026), 9), h)
        assertEquals(emptyList<Int>(), history(emptyList()).years)
        val (a, b, c) = yearRows(data, h, today)
        assertEquals(400L, a.totals.expense); assertEquals(9, a.fromMonth); assertNull(a.change)
        assertEquals(2400L, b.totals.net); assertNull(b.change); assertTrue(b.previousPartial)
        assertEquals(8400L, c.totals.expense); assertTrue(c.samePeriod); assertEquals(1400.0 / 1200 - 1, c.change!!, 1e-9)
        val gap = listOf(tx("2022-01-01", 100), tx("2025-01-01", 100))
        assertTrue(yearRows(gap, history(gap), today).all { it.change == null && !it.previousPartial })
    }

    @Test fun averageForBudget() {
        val m = listOf(tx("2026-08-10", 9000), tx("2026-09-10", 10050), tx("2026-10-10", 5000, "cat-svago"), tx("2026-10-10", 99900, "cat-stipendio", true), tx("2026-11-05", 70000))
        val day = LocalDate.of(2026, 11, 15)
        assertEquals(6400L, averageSpend(m, "cat-casa", day))
        assertEquals(8100L, averageSpend(m, null, day))
        assertEquals(9000L, averageSpend(m, "cat-casa", LocalDate.of(2026, 9, 15)))
        assertNull(averageSpend(m, "cat-animali", day))
        assertNull(averageSpend(emptyList(), null, day))
        assertNull(averageSpend(m, null, LocalDate.of(2026, 8, 20)))
    }

    @Test fun samePeriod() {
        assertEquals(listOf(2026, 2025), defaultYears(h, today))
        assertEquals(listOf(2025, 2024), defaultYears(h, LocalDate.of(2025, 2, 1)))
        assertEquals(span(1, 1, 3, 15), commonSpan(h, listOf(2026, 2025), today))
        assertEquals(span(9, 1, 12, 31), commonSpan(h, listOf(2025, 2024), today))
        assertEquals(span(1, 1, 3, 15), commonSpan(h, listOf(2026, 2025, 2024), today))
        assertNull(commonSpan(h, listOf(2026, 2024), today))
        assertNull(commonSpan(History(listOf(2023, 2024), 1), listOf(2024, 2023), today))
        // 29 febbraio: l'anno prima si ferma al 28.
        assertEquals(MonthDay.of(2, 29), commonSpan(History(listOf(2027, 2028), 1), listOf(2028, 2027), LocalDate.of(2028, 2, 29))!!.to)
    }

    @Test fun compare() {
        val c = compareYears(data, h, listOf(2026, 2025), false, null, span(1, 1, 3, 15), today)
        assertEquals(listOf(1400L, 1200L), c.totals)
        assertEquals(listOf<Long?>(900, 0, 500) + List(9) { null }, c.months[0])
        assertEquals(listOf(YearsCategory("cat-svago", listOf(500, 200)), YearsCategory("cat-casa", listOf(900, 1000))), c.categories)
        assertEquals(listOf(500L, 200L), compareYears(data, h, listOf(2026, 2025), false, "cat-svago", span(1, 1, 3, 15), today).totals)
        val whole = compareYears(data, h, listOf(2026, 2025, 2024), false, null, WHOLE_YEAR, today)
        assertEquals(List(8) { null } + listOf<Long?>(100), whole.months[2].take(9))
        assertEquals(listOf<Long?>(500, null, null, 7000, null), whole.months[0].subList(2, 7))
        assertEquals(0L, whole.months[1][1])
        assertEquals(listOf(8400L, 6600L, 400L), whole.totals)
    }
}
