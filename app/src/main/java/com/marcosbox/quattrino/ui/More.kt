package com.marcosbox.quattrino.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.marcosbox.quattrino.BuildConfig
import com.marcosbox.quattrino.data.Book
import java.io.ByteArrayOutputStream
import java.time.LocalDate

private const val MAX_FILE = 20 * 1024 * 1024
private const val REPO = "https://github.com/marcogiannini/quattrino-android"

private fun readText(context: Context, uri: Uri): String {
    context.contentResolver.openInputStream(uri)!!.use { input ->
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            out.write(buffer, 0, n)
            require(out.size() <= MAX_FILE) { "Il file è troppo grande." }
        }
        return out.toString("UTF-8")
    }
}

@Composable
fun MoreScreen(context: Context, book: Book, change: ((Book) -> Unit) -> Unit, say: (String) -> Unit) {
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            runCatching { context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(book.exportBackup().toByteArray()) } }
                .onSuccess { say("Backup salvato") }.onFailure { say("Backup non riuscito") }
        }
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                val text = readText(context, uri)
                var n = 0
                change { n = it.importBackup(text); it.generateRecurring(LocalDate.now()) }
                n
            }.onSuccess { say("Importate $it voci") }.onFailure { say(it.message ?: "Importazione non riuscita") }
        }
    }
    var name by rememberSaveable { mutableStateOf("") }
    var income by rememberSaveable { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Backup", fontWeight = FontWeight.Bold)
        Text("I dati stanno solo su questo telefono. Salva ogni tanto un backup: è compatibile con la web app (file senza passphrase).", color = Muted)
        Button(onClick = { export.launch("quattrino-${LocalDate.now()}.json") }) { Text("Salva backup") }
        OutlinedButton(onClick = { import.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) }) { Text("Importa backup") }
        HorizontalDivider()
        Text("Nuova categoria", fontWeight = FontWeight.Bold)
        OutlinedTextField(name, { name = it.take(60) }, label = { Text("Nome") }, singleLine = true)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(!income, { income = false }, label = { Text("Uscita") })
            FilterChip(income, { income = true }, label = { Text("Entrata") })
        }
        OutlinedButton(enabled = name.isNotBlank(), onClick = {
            val added = name
            change { it.addCategory(added, income) }
            name = ""
            say("Categoria aggiunta")
        }) { Text("Aggiungi") }
        HorizontalDivider()
        Text("Informazioni", fontWeight = FontWeight.Bold)
        Text("Quattrino ${BuildConfig.VERSION_NAME} · software libero, GPL 3 o successiva", color = Muted)
        TextButton(onClick = { open(context, "$REPO/blob/main/PRIVACY.md", say) }) { Text("Informativa sulla privacy") }
        TextButton(onClick = { open(context, REPO, say) }) { Text("Codice sorgente") }
    }
}

private fun open(context: Context, url: String, say: (String) -> Unit) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }.onFailure { say("Nessun browser disponibile") }
}
