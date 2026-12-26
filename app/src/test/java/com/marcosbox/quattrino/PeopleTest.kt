package com.marcosbox.quattrino

import com.marcosbox.quattrino.data.*
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class PeopleTest {
    private val day = LocalDate.parse("2026-12-23")
    private fun book(device: String = "aaaa1111") = Book.empty(device) { 1_798_000_000_000 }
    private fun spend(cents: Long, person: String? = null) = TxInput(false, cents, "cat-alimentari", day, personId = person)
    private fun sent(b: Book) = JSONObject(b.syncDocument()).getJSONObject("snapshot")

    @Test fun withoutPeopleTheOldFormatIsSent() {
        val b = book()
        b.save(null, spend(500))
        assertEquals(4, sent(b).getInt("schema"))
        assertFalse(sent(b).has("people"))
        assertEquals(4, JSONObject(b.exportBackup()).getJSONObject("snapshot").getInt("schema"))
        assertEquals(0, parseRemoteDocument(b.syncDocument()).getJSONObject("people").length())
    }

    @Test fun peopleAreSavedSentAndRemoved() {
        val b = book()
        val id = b.savePerson(null, " Marco ")
        assertThrows(BookException::class.java) { b.savePerson(null, "marco") }
        val tx = b.save(null, spend(500, id))
        assertEquals(5, sent(b).getInt("schema"))
        val other = book("bbbb2222")
        other.merge(parseRemoteDocument(b.syncDocument()), SEED_HLC)
        assertEquals("Marco", other.people().single().name)
        assertEquals(id, other.transactions().single().personId)
        assertEquals(id, Book.parse(b.serialize(), "aaaa1111").transactions().single().personId)
        b.save(tx, spend(500))
        assertNull(b.transactions().single().personId)
        b.deletePerson(id)
        assertTrue(b.people().isEmpty())
        assertEquals(5, sent(b).getInt("schema"))
    }

    @Test fun assignsOnlyWhatHasNoPerson() {
        val b = book()
        val anna = b.savePerson(null, "Anna")
        val bruno = b.savePerson(null, "Bruno")
        b.save(null, spend(300, anna))
        b.save(null, spend(100))
        assertEquals(1, b.assignUnassigned(bruno))
        assertEquals(0, b.assignUnassigned(bruno))
        b.deletePerson(bruno)
        val rows = byPerson(b.transactions(), b.personIds(), false, day, day)
        assertEquals(listOf(anna to 300L, null to 100L), rows.map { it.key to it.cents })
        assertThrows(BookException::class.java) { b.assignUnassigned("nessuno") }
    }

    @Test fun recurringEntriesKeepThePersonAgainstAnOlderCopy() {
        val b = book()
        val anna = b.savePerson(null, "Anna")
        b.saveRule(Rule("", false, 500, "cat-utenze", "", "monthly", day, null, personId = anna))
        b.generateRecurring(day)
        assertEquals(anna, b.transactions().single().personId)
        val old = parseRemoteDocument(b.syncDocument())
        val id = b.transactions().single().id
        old.getJSONObject("transactions").getJSONObject(id).remove("personId")
        b.merge(old, SEED_HLC)
        assertEquals(anna, b.transactions().single().personId)
        val late = book("bbbb2222")
        late.merge(old, SEED_HLC)
        late.merge(parseRemoteDocument(b.syncDocument()), SEED_HLC)
        assertEquals(anna, late.transactions().single().personId)
    }

    @Test fun duplicatesAndExportsKnowThePerson() {
        val b = book()
        val anna = b.savePerson(null, "Anna")
        b.save(null, spend(100, anna))
        b.save(null, spend(100, SHARED_PERSON))
        assertTrue(duplicateTransactions(b.transactions(), b.categories()).isEmpty())
        val csv = toCsv(b.transactions(), "h;Persona", "E", "U", { it }, { it }) { it.personId ?: "" }
        assertTrue(csv.lines()[1].endsWith(";$anna") || csv.lines()[2].contains(";$anna"))
        assertTrue(toXlsx(b.transactions(), "h;Persona", "E", "U", { it }, { it }) { "x" }.isNotEmpty())
    }
}
