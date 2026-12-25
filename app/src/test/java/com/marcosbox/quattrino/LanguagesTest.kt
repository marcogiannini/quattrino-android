package com.marcosbox.quattrino

import com.marcosbox.quattrino.data.*
import com.marcosbox.quattrino.ui.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LanguagesTest {
    private fun holes(s: String) = Regex("\\{\\w+\\}").findAll(s).map { it.value }.sorted().toList()

    @Test fun everyTextExistsWithTheSamePlaceholders() {
        assertEquals(LANGUAGES.map { langOf(it.first) }, listOf("it", "en", "fr", "es", "de"))
        for ((lang, texts) in TEXTS) {
            assertTrue(lang, texts.keys.containsAll(IT.keys))
            for ((key, value) in IT) assertEquals("$lang $key", holes(value), holes(texts.getValue(key)))
        }
    }

    @Test fun androidOnlyTextsAreTranslated() {
        val literal = Regex("\"((?:[^\"\\\\]|\\\\.)*)\"")
        val call = Regex("\\btr\\(\\s*(?:if \\([^)]*\\) )?\"")
        var found = 0
        File("src/main/java/com/marcosbox/quattrino/ui").listFiles()!!.filter { it.name.endsWith(".kt") }.forEach { file ->
            val source = file.readText()
            for (match in call.findAll(source)) {
                // Dopo l'italiano viene l'inglese: è la chiave delle traduzioni.
                val texts = literal.findAll(source, match.range.last).map { it.groupValues[1] }.take(4).toList()
                val english = if (match.value.contains("if (")) texts[3] else texts[1]
                for ((lang, table) in ONLY) assertTrue("$lang: $english", english in table)
                found++
            }
        }
        assertTrue(found > 25)
    }

    @Test fun deviceLanguageAndImportInEveryLanguage() {
        assertEquals("de-DE", defaultLocale("de"))
        assertEquals("en-US", defaultLocale("pt"))
        for ((lang, texts) in TEXTS) {
            val csv = texts.getValue("csv.header") + "\n2026-12-25;" + texts.getValue("csv.income") + ";" +
                texts.getValue("cat.stipendio") + ";12,50;" + texts.getValue("pay.transfer") + ";x"
            val table = findTable(parseCsv(csv))!!
            val book = Book.empty("aaaa1111") { 1_798_000_000_000 }
            val item = planImport(table, book.categories(), book.transactions(), false, true, categoryAliases()).items.single()
            assertTrue(lang, item.input.income)
            assertEquals(lang, "cat-stipendio", item.input.categoryId)
            assertEquals(lang, "transfer", item.input.payment)
        }
    }
}
