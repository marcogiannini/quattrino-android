package com.marcosbox.quattrino.data

import org.xml.sax.Attributes
import org.xml.sax.helpers.DefaultHandler
import java.io.ByteArrayOutputStream
import java.util.Locale
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * OpenDocument: foglio di calcolo (.ods) e documento di testo (.odt) con una tabella, come nella web app.
 * I due formati descrivono le tabelle allo stesso modo, quindi lettura e scrittura sono comuni.
 */

const val ODS_MIME = "application/vnd.oasis.opendocument.spreadsheet"
const val ODT_MIME = "application/vnd.oasis.opendocument.text"
private const val MAX_ODF_COLUMNS = 100
private const val AMOUNT = 3

/** Il primo file dell'archivio, non compresso, dichiara il tipo di documento. */
fun isOdf(b: ByteArray): Boolean =
    isXlsx(b) && String(b, 0, minOf(b.size, 200), Charsets.ISO_8859_1).let { ODS_MIME in it || ODT_MIME in it }

// ---------------------------------------------------------------- scrittura

/** In ODF gli spazi ripetuti, i tabulatori e gli a capo hanno un elemento proprio. */
private fun inline(s: String) = xml(s)
    .replace(Regex(" {2,}")) { " <text:s text:c=\"${it.value.length - 1}\"/>" }
    .replace("\t", "<text:tab/>")
    .replace(Regex("\r?\n|\r"), "<text:line-break/>")

private val NS = listOf("office", "style", "text", "table").joinToString("") { " xmlns:$it=\"urn:oasis:names:tc:opendocument:xmlns:$it:1.0\"" } +
    " xmlns:fo=\"urn:oasis:names:tc:opendocument:xmlns:xsl-fo-compatible:1.0\" xmlns:number=\"urn:oasis:names:tc:opendocument:xmlns:datastyle:1.0\""
private const val HEAD = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"

private fun amountText(cents: Long): String {
    val abs = kotlin.math.abs(cents)
    val whole = (abs / 100).toString().reversed().chunked(3).joinToString(".").reversed()
    return (if (cents < 0) "-" else "") + whole + "," + (abs % 100).toString().padStart(2, '0')
}

fun toOdf(table: ExportTable, text: Boolean): ByteArray {
    fun p(s: String, style: String) = "<text:p" + (if (text) " text:style-name=\"$style\"" else "") + ">${inline(s)}</text:p>"
    fun cell(c: ExportCell) = when (c) {
        is TextCell -> "<table:table-cell table:style-name=\"cT\" office:value-type=\"string\">${p(c.text, "pT")}</table:table-cell>"
        is DateCell -> "<table:table-cell table:style-name=\"cD\" office:value-type=\"date\" office:date-value=\"${c.date}\">" +
            p(c.date.toString().split("-").reversed().joinToString("/"), "pT") + "</table:table-cell>"
        is AmountCell -> "<table:table-cell table:style-name=\"cN\" office:value-type=\"float\" office:value=\"${java.math.BigDecimal.valueOf(c.cents, 2).toPlainString()}\">" +
            p(amountText(c.cents), "pN") + "</table:table-cell>"
    }
    fun row(cells: List<String>) = "<table:table-row>${cells.joinToString("")}</table:table-row>"
    // La riga d'intestazione si ripete in cima a ogni pagina.
    val header = "<table:table-header-rows>" + row(table.header.mapIndexed { i, h ->
        val n = if (i == AMOUNT) "N" else ""
        "<table:table-cell table:style-name=\"cH$n\" office:value-type=\"string\">${p(h, "pH$n")}</table:table-cell>"
    }) + "</table:table-header-rows>"
    // Nel documento le colonne riempiono la pagina A4 orizzontale (25,7 cm utili), nel foglio seguono i caratteri.
    val total = table.widths.sum()
    val columns = table.widths.mapIndexed { i, w ->
        val cm = String.format(Locale.ROOT, "%.2f", if (text) w * 25.7 / total else w * 0.21)
        "<style:style style:name=\"w$i\" style:family=\"table-column\"><style:table-column-properties style:column-width=\"${cm}cm\"/></style:style>"
    }.joinToString("")
    val pad = if (text) "<style:table-cell-properties fo:padding=\"0.1cm\" fo:border-bottom=\"0.5pt solid #cccccc\"/>" else ""
    fun cs(name: String, data: String = "", extra: String = "") =
        "<style:style style:name=\"$name\" style:family=\"table-cell\"" + (if (data.isEmpty()) "" else " style:data-style-name=\"$data\"") + ">$pad$extra</style:style>"
    fun ps(name: String, para: String, font: String) =
        "<style:style style:name=\"$name\" style:family=\"paragraph\"><style:paragraph-properties$para/><style:text-properties$font/></style:style>"
    val bold = " fo:font-weight=\"bold\""
    val end = " fo:text-align=\"end\""
    val small = " fo:font-size=\"9pt\""
    val styles = "<number:date-style style:name=\"nD\"><number:day number:style=\"long\"/><number:text>/</number:text><number:month number:style=\"long\"/><number:text>/</number:text><number:year number:style=\"long\"/></number:date-style>" +
        "<number:number-style style:name=\"nN\"><number:number number:decimal-places=\"2\" number:min-decimal-places=\"2\" number:min-integer-digits=\"1\" number:grouping=\"true\"/></number:number-style>" +
        columns + cs("cT") + cs("cD", "nD") + cs("cN", "nN") +
        cs("cH", "", if (text) "" else "<style:text-properties$bold/>") +
        cs("cHN", "", if (text) "" else "<style:paragraph-properties$end/><style:text-properties$bold/>") +
        if (!text) "" else ps("pT", "", small) + ps("pN", end, small) + ps("pH", "", small + bold) + ps("pHN", end, small + bold) +
            ps("pTitle", " fo:margin-bottom=\"0.4cm\"", " fo:font-size=\"16pt\"$bold") +
            "<style:style style:name=\"tb\" style:family=\"table\"><style:table-properties style:width=\"25.7cm\" table:align=\"left\"/></style:style>"
    val wrap = if (text) "text" else "spreadsheet"
    val content = StringBuilder("$HEAD<office:document-content$NS office:version=\"1.3\"><office:automatic-styles>$styles</office:automatic-styles><office:body><office:$wrap>")
    if (text) content.append("<text:p text:style-name=\"pTitle\">Quattrino</text:p>")
    content.append("<table:table table:name=\"Quattrino\"").append(if (text) " table:style-name=\"tb\">" else ">")
    table.widths.indices.forEach { content.append("<table:table-column table:style-name=\"w$it\"/>") }
    content.append(header)
    table.rows.forEach { content.append(row(it.map(::cell))) }
    content.append("</table:table></office:$wrap></office:body></office:document-content>")
    val page = "$HEAD<office:document-styles$NS office:version=\"1.3\"><office:automatic-styles><style:page-layout style:name=\"pl\"><style:page-layout-properties fo:page-width=\"29.7cm\" fo:page-height=\"21cm\" style:print-orientation=\"landscape\" fo:margin=\"2cm\"/></style:page-layout></office:automatic-styles><office:master-styles><style:master-page style:name=\"Standard\" style:page-layout-name=\"pl\"/></office:master-styles></office:document-styles>"
    val mime = if (text) ODT_MIME else ODS_MIME
    val manifest = "$HEAD<manifest:manifest xmlns:manifest=\"urn:oasis:names:tc:opendocument:xmlns:manifest:1.0\" manifest:version=\"1.3\"><manifest:file-entry manifest:full-path=\"/\" manifest:version=\"1.3\" manifest:media-type=\"$mime\"/><manifest:file-entry manifest:full-path=\"content.xml\" manifest:media-type=\"text/xml\"/><manifest:file-entry manifest:full-path=\"styles.xml\" manifest:media-type=\"text/xml\"/></manifest:manifest>"

    val out = ByteArrayOutputStream()
    ZipOutputStream(out).use { zip ->
        // Il tipo va per primo e senza compressione: è così che i programmi riconoscono il formato.
        val m = mime.toByteArray()
        zip.putNextEntry(ZipEntry("mimetype").apply {
            method = ZipEntry.STORED
            size = m.size.toLong()
            compressedSize = size
            crc = CRC32().apply { update(m) }.value
        })
        zip.write(m)
        zip.closeEntry()
        for ((name, body) in listOf("content.xml" to content.toString(), "styles.xml" to page, "META-INF/manifest.xml" to manifest)) {
            zip.putNextEntry(ZipEntry(name))
            zip.write(body.toByteArray())
            zip.closeEntry()
        }
    }
    return out.toByteArray()
}

// ------------------------------------------------------------------ lettura

/** Legge le tabelle di un .ods o .odt. Quelle annidate in una cella, i commenti e le note vengono ignorati. */
fun readOdf(bytes: ByteArray): List<Sheet> = try {
    val sheets = mutableListOf<Sheet>()
    val skipped = setOf("office:annotation", "text:tracked-changes", "text:note")
    sax(unzip(bytes)["content.xml"] ?: throw BookException("xlsx"), object : DefaultHandler() {
        var rows = mutableListOf<List<String>>()
        var depth = 0
        var skip = 0
        var row = mutableListOf<String>()
        var rowRepeat = 1
        var inCell = false
        var inPara = 0
        var paragraphs = 0
        var repeat = 1
        var value = ""
        val text = StringBuilder()

        fun count(a: Attributes, name: String) = (a.getValue(name)?.toIntOrNull() ?: 1).coerceAtLeast(1)

        override fun startElement(u: String?, l: String?, q: String, a: Attributes) {
            if (q in skipped) { skip++; return }
            if (skip > 0) return
            if (q == "table:table") {
                if (++depth == 1) {
                    rows = mutableListOf()
                    sheets += Sheet(a.getValue("table:name") ?: "", rows)
                }
                return
            }
            if (depth != 1) return
            when (q) {
                "table:table-row" -> { row = mutableListOf(); rowRepeat = count(a, "table:number-rows-repeated") }
                "table:table-cell", "table:covered-table-cell" -> {
                    inCell = true
                    text.setLength(0)
                    paragraphs = 0
                    repeat = count(a, "table:number-columns-repeated")
                    value = when (a.getValue("office:value-type")) {
                        "date" -> parseDate(a.getValue("office:date-value")?.take(10) ?: "", false)?.toString() ?: ""
                        "float", "currency", "percentage" -> a.getValue("office:value")?.toDoubleOrNull()?.takeIf { it.isFinite() }?.let(::numberText) ?: ""
                        else -> ""
                    }
                }
                "text:p", "text:h" -> if (inCell) { if (paragraphs++ > 0) text.append(' '); inPara++ }
                "text:s" -> if (inCell) text.append(" ".repeat(count(a, "text:c").coerceAtMost(200)))
                "text:tab", "text:line-break" -> if (inCell) text.append(' ')
            }
        }

        override fun characters(ch: CharArray, start: Int, length: Int) {
            if (inCell && inPara > 0 && skip == 0 && depth == 1 && text.length < 2000) text.append(ch, start, length)
        }

        override fun endElement(u: String?, l: String?, q: String) {
            if (q in skipped) { skip--; return }
            if (skip > 0) return
            if (q == "table:table") { depth--; return }
            if (depth != 1) return
            when (q) {
                "text:p", "text:h" -> if (inCell) inPara--
                "table:table-cell", "table:covered-table-cell" -> {
                    val v = value.ifEmpty { text.toString() }
                    for (i in 0 until minOf(repeat, MAX_ODF_COLUMNS - row.size)) row.add(v)
                    inCell = false
                }
                "table:table-row" -> {
                    while (row.isNotEmpty() && row.last().isEmpty()) row.removeAt(row.size - 1)
                    // Le righe vuote ripetute (fino al fondo del foglio) contano una volta sola.
                    for (i in 0 until if (row.isEmpty()) 1 else rowRepeat) {
                        if (rows.size > MAX_IMPORT_ROWS + 40) break
                        rows.add(row)
                    }
                }
            }
        }
    })
    sheets
} catch (e: BookException) {
    throw e
} catch (e: Exception) {
    throw BookException("xlsx")
}
