package com.marcosbox.quattrino.data

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Vecchio formato Excel 97-2003 (.xls), senza librerie: un contenitore OLE2 con dentro il flusso
 * "Workbook" in BIFF8, come nella web app. Il file letto è non fidato: ogni accesso fuori dai limiti
 * e ogni catena di settori troppo lunga lo fa rifiutare.
 */

private const val END = -2
private const val FREE = -1
private const val SECTOR = 512
private const val MAX_XLS_COLUMNS = 100

// ---------------------------------------------------------------- scrittura

private class Bytes {
    val out = ByteArrayOutputStream()
    val size get() = out.size()
    fun u8(vararg v: Int) = apply { v.forEach { out.write(it) } }
    fun u16(vararg v: Int) = apply { v.forEach { out.write(it); out.write(it ushr 8) } }
    fun u32(vararg v: Int) = apply { v.forEach { u16(it and 0xffff, it ushr 16) } }
    fun f64(v: Double) = apply { val b = v.toRawBits(); u32(b.toInt(), (b ushr 32).toInt()) }
    fun text(s: String) = apply { s.forEach { u16(it.code) } }
    fun raw(b: ByteArray) = apply { out.write(b, 0, b.size) }
    fun record(type: Int, body: Bytes) = apply { u16(type, body.size); body.out.writeTo(out) }
}

/** Un foglio .xls contiene al massimo 65.536 righe: oltre, si continua su un altro foglio. */
private const val XF_TEXT = 15
private const val XF_DATE = 16
private const val XF_AMOUNT = 17
private const val XF_BOLD = 18

fun toXls(table: ExportTable, sheetRows: Int = 65_535): ByteArray {
    val strings = LinkedHashMap<String, Int>()
    var used = 0
    fun sst(s: String): Int { used++; return strings.getOrPut(s) { strings.size } }
    val epoch = LocalDate.of(1899, 12, 30)
    val parts = table.rows.chunked(sheetRows).ifEmpty { listOf(emptyList()) }
    val sheets = parts.mapIndexed { n, rows ->
        val s = Bytes()
        s.record(0x0809, Bytes().u16(0x0600, 0x0010, 0x0dbb, 0x07cc).u32(0xc1, 6))
        table.widths.forEachIndexed { i, w -> s.record(0x007d, Bytes().u16(i, i, w * 256, XF_TEXT, 0, 0)) }
        s.record(0x0200, Bytes().u32(0, rows.size + 1).u16(0, table.header.size, 0))
        table.header.forEachIndexed { c, h -> s.record(0x00fd, Bytes().u16(0, c, XF_BOLD).u32(sst(h))) }
        rows.forEachIndexed { r, row ->
            row.forEachIndexed { c, cell ->
                when (cell) {
                    is TextCell -> if (cell.text.isNotEmpty()) s.record(0x00fd, Bytes().u16(r + 1, c, XF_TEXT).u32(sst(cell.text)))
                    is DateCell -> s.record(0x0203, Bytes().u16(r + 1, c, XF_DATE).f64(ChronoUnit.DAYS.between(epoch, cell.date).toDouble()))
                    is AmountCell -> s.record(0x0203, Bytes().u16(r + 1, c, XF_AMOUNT).f64(cell.cents / 100.0))
                }
            }
        }
        s.record(0x023e, Bytes().u16(if (n == 0) 0x06b6 else 0x00b6, 0, 0).u32(0x40).u16(0, 0).u32(0))
        s.record(0x000a, Bytes())
        s.out.toByteArray()
    }

    val w = Bytes()
    w.record(0x0809, Bytes().u16(0x0600, 0x0005, 0x0dbb, 0x07cc).u32(0xc1, 6))
    w.record(0x0042, Bytes().u16(0x04b0))
    w.record(0x003d, Bytes().u16(0x168, 0x10e, 0x5c40, 0x3abe, 0x38, 0, 0, 1, 0x258))
    w.record(0x0022, Bytes().u16(0))
    // Il carattere numero 4 non esiste nel formato: il quinto scritto (grassetto) ha indice 5.
    for (weight in listOf(400, 400, 400, 400, 700)) {
        w.record(0x0031, Bytes().u16(220, if (weight == 700) 1 else 0, 0x7fff, weight, 0).u8(0, 0, 0, 0, 7, 1).text("Calibri"))
    }
    fun xf(font: Int, format: Int, style: Boolean) =
        w.record(0x00e0, Bytes().u16(font, format, if (style) 0xfff5 else 1).u8(0x20, 0, 0, if (style) 0xf4 else 0xfc).u32(0, 0).u16(0x20c0))
    repeat(15) { xf(0, 0, true) }
    xf(0, 0, false)
    xf(0, 14, false)
    xf(0, 4, false)
    xf(5, 0, false)
    w.record(0x0293, Bytes().u16(0x8000).u8(0, 0xff))
    val offsets = sheets.indices.map { i ->
        val name = if (i == 0) "Quattrino" else "Quattrino ${i + 1}"
        val at = w.size + 4
        w.record(0x0085, Bytes().u32(0).u8(0, 0, name.length, 1).text(name))
        at
    }
    // Tabella dei testi: ogni testo sta intero in un record, quelli in più vanno nei CONTINUE.
    var chunk = Bytes().u32(used, strings.size)
    var type = 0x00fc
    for (s in strings.keys) {
        if (chunk.size + 3 + s.length * 2 > 8224) {
            w.record(type, chunk)
            type = 0x003c
            chunk = Bytes()
        }
        chunk.u16(s.length).u8(1).text(s)
    }
    w.record(type, chunk)
    w.record(0x000a, Bytes())
    val starts = sheets.map { s -> w.size.also { w.raw(s) } }
    val stream = w.out.toByteArray()
    val view = ByteBuffer.wrap(stream).order(ByteOrder.LITTLE_ENDIAN)
    offsets.forEachIndexed { i, at -> view.putInt(at, starts[i]) }
    return container(stream)
}

/** Contenitore OLE2 con il solo flusso "Workbook": settori dei dati, poi cartella, FAT e DIFAT. */
private fun container(stream: ByteArray): ByteArray {
    fun up(a: Int, b: Int) = (a + b - 1) / b
    // Sotto i 4096 byte servirebbe la "mini FAT": si riempie di zeri, che dopo l'ultimo EOF non contano.
    val size = maxOf(4096, stream.size)
    val data = up(size, SECTOR)
    var fat = 1
    var difat = 0
    while (true) {
        val f = up(data + 1 + fat + difat, 128)
        val d = up(maxOf(0, f - 109), 127)
        if (f == fat && d == difat) break
        fat = f
        difat = d
    }
    val fat0 = data + 1
    val difat0 = fat0 + fat
    val o = Bytes()
    o.u8(0xd0, 0xcf, 0x11, 0xe0, 0xa1, 0xb1, 0x1a, 0xe1).u32(0, 0, 0, 0).u16(0x3e, 3, 0xfffe, 9, 6, 0, 0, 0)
    o.u32(0, fat, data, 0, 4096, END, 0, if (difat > 0) difat0 else END, difat)
    for (i in 0 until 109) o.u32(if (i < fat) fat0 + i else FREE)
    o.raw(stream).raw(ByteArray(data * SECTOR - stream.size))
    fun entry(name: String, type: Int, child: Int, start: Int, len: Int) {
        o.text(name).raw(ByteArray(64 - name.length * 2))
        o.u16(if (name.isEmpty()) 0 else name.length * 2 + 2).u8(type, 1).u32(FREE, FREE, child)
        o.raw(ByteArray(36)).u32(start, len, 0)
    }
    entry("Root Entry", 5, 1, END, 0)
    entry("Workbook", 2, FREE, 0, size)
    entry("", 0, FREE, 0, 0)
    entry("", 0, FREE, 0, 0)
    for (i in 0 until fat * 128) {
        o.u32(
            when {
                i < data - 1 -> i + 1
                i <= data -> END
                i < difat0 -> -3
                i < difat0 + difat -> -4
                else -> FREE
            },
        )
    }
    for (d in 0 until difat) {
        for (i in 0 until 127) (109 + d * 127 + i).let { o.u32(if (it < fat) fat0 + it else FREE) }
        o.u32(if (d < difat - 1) difat0 + d + 1 else END)
    }
    return o.out.toByteArray()
}

// ------------------------------------------------------------------ lettura

private fun bad(): Nothing = throw BookException("xlsx")
private fun ByteBuffer.u16(at: Int) = getShort(at).toInt() and 0xffff
private fun ByteBuffer.u8(at: Int) = get(at).toInt() and 0xff

private fun workbookStream(file: ByteArray): ByteArray {
    val dv = ByteBuffer.wrap(file).order(ByteOrder.LITTLE_ENDIAN)
    val size = when (dv.u16(30)) { 9 -> 512; 12 -> 4096; else -> bad() }
    val count = file.size / size + 1
    fun at(sector: Int): Int = if (sector in 0 until count) (sector + 1) * size else bad()
    // I numeri speciali (fine catena, libero…) sono negativi come interi con segno.
    fun chain(start: Int, next: (Int) -> Int): List<Int> {
        val out = mutableListOf<Int>()
        var s = start
        while (s >= 0) {
            if (out.size > count * 64) bad()
            out += s
            s = next(s)
        }
        return out
    }
    val per = size / 4
    val fatSectors = MutableList(109) { dv.getInt(76 + it * 4) }
    for (s in chain(dv.getInt(68)) { dv.getInt(at(it) + size - 4) }) for (i in 0 until per - 1) fatSectors += dv.getInt(at(s) + i * 4)
    val next = { s: Int -> dv.getInt(at(fatSectors.getOrNull(s / per) ?: bad()) + s % per * 4) }
    fun read(start: Int, len: Int? = null): ByteArray {
        val sectors = chain(start, next)
        if (sectors.size > count) bad()
        val out = ByteArray(sectors.size * size)
        sectors.forEachIndexed { i, s ->
            val from = at(s)
            if (from < file.size) file.copyInto(out, i * size, from, minOf(from + size, file.size))
        }
        if (len != null && len !in 0..out.size) bad()
        return if (len == null) out else out.copyOf(len)
    }

    val dir = read(dv.getInt(48))
    val dd = ByteBuffer.wrap(dir).order(ByteOrder.LITTLE_ENDIAN)
    fun find(name: String): Int? = (0..dir.size - 128 step 128).firstOrNull { p ->
        dd.u16(p + 64) == name.length * 2 + 2 && dd.u8(p + 66) == 2 &&
            name.indices.all { dd.getChar(p + it * 2).lowercaseChar() == name[it] }
    }
    // "Book" è Excel 5/95: codifiche e record diversi, si chiede di risalvarlo.
    val p = find("workbook") ?: if (find("book") != null) throw BookException("xls-old") else bad()
    val start = dd.getInt(p + 116)
    val len = dd.getInt(p + 120)
    if (len >= dv.getInt(56)) return read(start, len)
    // Flussi piccoli: settori da 64 byte dentro il flusso della cartella principale.
    val mini = read(dd.getInt(116))
    val mf = ByteBuffer.wrap(read(dv.getInt(60))).order(ByteOrder.LITTLE_ENDIAN)
    val parts = chain(start) { mf.getInt(it * 4) }
    if (len !in 0..parts.size * 64) bad()
    val out = ByteArray(parts.size * 64)
    parts.forEachIndexed { i, s -> mini.copyInto(out, i * 64, s * 64, s * 64 + 64) }
    return out.copyOf(len)
}

/** Lettore di testi BIFF8 che attraversa i record CONTINUE (inizio e fine di ogni pezzo). */
private class Strings(private val data: ByteArray, private val parts: List<IntRange>) {
    private var part = 0
    private var pos = parts[0].first
    private fun byte(): Int {
        while (pos > (parts.getOrNull(part) ?: bad()).last) pos = (parts.getOrNull(++part) ?: bad()).first
        return data[pos++].toInt() and 0xff
    }
    fun num(n: Int): Int { var v = 0; for (i in 0 until n) v = v or (byte() shl (8 * i)); return v }
    fun read(lengthBytes: Int): String {
        val len = num(lengthBytes)
        var flags = byte()
        val runs = if (flags and 8 != 0) num(2) else 0
        val ext = if (flags and 4 != 0) num(4) else 0
        val s = StringBuilder()
        repeat(len) {
            // Se il testo prosegue nel record successivo, questo ricomincia con un nuovo byte di codifica.
            if (pos > parts[part].last) flags = (flags and 0xfe) or (byte() and 1)
            s.append((if (flags and 1 != 0) num(2) else byte()).toChar())
        }
        if (ext < 0) bad()
        repeat(runs * 4 + ext) { byte() }
        return s.toString()
    }
}

private fun rk(v: Int): Double {
    val n = if (v and 2 != 0) (v shr 2).toDouble() else Double.fromBits((v and 3.inv()).toLong() shl 32)
    return if (v and 1 != 0) n / 100 else n
}

fun readXls(file: ByteArray): List<Sheet> = try {
    val data = workbookStream(file)
    val dv = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
    val formats = HashMap<Int, String>()
    val xfs = mutableListOf<Int>()
    val found = mutableListOf<Pair<String, Int>>()
    var sst = emptyList<String>()
    var base = LocalDate.of(1899, 12, 30)

    /** Scorre i record fino al primo EOF: tipo, inizio e lunghezza. */
    fun scan(from: Int, visit: (Int, Int, Int) -> Unit) {
        var p = from
        while (true) {
            val type = dv.u16(p)
            val len = dv.u16(p + 2)
            val start = p + 4
            p = start + len
            if (p > data.size) bad()
            if (type == 0x000a) return
            visit(type, start, len)
        }
    }
    fun one(p: Int, end: Int) = Strings(data, listOf(p until end))
    /** Il record con i suoi CONTINUE. */
    fun whole(p: Int, len: Int): Strings {
        val parts = mutableListOf(p until p + len)
        var q = p + len
        while (q + 4 <= data.size && dv.u16(q) == 0x003c) {
            val n = dv.u16(q + 2)
            if (q + 4 + n > data.size) bad()
            parts += q + 4 until q + 4 + n
            q += 4 + n
        }
        return Strings(data, parts)
    }

    if (dv.u16(0) != 0x0809) bad()
    if (dv.u16(4) != 0x0600) throw BookException("xls-old")
    scan(0) { type, p, len ->
        when (type) {
            0x002f -> bad() // protetto da password
            0x0022 -> if (dv.u16(p) == 1) base = LocalDate.of(1904, 1, 1)
            0x041e -> formats[dv.u16(p)] = one(p + 2, p + len).read(2)
            0x00e0 -> xfs += dv.u16(p + 2)
            0x0085 -> if (dv.u8(p + 5) == 0) found += one(p + 6, p + len).read(1) to dv.getInt(p)
            0x00fc -> {
                val r = whole(p, len)
                r.num(4)
                val n = r.num(4)
                if (n !in 0..data.size) bad()
                sst = List(n) { r.read(2) }
            }
        }
    }
    val dates = xfs.map { isDateFormat(it, formats[it]) }

    found.map { (name, at) ->
        val rows = mutableListOf<MutableList<String>>()
        var pending: Pair<Int, Int>? = null
        fun set(r: Int, c: Int, v: String) {
            if (c >= MAX_XLS_COLUMNS || r > MAX_IMPORT_ROWS + 40) return
            while (rows.size <= r) rows.add(mutableListOf())
            val row = rows[r]
            while (row.size <= c) row.add("")
            row[c] = v.take(2000)
        }
        fun num(r: Int, c: Int, xf: Int, v: Double) = set(
            r, c,
            when {
                !v.isFinite() -> ""
                dates.getOrNull(xf) == true && v in 1.0..2_900_000.0 -> base.plusDays(v.toLong()).toString()
                else -> numberText(v)
            },
        )
        scan(at) { type, p, len ->
            fun u(o: Int) = dv.u16(p + o)
            when (type) {
                0x00fd -> set(u(0), u(2), sst.getOrNull(dv.getInt(p + 6)) ?: "")
                0x0204 -> set(u(0), u(2), one(p + 6, p + len).read(2))
                0x0203 -> num(u(0), u(2), u(4), dv.getDouble(p + 6))
                0x027e -> num(u(0), u(2), u(4), rk(dv.getInt(p + 6)))
                0x00bd -> for (i in 0 until (len - 6) / 6) num(u(0), u(2) + i, u(4 + i * 6), rk(dv.getInt(p + 6 + i * 6)))
                0x0205 -> if (dv.u8(p + 7) == 0) set(u(0), u(2), if (dv.u8(p + 6) == 1) "TRUE" else "FALSE")
                0x0006 -> if (u(12) != 0xffff) num(u(0), u(2), u(4), dv.getDouble(p + 6)) else if (dv.u8(p + 6) == 0) pending = u(0) to u(2)
                0x0207 -> pending?.let { (r, c) ->
                    set(r, c, whole(p, len).read(2))
                    pending = null
                }
            }
        }
        Sheet(name, rows)
    }.ifEmpty { bad() }
} catch (e: BookException) {
    throw e
} catch (e: Exception) {
    throw BookException("xlsx")
}
