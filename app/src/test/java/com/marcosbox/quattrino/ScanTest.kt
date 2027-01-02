package com.marcosbox.quattrino

import com.marcosbox.quattrino.scan.*
import org.junit.Assert.*
import org.junit.Test
import java.nio.FloatBuffer

/** Scontrini inventati, nei formati visti nelle prove. */
class ScanTest {
    private fun read(vararg lines: String): Receipt =
        parse(lines.mapIndexed { i, l -> Word(l, 0f, i * 20f, 300f, i * 20f + 14) }, "2026-12-29")

    @Test fun standardReceipt() {
        val r = read("BAR ESEMPIO", "VIA INVENTATA 1", "DOCUMENTO COMMERCIALE", "DESCRIZIONE IVA PREZZO", "Caffe 10% 1,20", "TOTALE COMPLESSIV0 6,50", "di cui IVA 0,59", "Pagamento contante 0,00", "Pagamento elettronico 6,50", "Importo pagato 6,50", "28-12-2026 09:14")
        assertEquals(listOf(650, true, "2026-12-28", "card", "BAR ESEMPIO"), listOf(r.total, r.sure, r.date, r.pay, r.shop))
    }

    @Test fun changeIsNotTheTotal() {
        val r = read("NEGOZIO", "DOCUMENTO COMMERCIALE", "TOTALE COMPLESSIVO 12,30", "Pagamento contante 20,00", "Resto 7,70", "Importo pagato 12,30")
        assertEquals(listOf(1230, true, "cash"), listOf(r.total, r.sure, r.pay))
        // Nello stile più semplice, senza una seconda riga che confermi, resta da controllare.
        val s = read("NEGOZIO", "DOCUMENTO COMMERCIALE", "TOTALE 12,30", "Contanti 20,00", "Resto 7,70")
        assertEquals(listOf(1230, false, "cash"), listOf(s.total, s.sure, s.pay))
    }

    @Test fun chainsWithPlainTotal() {
        val r = read("CATENA", "DOCUMENTO COMMERCIALE", "TOTALE 19.11", "Carta 19,11", "TOTALE SCONTI 3,00", "TOTALE 3.45 15.66 19,11")
        assertEquals(listOf(1911, true, "card"), listOf(r.total, r.sure, r.pay))
    }

    @Test fun cardSlip() {
        val slip = arrayOf("BANCA", "ACQUISTO", "CAFFETTERIA PROVA", "PIAZZA INVENTATA,4", "A.I.I.C. 00000000001", "DATA 29/12/26 ORA 11:53", "TML 40000000 STAN 000001", "BANCOMAT C-Less", "IMPORTO € 26,00")
        val r = read(*slip, "TRANSAZIONE ESEGUITA")
        assertEquals(listOf(2600, false, "2026-12-29", "card", "CAFFETTERIA PROVA"), listOf(r.total, r.sure, r.date, r.pay, r.shop))
        assertTrue(r.complete)
        val no = read(*slip, "TRANSAZIONE NEGATA")
        assertNull(no.total)
        assertTrue(no.refused)
    }

    @Test fun shopIgnoresTextBesideTheReceipt() {
        fun w(t: String, x0: Float, x1: Float, y: Float) = Word(t, x0, y, x1, y + 14)
        val r = parse(listOf(w("Delete", 320f, 370f, 10f), w("Home", 355f, 400f, 100f), w("NEGOZIO ESEMPIO SRL", 640f, 895f, 104f), w("VIA INVENTATA 1", 665f, 868f, 130f), w("DOCUMENTO COMMERCIALE", 685f, 868f, 160f), w("Enter", 200f, 260f, 190f)), "2026-12-29")
        assertEquals("NEGOZIO ESEMPIO SRL", r.shop)
    }

    /** Un modello finto: trova tre righe di testo e non ne legge nessuna, così servono tutti i passaggi. */
    private fun fake(rows: Int) = Model(
        "finto",
        { _, (_, _, h, w) ->
            val data = FloatArray(w * h)
            for (r in 0 until rows) for (y in 0 until 20) data.fill(1f, (100 + r * 80 + y) * w + 100, (100 + r * 80 + y) * w + 300 + r * 100)
            Out(FloatBuffer.wrap(data), intArrayOf(1, 1, h, w))
        },
        { _, _ -> Out(FloatBuffer.wrap(floatArrayOf(1f, 0f)), intArrayOf(1, 1, 2)) },
        listOf("A"), FloatArray(3) { .5f }, FloatArray(3) { .5f },
    )

    @Test fun progressFollowsEveryWordAndNeverGoesBack() {
        val seen = mutableListOf<Float>()
        val time = Timing()
        Ocr(fake(3), 1280, time, Progress { seen += it }).automatic(Img(1000, 1500, IntArray(1000 * 1500)), "2027-01-01")
        assertEquals(listOf(3, 4), listOf(time.boxes, time.passes))
        // Due ricerche e quattro passaggi da tre scritte.
        assertEquals(14, seen.size)
        assertEquals(seen.distinct().sorted(), seen)
        assertTrue(seen.first() > 0 && seen.last() < 1)
    }

    @Test fun readingCanBeStopped() {
        var calls = 0
        assertThrows(Cancelled::class.java) {
            Ocr(fake(3), 1280, progress = Progress { if (++calls == 2) throw Cancelled() }).automatic(Img(1000, 1500, IntArray(1000 * 1500)), "2027-01-01")
        }
        assertEquals(2, calls)
    }
}
