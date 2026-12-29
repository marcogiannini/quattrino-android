package com.marcosbox.provascontrini

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.ImageDecoder
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Debug
import android.provider.MediaStore
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.*
import androidx.core.content.FileProvider
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.time.LocalDate
import java.util.Locale
import kotlin.concurrent.thread

/** Un modo di leggere: modello e lato massimo su cui si cercano le scritte (0 = automatico). */
private class Mode(val name: String, val model: String, val side: Int)

private val AUTO = Mode("Automatico (31 MB)", "v6", 0)
private val MODES = listOf(AUTO, Mode("Ricerca fine (31 MB)", "v6", 2000), Mode("Leggero (13 MB)", "v3", 2000))

class MainActivity : Activity() {
    private lateinit var status: TextView
    private lateinit var result: TextView
    private lateinit var picture: ImageView
    private lateinit var stop: Button
    private lateinit var copy: Button
    private lateinit var buttons: List<Button>
    private lateinit var compare: CheckBox
    @Volatile private var cancelled = false
    private val photo get() = File(cacheDir, "foto/scatto.jpg")

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val dp = resources.displayMetrics.density
        fun text(s: String, size: Float = 16f, bold: Boolean = false) = TextView(this).apply {
            text = s; textSize = size; setPadding(0, (6 * dp).toInt(), 0, (6 * dp).toInt()); if (bold) setTypeface(null, Typeface.BOLD)
        }
        fun button(s: String, action: () -> Unit) = Button(this).apply { text = s; isAllCaps = false; setOnClickListener { action() } }
        val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; val p = (16 * dp).toInt(); setPadding(p, p, p, p) }
        compare = CheckBox(this).apply { text = "Confronta tre modi di leggere (più lento)" }
        buttons = listOf(button("Scatta una foto", ::shoot), button("Scegli una foto", ::choose), button("Prova con un esempio finto") { read(null) })
        stop = button("Ferma") { cancelled = true }.apply { visibility = View.GONE }
        status = text("Pronto.")
        result = text("").apply { setTextIsSelectable(true) }
        copy = button("Copia il risultato") {
            getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Prova scontrini", result.text))
            Toast.makeText(this, "Copiato", Toast.LENGTH_SHORT).show()
        }.apply { visibility = View.GONE }
        picture = ImageView(this).apply { adjustViewBounds = true; maxHeight = (320 * dp).toInt() }
        listOf(
            text("Prova scontrini 3", 24f, true),
            text("App di prova, separata da Quattrino. Legge lo scontrino sul telefono: non ha accesso a Internet, quindi la foto non può uscire da qui.", 14f),
            *buttons.toTypedArray(), compare, status, stop, result, copy, picture,
        ).forEach(column::addView)
        val scroll = ScrollView(this).apply { addView(column) }
        // Da Android 15 l'app disegna anche sotto le barre di sistema.
        if (Build.VERSION.SDK_INT >= 30) scroll.setOnApplyWindowInsetsListener { v, insets ->
            val b = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            v.setPadding(b.left, b.top, b.right, b.bottom)
            insets
        }
        setContentView(scroll)
    }

    private fun shoot() {
        photo.parentFile!!.mkdirs()
        photo.delete()
        val uri = FileProvider.getUriForFile(this, "$packageName.foto", photo)
        try {
            startActivityForResult(Intent(MediaStore.ACTION_IMAGE_CAPTURE).putExtra(MediaStore.EXTRA_OUTPUT, uri)
                .addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION), 1)
        } catch (e: ActivityNotFoundException) {
            status.text = "Non trovo un'app fotocamera: usa \"Scegli una foto\"."
        }
    }

    private fun choose() = startActivityForResult(Intent(Intent.ACTION_GET_CONTENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE), 2)

    @Deprecated("Basta per una prova")
    override fun onActivityResult(request: Int, code: Int, data: Intent?) {
        if (code != RESULT_OK) return
        if (request == 1 && photo.length() > 0) read(Uri.fromFile(photo)) else if (request == 2) data?.data?.let(::read)
    }

    /** `uri` nullo = l'esempio. */
    private fun read(uri: Uri?) {
        cancelled = false
        busy(true)
        result.text = ""
        copy.visibility = View.GONE
        val modes = if (compare.isChecked) MODES else listOf(AUTO)
        thread {
            val report = StringBuilder("${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}, ${Build.SUPPORTED_ABIS.first()}\n")
            var end = "Finito."
            try {
                val source = if (uri == null) ImageDecoder.createSource(assets, "esempio.jpg") else ImageDecoder.createSource(contentResolver, uri)
                val bitmap = ImageDecoder.decodeBitmap(source) { d, info, _ ->
                    d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val side = maxOf(info.size.width, info.size.height)
                    if (side > 2000) d.setTargetSize(info.size.width * 2000 / side, info.size.height * 2000 / side)
                }
                runOnUiThread { picture.setImageBitmap(bitmap) }
                val px = IntArray(bitmap.width * bitmap.height)
                bitmap.getPixels(px, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
                val img = Img(bitmap.width, bitmap.height, px)
                report.append("Foto ${bitmap.width}×${bitmap.height}\n")
                for (mode in modes) {
                    show("${mode.name}: preparo il modello…")
                    report.append("\n").append(run(mode, img))
                    val soFar = report.toString()
                    runOnUiThread { result.text = soFar }
                }
            } catch (e: Cancelled) {
                end = "Fermato."
            } catch (e: OutOfMemoryError) {
                end = "Memoria del telefono insufficiente per questa prova."
            } catch (e: Throwable) {
                end = "Non riuscito: ${e.javaClass.simpleName} ${e.message}"
            }
            if (uri?.scheme == "file") photo.delete() // La foto scattata qui non resta sul telefono.
            runOnUiThread {
                status.text = end
                result.text = report
                copy.visibility = View.VISIBLE
                busy(false)
            }
        }
    }

    private fun busy(on: Boolean) {
        buttons.forEach { it.isEnabled = !on }
        compare.isEnabled = !on
        stop.visibility = if (on) View.VISIBLE else View.GONE
        if (on) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun show(s: String) = runOnUiThread { status.text = s }
    private fun sec(ns: Long) = String.format(Locale.ITALY, "%.1f s", ns / 1e9)
    private fun euro(c: Int) = String.format(Locale.ITALY, "%,.2f €", c / 100.0)

    private fun run(mode: Mode, img: Img): String {
        val t0 = System.nanoTime()
        val env = OrtEnvironment.getEnvironment()
        val options = OrtSession.SessionOptions().apply { setIntraOpNumThreads(Runtime.getRuntime().availableProcessors().coerceIn(1, 4)); setCPUArenaAllocator(false); setMemoryPatternOptimization(false) }
        fun open(name: String) = env.createSession(assets.open("${mode.model}-$name.onnx").use { it.readBytes() }, options)
        val det = open("det")
        val rec = open("rec")
        try {
            val light = mode.model == "v3"
            val model = Model(
                mode.name, net(env, det), net(env, rec), rec.metadata.customMetadata.getValue("character").split("\n"),
                if (light) floatArrayOf(.485f, .456f, .406f) else floatArrayOf(.5f, .5f, .5f),
                if (light) floatArrayOf(.229f, .224f, .225f) else floatArrayOf(.5f, .5f, .5f),
            )
            val t1 = System.nanoTime()
            show("${mode.name}: cerco le scritte…")
            val time = Timing()
            val r = Ocr(model, mode.side, time) { i, n ->
                if (cancelled) throw Cancelled()
                show("${mode.name}: leggo la riga ${i + 1} di $n…")
            }.let { val today = LocalDate.now().toString(); if (mode.side == 0) it.automatic(img, today) else it.receipt(img, today) }
            if (cancelled) throw Cancelled()
            val all = System.nanoTime() - t0
            return buildString {
                append("■ ${mode.name}\n")
                append("TEMPO TOTALE: ${sec(all)}\n")
                append("(modello ${sec(t1 - t0)}, ricerca ${sec(time.detect)}, lettura ${sec(time.read)}; ${time.boxes} scritte, ${time.passes} passaggi, memoria ${Debug.getPss() / 1024} MB)\n")
                if (r == null) append("Nessuna scritta trovata.\n") else {
                    if (r.slip) append("Ricevuta del POS\n")
                    append("Totale: ${r.total?.let(::euro) ?: "non trovato"}${if (r.total == null) "" else if (r.sure) " — sicuro" else " — da confermare"}\n")
                    if (r.candidates.size > 1) append("Valori trovati: ${r.candidates.joinToString { euro(it) }}\n")
                    append("Data: ${r.date?.split("-")?.reversed()?.joinToString("/") ?: "non trovata"}\n")
                    append("Pagamento: ${when (r.pay) { "card" -> "elettronico"; "cash" -> "contanti"; else -> "non trovato" }}\n")
                    append("Negozio: ${r.shop ?: "non trovato"}\n")
                    append("Testo letto:\n${r.lines.joinToString("\n") { "  $it" }}\n")
                }
            }
        } finally {
            det.close(); rec.close(); options.close()
        }
    }

    private fun net(env: OrtEnvironment, session: OrtSession) = Net { data, shape ->
        val buffer = ByteBuffer.allocateDirect(data.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().put(data).also { it.rewind() }
        OnnxTensor.createTensor(env, buffer, LongArray(shape.size) { shape[it].toLong() }).use { x ->
            session.run(mapOf(session.inputNames.first() to x)).use { out ->
                val y = out[0] as OnnxTensor
                Out(y.floatBuffer, IntArray(y.info.shape.size) { y.info.shape[it].toInt() })
            }
        }
    }
}
