package com.marcosbox.quattrino

import com.marcosbox.quattrino.data.*
import org.junit.Assert.assertEquals
import org.junit.Test

class BillSplitTest {
    @Test fun sharesAddUpToTheTotal() {
        assertEquals(listOf(334L, 333L, 333L), equalShares(1000, 3))
        assertEquals(5500L, withTip(5000, 10))
    }

    @Test fun whoSpentLessPaysWhoSpentMore() {
        val r = settle(3, listOf(GroupExpense(0, 9000), GroupExpense(1, 3000)))
        assertEquals(12000L, r.total)
        assertEquals(listOf(Payment(2, 0, 4000), Payment(1, 0, 1000)), r.payments)
        assertEquals(emptyList<Payment>(), settle(4, emptyList()).payments)
    }
}
