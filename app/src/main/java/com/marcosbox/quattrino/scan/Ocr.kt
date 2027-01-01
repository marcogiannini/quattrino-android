package com.marcosbox.quattrino.scan

import java.nio.FloatBuffer
import kotlin.math.*

/** Immagine a colori: un intero 0xRRGGBB per punto. */
class Img(val w: Int, val h: Int, val px: IntArray) {
    /** Ruota di 90° in senso orario, `times` volte. */
    fun rotated(times: Int): Img {
        var r = this
        repeat(times) {
            val s = r
            val out = IntArray(s.w * s.h)
            for (y in 0 until s.h) for (x in 0 until s.w) out[x * s.h + (s.h - 1 - y)] = s.px[y * s.w + x]
            r = Img(s.h, s.w, out)
        }
        return r
    }
}

class Out(val data: FloatBuffer, val shape: IntArray)

/** Una rete neurale: il motore cambia (telefono, prove sul computer), il resto del codice no. */
fun interface Net { fun run(data: FloatArray, shape: IntArray): Out }

/** `mean`/`std` nell'ordine blu, verde, rosso usato dai modelli PP-OCR. */
class Model(val name: String, val det: Net, val rec: Net, val chars: List<String>, val mean: FloatArray, val std: FloatArray)

class Word(val t: String, val x0: Float, val y0: Float, val x1: Float, val y1: Float)

class Cancelled : RuntimeException()

/** Rettangolo inclinato: centro, asse lungo la scritta (ux, uy), larghezza e altezza. */
private class Box(val cx: Float, val cy: Float, val ux: Float, val uy: Float, val w: Float, val h: Float)

class Timing { var detect = 0L; var read = 0L; var boxes = 0; var passes = 0 }

<<<<<<< HEAD
class Ocr(private val m: Model, private val detSide: Int, private val time: Timing = Timing(), private val step: (Int, Int) -> Unit = { _, _ -> }) {
=======
/**
 * Quanto manca, da 0 a 1. Non si sa in anticipo se servirà un secondo passaggio: ogni fase occupa una parte
 * di ciò che resta, così la barra non torna mai indietro. `report` può lanciare [Cancelled].
 */
class Progress(private val report: (Float) -> Unit = {}) {
    private var at = 0f

    /** Apre una fase che occupa `share` di ciò che resta; la funzione restituita ne segna l'avanzamento, da 0 a 1. */
    fun phase(share: Float): (Float) -> Unit {
        val from = at
        val size = (1 - from) * share
        return { part ->
            at = max(at, from + size * min(1f, part))
            report(at)
        }
    }
}

class Ocr(private val m: Model, private val detSide: Int, private val time: Timing = Timing(), private val progress: Progress = Progress()) {
>>>>>>> barra-scontrino

    private fun sample(img: Img, fx: Float, fy: Float, out: FloatArray) {
        val x = fx.coerceIn(0f, img.w - 1f)
        val y = fy.coerceIn(0f, img.h - 1f)
        val x0 = x.toInt(); val y0 = y.toInt()
        val x1 = min(x0 + 1, img.w - 1); val y1 = min(y0 + 1, img.h - 1)
        val a = x - x0; val b = y - y0
        val p = img.px[y0 * img.w + x0]; val q = img.px[y0 * img.w + x1]; val r = img.px[y1 * img.w + x0]; val s = img.px[y1 * img.w + x1]
        for (c in 0..2) {
            val sh = c * 8 // 0 = blu, 1 = verde, 2 = rosso
            val top = (p shr sh and 255) * (1 - a) + (q shr sh and 255) * a
            val bottom = (r shr sh and 255) * (1 - a) + (s shr sh and 255) * a
            out[c] = top * (1 - b) + bottom * b
        }
    }

    private fun detect(img: Img): List<Box> {
        // Le foto piccole si ingrandiscono, quelle grandi si riducono fino a `detSide`.
        val short = min(img.w, img.h)
        val ratio = if (short < 736) 736f / short else min(1f, max(detSide.toFloat() / max(img.w, img.h), 736f / short))
        val w = max(1, (img.w * ratio / 32).roundToInt()) * 32
        val h = max(1, (img.h * ratio / 32).roundToInt()) * 32
        val data = FloatArray(3 * w * h)
        val c = FloatArray(3)
        val sx = img.w.toFloat() / w; val sy = img.h.toFloat() / h
        for (y in 0 until h) for (x in 0 until w) {
            sample(img, (x + .5f) * sx - .5f, (y + .5f) * sy - .5f, c)
            for (k in 0..2) data[k * w * h + y * w + x] = (c[k] / 255f - m.mean[k]) / m.std[k]
        }
        val prob = FloatArray(w * h).also { m.det.run(data, intArrayOf(1, 3, h, w)).data.get(it) }
        return boxes(prob, w, h).map { Box(it.cx * sx, it.cy * sy, it.ux, it.uy, it.w * hypot(it.ux * sx, it.uy * sy), it.h * hypot(it.uy * sx, it.ux * sy)) }
    }

    /** Le zone di testo: gruppi di punti sopra la soglia, ognuno chiuso nel rettangolo più piccolo e poi allargato. */
    private fun boxes(prob: FloatArray, w: Int, h: Int): List<Box> {
        val on = BooleanArray(w * h)
        for (y in 0 until h) for (x in 0 until w) if (prob[y * w + x] > .3f) {
            on[y * w + x] = true
            if (x + 1 < w) on[y * w + x + 1] = true
            if (y + 1 < h) on[(y + 1) * w + x] = true
            if (x + 1 < w && y + 1 < h) on[(y + 1) * w + x + 1] = true
        }
        val out = ArrayList<Box>()
        val stack = IntArray(w * h)
        for (start in on.indices) {
            if (!on[start]) continue
            var n = 0; var count = 0
            stack[n++] = start; on[start] = false
            // Per ogni riga bastano il primo e l'ultimo punto.
            val left = HashMap<Int, Int>(); val right = HashMap<Int, Int>()
            while (n > 0) {
                val p = stack[--n]; val x = p % w; val y = p / w
                count++
                left[y] = min(left[y] ?: x, x); right[y] = max(right[y] ?: x, x)
                for (dy in -1..1) for (dx in -1..1) {
                    val xx = x + dx; val yy = y + dy
                    if (xx in 0 until w && yy in 0 until h && on[yy * w + xx]) { on[yy * w + xx] = false; stack[n++] = yy * w + xx }
                }
            }
            if (count < 6) continue
            val pts = left.map { floatArrayOf(it.value.toFloat(), it.key.toFloat()) } + right.map { floatArrayOf(it.value.toFloat(), it.key.toFloat()) }
            val b = minRect(hull(pts)) ?: continue
            if (min(b.w, b.h) < 3 || score(prob, w, h, b) < .5f) continue
            val d = b.w * b.h * 1.6f / (2 * (b.w + b.h))
            val big = Box(b.cx, b.cy, b.ux, b.uy, b.w + 2 * d, b.h + 2 * d)
            if (min(big.w, big.h) >= 5) out += big
        }
        return out
    }

    private fun score(prob: FloatArray, w: Int, h: Int, b: Box): Float {
        val rx = (abs(b.ux) * b.w + abs(b.uy) * b.h) / 2; val ry = (abs(b.uy) * b.w + abs(b.ux) * b.h) / 2
        var sum = 0f; var n = 0
        for (y in max(0, (b.cy - ry).toInt())..min(h - 1, ceil(b.cy + ry).toInt())) for (x in max(0, (b.cx - rx).toInt())..min(w - 1, ceil(b.cx + rx).toInt())) {
            val dx = x - b.cx; val dy = y - b.cy
            if (abs(dx * b.ux + dy * b.uy) <= b.w / 2 + .5f && abs(-dx * b.uy + dy * b.ux) <= b.h / 2 + .5f) { sum += prob[y * w + x]; n++ }
        }
        return if (n == 0) 0f else sum / n
    }

    private fun hull(points: List<FloatArray>): List<FloatArray> {
        val p = points.sortedWith(compareBy({ it[0] }, { it[1] }))
        fun half(list: List<FloatArray>): ArrayList<FloatArray> {
            val s = ArrayList<FloatArray>()
            for (q in list) {
                while (s.size >= 2) {
                    val a = s[s.size - 2]; val b = s[s.size - 1]
                    if ((b[0] - a[0]) * (q[1] - a[1]) - (b[1] - a[1]) * (q[0] - a[0]) <= 0) s.removeAt(s.size - 1) else break
                }
                s += q
            }
            s.removeAt(s.size - 1)
            return s
        }
        return half(p) + half(p.asReversed())
    }

    private fun minRect(h: List<FloatArray>): Box? {
        if (h.size < 3) return null
        var best: Box? = null; var area = Float.MAX_VALUE
        for (i in h.indices) {
            val a = h[i]; val b = h[(i + 1) % h.size]
            val len = hypot(b[0] - a[0], b[1] - a[1])
            if (len < 1e-3f) continue
            var ux = (b[0] - a[0]) / len; var uy = (b[1] - a[1]) / len
            // L'asse va sempre da sinistra a destra, entro 45° dall'orizzontale.
            if (abs(ux) < abs(uy)) { val t = ux; ux = -uy; uy = t }
            if (ux < 0) { ux = -ux; uy = -uy }
            var u0 = Float.MAX_VALUE; var u1 = -Float.MAX_VALUE; var v0 = Float.MAX_VALUE; var v1 = -Float.MAX_VALUE
            for (p in h) {
                val u = p[0] * ux + p[1] * uy; val v = -p[0] * uy + p[1] * ux
                u0 = min(u0, u); u1 = max(u1, u); v0 = min(v0, v); v1 = max(v1, v)
            }
            val s = (u1 - u0) * (v1 - v0)
            if (s < area) {
                area = s
                val u = (u0 + u1) / 2; val v = (v0 + v1) / 2
                best = Box(u * ux - v * uy, u * uy + v * ux, ux, uy, u1 - u0, v1 - v0)
            }
        }
        return best
    }

    private fun read(img: Img, b: Box): String {
        val natural = max(1, ceil(48 * b.w / b.h).toInt())
        // Larghezza su misura: riempire di vuoto le scritte corte costa tempo e non aiuta.
        val width = ((max(96, natural) + 15) / 16 * 16).coerceAtMost(3200)
        val used = min(natural, width)
        val data = FloatArray(3 * 48 * width)
        val c = FloatArray(3)
        for (y in 0 until 48) for (x in 0 until used) {
            val u = ((x + .5f) / used - .5f) * b.w; val v = ((y + .5f) / 48 - .5f) * b.h
            sample(img, b.cx + u * b.ux - v * b.uy, b.cy + u * b.uy + v * b.ux, c)
            for (k in 0..2) data[(k * 48 + y) * width + x] = c[k] / 127.5f - 1f
        }
        val o = m.rec.run(data, intArrayOf(1, 3, 48, width))
        val steps = o.shape[1]; val n = o.shape[2]
        val s = StringBuilder(); var last = 0; var sum = 0f; var count = 0
        val row = FloatArray(n)
        o.data.rewind()
        for (t in 0 until steps) {
            o.data.get(row)
            var k = 0
            for (i in 1 until n) if (row[i] > row[k]) k = i
            if (k != 0 && k != last) { s.append(m.chars.getOrElse(k - 1) { " " }); sum += row[k]; count++ }
            last = k
        }
        return if (count > 0 && sum / count >= .5f) s.toString() else ""
    }

<<<<<<< HEAD
    private fun words(img: Img, found: List<Box>): List<Word> = found.mapIndexedNotNull { i, b ->
        step(i, found.size)
        val t = read(img, b)
        val rx = (abs(b.ux) * b.w + abs(b.uy) * b.h) / 2; val ry = (abs(b.uy) * b.w + abs(b.ux) * b.h) / 2
        if (t.isBlank()) null else Word(t, b.cx - rx, b.cy - ry, b.cx + rx, b.cy + ry)
=======
    private fun words(img: Img, found: List<Box>): List<Word> {
        val step = progress.phase(.85f)
        // Una scritta lunga costa più di una corta.
        val total = found.sumOf { (it.w / it.h).toDouble() }
        var done = 0.0
        return found.mapNotNull { b ->
            val word = word(img, b)
            done += b.w / b.h
            step((done / total).toFloat())
            word
        }
    }

    private fun word(img: Img, b: Box): Word? {
        val t = read(img, b)
        val rx = (abs(b.ux) * b.w + abs(b.uy) * b.h) / 2; val ry = (abs(b.uy) * b.w + abs(b.ux) * b.h) / 2
        return if (t.isBlank()) null else Word(t, b.cx - rx, b.cy - ry, b.cx + rx, b.cy + ry)
>>>>>>> barra-scontrino
    }

    /** La zona come si trova dopo aver girato la foto di 90° in senso orario. */
    private fun turned(b: Box, height: Int) = Box(height - 1 - b.cy, b.cx, b.ux, b.uy, b.h, b.w)

    private fun attempt(img: Img, found: List<Box>, today: String): Receipt {
        val t = System.nanoTime()
        time.passes++; time.boxes = found.size
        return parse(words(img, found), today).also { time.read += System.nanoTime() - t }
    }

    /** Prima una ricerca veloce; se il totale non è sicuro, una più fine. */
    fun automatic(photo: Img, today: String): Receipt? {
<<<<<<< HEAD
        val quick = Ocr(m, 1280, time, step).receipt(photo, today)
        if (quick?.complete == true || max(photo.w, photo.h) <= 1400) return quick
        // Sui telefoni con poca memoria la ricerca fine può non riuscire: resta il risultato della prima.
        val fine = try { Ocr(m, 2000, time, step).receipt(photo, today) } catch (e: OutOfMemoryError) { null } ?: return quick
=======
        val quick = Ocr(m, 1280, time, progress).receipt(photo, today)
        if (quick?.complete == true || max(photo.w, photo.h) <= 1400) return quick
        // Sui telefoni con poca memoria la ricerca fine può non riuscire: resta il risultato della prima.
        val fine = try { Ocr(m, 2000, time, progress).receipt(photo, today) } catch (e: OutOfMemoryError) { null } ?: return quick
>>>>>>> barra-scontrino
        return if (quick == null || fine.sure || fine.score > quick.score) fine else quick
    }

    fun receipt(photo: Img, today: String): Receipt? {
        val t = System.nanoTime()
<<<<<<< HEAD
        val found = detect(photo)
        time.detect += System.nanoTime() - t
=======
        val searched = progress.phase(.25f)
        val found = detect(photo)
        time.detect += System.nanoTime() - t
        searched(1f)
>>>>>>> barra-scontrino
        if (found.isEmpty()) return null
        // Scritte quasi tutte più alte che larghe: lo scontrino è di traverso, inutile leggerle così.
        val long = found.filter { max(it.w, it.h) > 2 * min(it.w, it.h) }
        val sideways = long.count { it.h > it.w } > long.size * .6
        var best: Receipt? = null
        // Dritta o di traverso; l'altro verso serve solo se non si riconosce nessuna parola nota.
        for (turns in if (sideways) intArrayOf(1, 3) else intArrayOf(0, 2)) {
            var boxes = found
            var height = photo.h; var width = photo.w
            repeat(turns) { val h = height; boxes = boxes.map { b -> turned(b, h) }; height = width.also { width = h } }
            val r = attempt(photo.rotated(turns), boxes, today)
            if (best == null || r.score > best.score) best = r
            if (r.score >= 4) break
        }
        return best
    }
}
