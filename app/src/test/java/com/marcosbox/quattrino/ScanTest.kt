package com.marcosbox.quattrino

import com.marcosbox.quattrino.scan.Receipt
import com.marcosbox.quattrino.scan.Word
import com.marcosbox.quattrino.scan.parse
import org.junit.Assert.*
import org.junit.Test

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
}
