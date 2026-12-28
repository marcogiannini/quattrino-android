package com.marcosbox.quattrino.data

import org.xml.sax.Attributes
import org.xml.sax.helpers.DefaultHandler
import java.io.ByteArrayInputStream
import java.time.LocalDate
import java.util.zip.ZipInputStream
import javax.xml.parsers.SAXParserFactory

/** Lettore minimo di file .xlsx: restituisce ogni foglio come righe di testo. Il contenuto è non fidato. Gli altri formati sono in Xls.kt e Odf.kt. */

data class Sheet(val name: String, val rows: List<List<String>>)

private const val MAX_ENTRY = 20 * 1024 * 1024
private const val MAX_TOTAL = 40 * 1024 * 1024
private const val MAX_COLUMNS = 100

fun isXlsx(b: ByteArray) = b.size > 4 && b[0] == 0x50.toByte() && b[1] == 0x4b.toByte() && b[2] == 3.toByte() && b[3] == 4.toByte()
fun isLegacyXls(b: ByteArray) = b.size > 4 && b[0] == 0xd0.toByte() && b[1] == 0xcf.toByte() && b[2] == 0x11.toByte() && b[3] == 0xe0.toByte()

internal fun unzip(bytes: ByteArray): Map<String, ByteArray> {
    val out = HashMap<String, ByteArray>()
    var total = 0
    ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
        var entries = 0
        while (true) {
            val e = zip.nextEntry ?: break
            if (++entries > 500) throw BookException("xlsx")
            if (!e.name.endsWith(".xml") && !e.name.endsWith(".rels")) continue
            val buf = java.io.ByteArrayOutputStream()
            val chunk = ByteArray(8192)
            while (true) {
                val n = zip.read(chunk)
                if (n < 0) break
                buf.write(chunk, 0, n)
                total += n
                if (buf.size() > MAX_ENTRY || total > MAX_TOTAL) throw BookException("xlsx")
            }
            out[e.name] = buf.toByteArray()
        }
    }
    return out
}

internal fun sax(xml: ByteArray, handler: DefaultHandler) {
    // I file di Office non hanno DTD: rifiutarle evita le entità esterne o espansive.
    if (String(xml, 0, minOf(xml.size, 4096), Charsets.ISO_8859_1).contains("<!DOCTYPE", ignoreCase = true)) throw BookException("xlsx")
    SAXParserFactory.newInstance().newSAXParser().parse(ByteArrayInputStream(xml), handler)
}

private fun tag(qName: String) = qName.substringAfter(':')

/** Stili di cella che rappresentano una data. */
private fun dateStyles(xml: ByteArray?): Set<Int> {
    if (xml == null) return emptySet()
    val custom = HashMap<Int, String>()
    val formats = mutableListOf<Int>()
    var inXfs = false
    sax(xml, object : DefaultHandler() {
        override fun startElement(u: String, l: String, q: String, a: Attributes) {
            when (tag(q)) {
                "numFmt" -> custom[a.getValue("numFmtId")?.toIntOrNull() ?: -1] = a.getValue("formatCode") ?: ""
                "cellXfs" -> inXfs = true
                "xf" -> if (inXfs) formats += a.getValue("numFmtId")?.toIntOrNull() ?: 0
            }
        }
        override fun endElement(u: String, l: String, q: String) { if (tag(q) == "cellXfs") inXfs = false }
    })
    return formats.withIndex().filter { isDateFormat(it.value, custom[it.value]) }.map { it.index }.toSet()
}

internal fun isDateFormat(id: Int, code: String?): Boolean = id in 14..22 || id in 45..47 ||
    code?.replace(Regex("\"[^\"]*\"|\\[[^]]*]|\\\\."), "")?.any { it in "dDyY" } == true

/** Numeri come testo con la virgola: è il formato che il lettore degli importi capisce senza ambiguità. */
internal fun numberText(n: Double): String =
    java.math.BigDecimal.valueOf(n).setScale(2, java.math.RoundingMode.HALF_UP).toPlainString().removeSuffix(".00").replace('.', ',')

fun excelDate(serial: Double): LocalDate = LocalDate.of(1899, 12, 30).plusDays(serial.toLong())

private fun columnIndex(ref: String): Int = ref.takeWhile { it.isLetter() }.fold(0) { n, c -> n * 26 + (c.uppercaseChar() - 'A' + 1) } - 1

private fun sheetRows(xml: ByteArray, shared: List<String>, dates: Set<Int>): List<List<String>> {
    val rows = mutableListOf<List<String>>()
    var row = mutableListOf<String>()
    var column = 0
    var type = ""
    var style = 0
    val value = StringBuilder()
    var reading = false
    sax(xml, object : DefaultHandler() {
        override fun startElement(u: String, l: String, q: String, a: Attributes) {
            when (tag(q)) {
                "row" -> row = mutableListOf()
                "c" -> {
                    column = a.getValue("r")?.let(::columnIndex) ?: row.size
                    type = a.getValue("t") ?: ""
                    style = a.getValue("s")?.toIntOrNull() ?: 0
                    value.setLength(0)
                }
                "v", "t" -> reading = true
            }
        }
        override fun characters(ch: CharArray, start: Int, length: Int) { if (reading && value.length < 2000) value.append(ch, start, length) }
        override fun endElement(u: String, l: String, q: String) {
            when (tag(q)) {
                "v", "t" -> reading = false
                "c" -> {
                    if (column !in 0 until MAX_COLUMNS) return
                    val raw = value.toString()
                    val number = raw.toDoubleOrNull()
                    val text = when {
                        type == "s" -> shared.getOrNull(raw.toIntOrNull() ?: -1) ?: ""
                        type == "inlineStr" || type == "str" -> raw
                        type == "b" -> if (raw == "1") "TRUE" else "FALSE"
                        number != null && style in dates && number in 1.0..2_900_000.0 -> excelDate(number).toString()
                        number != null -> numberText(number)
                        else -> raw
                    }
                    while (row.size < column) row.add("")
                    if (row.size == column) row.add(text) else row[column] = text
                }
                "row" -> if (rows.size <= MAX_IMPORT_ROWS + 40) rows.add(row)
            }
        }
    })
    return rows
}

fun readXlsx(bytes: ByteArray): List<Sheet> {
    if (!isXlsx(bytes)) throw BookException("xlsx")
    return try {
        val files = unzip(bytes)
        val shared = mutableListOf<String>()
        files["xl/sharedStrings.xml"]?.let { xml ->
            val current = StringBuilder()
            var reading = false
            var phonetic = false
            sax(xml, object : DefaultHandler() {
                override fun startElement(u: String, l: String, q: String, a: Attributes) {
                    when (tag(q)) { "si" -> current.setLength(0); "rPh" -> phonetic = true; "t" -> reading = !phonetic }
                }
                override fun characters(ch: CharArray, start: Int, length: Int) { if (reading && current.length < 2000) current.append(ch, start, length) }
                override fun endElement(u: String, l: String, q: String) {
                    when (tag(q)) { "si" -> shared.add(current.toString()); "rPh" -> phonetic = false; "t" -> reading = false }
                }
            })
        }
        val dates = dateStyles(files["xl/styles.xml"])
        val targets = HashMap<String, String>()
        files["xl/_rels/workbook.xml.rels"]?.let { xml ->
            sax(xml, object : DefaultHandler() {
                override fun startElement(u: String, l: String, q: String, a: Attributes) {
                    if (tag(q) == "Relationship") targets[a.getValue("Id")] = a.getValue("Target")
                }
            })
        }
        val sheets = mutableListOf<Pair<String, String>>()
        sax(files["xl/workbook.xml"] ?: throw BookException("xlsx"), object : DefaultHandler() {
            override fun startElement(u: String, l: String, q: String, a: Attributes) {
                if (tag(q) == "sheet") sheets += (a.getValue("name") ?: "") to (a.getValue("r:id") ?: "")
            }
        })
        sheets.mapNotNull { (name, rid) ->
            val target = targets[rid] ?: return@mapNotNull null
            val path = if (target.startsWith("/")) target.drop(1) else "xl/$target"
            files[path]?.let { Sheet(name, sheetRows(it, shared, dates)) }
        }.ifEmpty { throw BookException("xlsx") }
    } catch (e: BookException) {
        throw e
    } catch (e: Exception) {
        throw BookException("xlsx")
    }
}
