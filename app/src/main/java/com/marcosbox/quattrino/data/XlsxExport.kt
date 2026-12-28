package com.marcosbox.quattrino.data

import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

internal fun xml(s: String) = s.filter { it == '\t' || it == '\n' || it == '\r' || (it >= ' ' && it != '\uFFFE' && it != '\uFFFF') }
    .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

/** Lo stesso foglio Excel della web app: date e importi veri, uscite con il segno meno. */
fun toXlsx(
    txs: List<Tx>, header: String, income: String, expense: String,
    category: (String) -> String, payment: (String) -> String,
    person: ((Tx) -> String)? = null,
): ByteArray {
    fun text(v: String, style: Int = 0) =
        "<c t=\"inlineStr\"" + (if (style > 0) " s=\"$style\"" else "") + "><is><t xml:space=\"preserve\">${xml(v)}</t></is></c>"
    fun row(n: Int, cells: List<String>) = "<row r=\"$n\">" +
        cells.mapIndexed { i, c -> c.replaceFirst("<c", "<c r=\"${'A' + i}$n\"") }.joinToString("") + "</row>"

    val rows = StringBuilder(row(1, header.split(';').map { text(it, 3) }))
    val epoch = LocalDate.of(1899, 12, 30)
    txs.sortedWith(compareBy<Tx> { it.date }.thenBy { it.createdAt }).forEachIndexed { i, x ->
        val amount = java.math.BigDecimal.valueOf(if (x.income) x.cents else -x.cents, 2).toPlainString()
        rows.append(
            row(
                i + 2,
                listOf(
                    "<c s=\"1\"><v>${ChronoUnit.DAYS.between(epoch, x.date)}</v></c>",
                    text(if (x.income) income else expense),
                    text(category(x.categoryId)),
                    "<c s=\"2\"><v>$amount</v></c>",
                    text(x.payment?.let(payment) ?: ""),
                    text(x.note),
                ) + listOfNotNull(person?.let { text(it(x)) }),
            ),
        )
    }
    val head = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
    val main = "http://schemas.openxmlformats.org/spreadsheetml/2006/main"
    val rel = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
    val pkg = "http://schemas.openxmlformats.org/package/2006"
    val type = "application/vnd.openxmlformats-officedocument.spreadsheetml"
    val cols = (listOf(12, 10, 24, 12, 18, 40) + listOfNotNull(person?.let { 18 })).mapIndexed { i, w -> "<col min=\"${i + 1}\" max=\"${i + 1}\" width=\"$w\" customWidth=\"1\"/>" }.joinToString("")
    val files = listOf(
        "[Content_Types].xml" to "$head<Types xmlns=\"$pkg/content-types\"><Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/><Default Extension=\"xml\" ContentType=\"application/xml\"/><Override PartName=\"/xl/workbook.xml\" ContentType=\"$type.sheet.main+xml\"/><Override PartName=\"/xl/worksheets/sheet1.xml\" ContentType=\"$type.worksheet+xml\"/><Override PartName=\"/xl/styles.xml\" ContentType=\"$type.styles+xml\"/></Types>",
        "_rels/.rels" to "$head<Relationships xmlns=\"$pkg/relationships\"><Relationship Id=\"rId1\" Type=\"$rel/officeDocument\" Target=\"xl/workbook.xml\"/></Relationships>",
        "xl/workbook.xml" to "$head<workbook xmlns=\"$main\" xmlns:r=\"$rel\"><sheets><sheet name=\"Quattrino\" sheetId=\"1\" r:id=\"rId1\"/></sheets></workbook>",
        "xl/_rels/workbook.xml.rels" to "$head<Relationships xmlns=\"$pkg/relationships\"><Relationship Id=\"rId1\" Type=\"$rel/worksheet\" Target=\"worksheets/sheet1.xml\"/><Relationship Id=\"rId2\" Type=\"$rel/styles\" Target=\"styles.xml\"/></Relationships>",
        "xl/styles.xml" to "$head<styleSheet xmlns=\"$main\"><fonts count=\"2\"><font><sz val=\"11\"/><name val=\"Calibri\"/></font><font><b/><sz val=\"11\"/><name val=\"Calibri\"/></font></fonts><fills count=\"2\"><fill><patternFill patternType=\"none\"/></fill><fill><patternFill patternType=\"gray125\"/></fill></fills><borders count=\"1\"><border/></borders><cellStyleXfs count=\"1\"><xf/></cellStyleXfs><cellXfs count=\"4\"><xf/><xf numFmtId=\"14\" applyNumberFormat=\"1\"/><xf numFmtId=\"4\" applyNumberFormat=\"1\"/><xf fontId=\"1\" applyFont=\"1\"/></cellXfs></styleSheet>",
        "xl/worksheets/sheet1.xml" to "$head<worksheet xmlns=\"$main\"><cols>$cols</cols><sheetData>$rows</sheetData></worksheet>",
    )
    val out = ByteArrayOutputStream()
    ZipOutputStream(out).use { zip ->
        for ((name, content) in files) {
            zip.putNextEntry(ZipEntry(name))
            zip.write(content.toByteArray())
            zip.closeEntry()
        }
    }
    return out.toByteArray()
}
