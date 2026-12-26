package com.marcosbox.quattrino.data

/** Divisione di un conto fra più persone, come nella web app: la somma delle quote è sempre il totale. */

/** Quote uguali; i centesimi che avanzano vanno alle prime persone della lista. */
fun equalShares(total: Long, people: Int): List<Long> {
    val n = maxOf(1, people)
    val base = total / n
    val extra = total - base * n
    return List(n) { base + if (it < extra) 1 else 0 }
}

fun withTip(cents: Long, percent: Int): Long = cents + (cents * maxOf(0, percent) + 50) / 100

data class GroupExpense(val payer: Int, val cents: Long)
data class Payment(val from: Int, val to: Int, val cents: Long)
data class Settlement(val total: Long, val shares: List<Long>, val payments: List<Payment>)

/** Chi ha speso meno della sua quota paga chi ha speso di più, abbinando ogni volta debito e credito maggiori. */
fun settle(people: Int, expenses: List<GroupExpense>): Settlement {
    val paid = LongArray(people)
    expenses.forEach { if (it.payer in 0 until people) paid[it.payer] += it.cents }
    val total = paid.sum()
    val shares = equalShares(total, people)
    val balance = LongArray(people) { paid[it] - shares[it] }
    val payments = mutableListOf<Payment>()
    while (true) {
        var from = 0
        var to = 0
        for (i in balance.indices) {
            if (balance[i] < balance[from]) from = i
            if (balance[i] > balance[to]) to = i
        }
        val cents = minOf(-balance[from], balance[to])
        if (cents <= 0) break
        payments += Payment(from, to, cents)
        balance[from] += cents
        balance[to] -= cents
    }
    return Settlement(total, shares, payments)
}
