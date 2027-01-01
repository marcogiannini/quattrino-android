package com.marcosbox.quattrino.ui

import android.content.ActivityNotFoundException
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.marcosbox.quattrino.scan.Cancelled
import com.marcosbox.quattrino.scan.Img
import com.marcosbox.quattrino.scan.Receipt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

/** I metodi che uno scontrino chiama "pagamento elettronico". */
internal val CARDS = listOf("debit", "credit", "wallet")

/** "BAR LA FENICE" → "Bar La Fenice"; un nome già in minuscolo resta com'è. */
internal fun shopName(s: String, locale: Locale): String {
    val clean = s.trim().take(60)
    if (clean.any { it.isLowerCase() }) return clean
    return clean.lowercase(locale).split(" ").filter { it.isNotEmpty() }.joinToString(" ") { w -> w.replaceFirstChar { it.titlecase(locale) } }
}

/**
 * Il pulsante "Leggi scontrino" di un nuovo movimento: la prima volta propone di scaricare il modello,
 * poi fa scattare o scegliere una foto, la allega e la legge.
 */
@Composable
fun ScanField(app: AppState, onStart: () -> Unit, onPhoto: (String) -> Unit, onBusy: (Boolean) -> Unit, onResult: (Receipt) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scanner = app.scanner
    var open by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    // Nullo = nessuna lettura in corso.
    var stop by remember { mutableStateOf<AtomicBoolean?>(null) }
<<<<<<< HEAD
=======
    // Avanzamento della lettura, in centesimi.
    var done by remember { mutableIntStateOf(0) }
>>>>>>> barra-scontrino
    val shot = remember { File(context.cacheDir, "scan/foto.jpg") }
    // Chiudendo la scheda la lettura si ferma e lo scatto temporaneo si elimina.
    DisposableEffect(Unit) { onDispose { stop?.set(true); shot.delete() } }

    fun read(uri: Uri) {
        val flag = AtomicBoolean(false)
        stop = flag
        open = false
        status = ""
<<<<<<< HEAD
=======
        done = 0
>>>>>>> barra-scontrino
        onStart()
        scope.launch {
            onBusy(true)
            val saved = withContext(Dispatchers.Default) { runCatching { app.storage.saveReceipt(shrink(context, uri)) }.getOrNull() }
            if (saved != null) {
                onPhoto(saved)
                app.sync.receiptAdded(saved)
            }
            onBusy(false)
            val result = withContext(Dispatchers.Default) {
                try {
                    val bitmap = decode(context, uri, 2000)
                    val px = IntArray(bitmap.width * bitmap.height)
                    bitmap.getPixels(px, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
<<<<<<< HEAD
                    Result.success(scanner.read(Img(bitmap.width, bitmap.height, px)) { _, _ -> if (flag.get()) throw Cancelled() })
=======
                    Result.success(scanner.read(Img(bitmap.width, bitmap.height, px)) { part ->
                        if (flag.get()) throw Cancelled()
                        done = (part * 100).toInt()
                    })
>>>>>>> barra-scontrino
                } catch (e: Exception) {
                    Result.failure(e)
                } catch (e: OutOfMemoryError) {
                    Result.failure(e)
                }
            }
            shot.delete()
            stop = null
            val r = result.getOrNull()
            if (flag.get()) return@launch
            if (r == null) status = app.t("sc.fail") else onResult(r)
        }
    }

    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if (ok && shot.length() > 0) read(Uri.fromFile(shot)) }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) read(uri) }

    val progress = scanner.progress
    if (stop != null) {
        Muted(app.t("sc.busy"))
<<<<<<< HEAD
=======
        WorkingBar(done, app.t("sc.busy"))
>>>>>>> barra-scontrino
        Btn(app.t("sc.stop"), small = true) { stop?.set(true) }
        return
    }
    Btn(app.t("sc.read"), Modifier.fillMaxWidth()) { open = !open; status = "" }
    if (!open) Muted(app.t("sc.help"))
    else if (progress != null) {
        Muted(app.t("sc.loading", "n" to (progress * 100).toInt()))
<<<<<<< HEAD
=======
        WorkingBar((progress * 100).toInt(), app.t("sc.model"))
>>>>>>> barra-scontrino
        Btn(app.t("common.cancel"), small = true) { scanner.cancelDownload() }
    } else if (!scanner.installed) {
        Small(app.t("sc.ask"))
        if (scanner.failed) ErrorText(app.t("sc.dlFail"))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Btn(app.t("sc.get"), primary = true, small = true) { scanner.download() }
            Btn(app.t("sc.later"), small = true) { open = false }
        }
    } else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Btn(app.t("sc.shoot"), Modifier.weight(1f), primary = true, small = true) {
            shot.parentFile!!.mkdirs()
            shot.delete()
            try {
                camera.launch(FileProvider.getUriForFile(context, "${context.packageName}.scan", shot))
            } catch (e: ActivityNotFoundException) {
                status = app.t("sc.noCamera")
            }
        }
        Btn(app.t("sc.choose"), Modifier.weight(1f), small = true) { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    }
    if (status.isNotEmpty()) ErrorText(status)
}

/** Nelle impostazioni: dove sta il modello e come liberare lo spazio. */
@Composable
fun ScanPanel(app: AppState) = Card {
    H2(app.t("sc.model"))
    Muted(app.t(if (app.scanner.installed) "sc.modelOn" else "sc.modelOff"))
    if (app.scanner.installed) Btn(app.t("sc.modelDelete"), danger = true, small = true) { app.scanner.delete() }
}
