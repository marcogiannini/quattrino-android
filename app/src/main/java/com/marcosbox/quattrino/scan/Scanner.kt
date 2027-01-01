package com.marcosbox.quattrino.scan

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.time.LocalDate

/** Il ramo "modelli" del repository, fermo a un commit preciso. */
private const val SOURCE = "https://raw.githubusercontent.com/marcogiannini/quattrino-android/0eaa73fed8ab6bfe23780644cd2b2ce9005eb47f/"

private class Part(val name: String, val size: Long, val sha256: String)

private val PARTS = listOf(
    Part("v6-det.onnx", 9_929_594, "090f04abcd9d9a7498bc4ebf677e4cb9bdce1fe4197ddb7e529f1ef44e1ff94f"),
    Part("v6-rec.onnx", 21_234_383, "6f327246b50388f3c176ae304bd95767ea6dc0c9ae92153ef8cbe210b3c14884"),
)

/**
 * La lettura degli scontrini, tutta sul telefono. Il modello non è nell'app: si scarica una volta, su richiesta,
 * nella memoria privata e fuori dal backup di Android.
 */
class Scanner(context: Context) {
    private val dir = File(context.noBackupFilesDir, "scan-v6")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var job: Job? = null

    var installed by mutableStateOf(PARTS.all { File(dir, it.name).length() == it.size })
        private set
    /** Da 0 a 1 durante lo scaricamento, altrimenti nullo. */
    var progress by mutableStateOf<Float?>(null)
        private set
    var failed by mutableStateOf(false)
        private set

    fun download() {
        if (job?.isActive == true || installed) return
        failed = false
        progress = 0f
        job = scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    dir.mkdirs()
                    var done = 0L
                    for (part in PARTS) {
                        fetch(part) { n ->
                            ensureActive()
                            done += n
                            progress = done.toFloat() / PARTS.sumOf { it.size }
                        }
                    }
                }
                installed = true
            } catch (e: IOException) {
                failed = true
            } finally {
                progress = null
            }
        }
    }

    fun cancelDownload() { job?.cancel() }

    fun close() { scope.coroutineContext[Job]?.cancel() }

    fun delete() {
        dir.deleteRecursively()
        installed = false
    }

    private fun fetch(part: Part, onBytes: (Int) -> Unit) {
        val target = File(dir, part.name)
        val temp = File(dir, part.name + ".part")
        val c = URL(SOURCE + part.name).openConnection() as HttpURLConnection
        c.connectTimeout = 20_000
        c.readTimeout = 30_000
        try {
            if (c.responseCode != 200) throw IOException("HTTP ${c.responseCode}")
            val hash = MessageDigest.getInstance("SHA-256")
            var size = 0L
            c.inputStream.use { input ->
                temp.outputStream().use { out ->
                    val chunk = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(chunk)
                        if (n < 0) break
                        size += n
                        if (size > part.size) throw IOException("size")
                        hash.update(chunk, 0, n)
                        out.write(chunk, 0, n)
                        onBytes(n)
                    }
                }
            }
            // Un file incompleto o diverso da quello previsto non si usa.
            if (hash.digest().joinToString("") { "%02x".format(it) } != part.sha256) throw IOException("hash")
            if (!temp.renameTo(target)) throw IOException("rename")
        } finally {
            temp.delete()
            c.disconnect()
        }
    }

<<<<<<< HEAD
    /** Da chiamare fuori dal thread principale. `step` riceve la scritta in lettura e il loro numero; può lanciare [Cancelled]. */
    fun read(img: Img, step: (Int, Int) -> Unit): Receipt? {
=======
    /** Da chiamare fuori dal thread principale. `onProgress` riceve un valore da 0 a 1; può lanciare [Cancelled]. */
    fun read(img: Img, onProgress: (Float) -> Unit): Receipt? {
        val progress = Progress(onProgress)
        val loaded = progress.phase(.1f)
>>>>>>> barra-scontrino
        val env = OrtEnvironment.getEnvironment()
        OrtSession.SessionOptions().use { options ->
            options.setIntraOpNumThreads(Runtime.getRuntime().availableProcessors().coerceIn(1, 4))
            // La memoria usata si libera subito, invece di restare impegnata per la lettura successiva.
            options.setCPUArenaAllocator(false)
            options.setMemoryPatternOptimization(false)
            env.createSession(File(dir, PARTS[0].name).path, options).use { det ->
                env.createSession(File(dir, PARTS[1].name).path, options).use { rec ->
                    val half = floatArrayOf(.5f, .5f, .5f)
                    val model = Model("v6", net(env, det), net(env, rec), rec.metadata.customMetadata.getValue("character").split("\n"), half, half)
<<<<<<< HEAD
                    return Ocr(model, 1280, step = step).automatic(img, LocalDate.now().toString())
=======
                    loaded(1f)
                    return Ocr(model, 1280, progress = progress).automatic(img, LocalDate.now().toString())
>>>>>>> barra-scontrino
                }
            }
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
