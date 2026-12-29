package com.marcosbox.quattrino.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Icona e numero dei testi (`tut.title…`, `tut.text…`) di ogni scheda. */
private val SLIDES = listOf("house" to 1, "plus" to 2, "receipt-euro" to 6, "chart-column" to 3, "users" to 5, "cloud" to 4)

/** Schede di benvenuto, a tutto schermo: al primo avvio o su richiesta dalle Impostazioni. */
@Composable
fun Tutorial(app: AppState, onClose: () -> Unit) {
    var i by rememberSaveable { mutableIntStateOf(0) }
    val last = i == SLIDES.lastIndex
    val (icon, n) = SLIDES[i]
    BackHandler { if (i > 0) i-- else onClose() }
    Slide(app, icon, n, "${i + 1} / ${SLIDES.size}") {
        Btn(app.t(if (i == 0) "tut.skip" else "tut.back")) { if (i == 0) onClose() else i-- }
        Btn(app.t(if (last) "tut.start" else "tut.next"), primary = true) { if (last) onClose() else i++ }
    }
}

/** Una sola scheda di novità, una volta, per chi ha già l'app. `onClose(true)` = apri ciò di cui parla. */
@Composable
fun News(app: AppState, news: String, onClose: (Boolean) -> Unit) {
    BackHandler { onClose(false) }
    val scan = news == "newsScan"
    Slide(app, if (scan) "receipt-euro" else "users", if (scan) 6 else 5, app.t("tut.news")) {
        Btn(app.t("tut.later")) { onClose(false) }
        Btn(app.t(if (scan) "tut.tryScan" else "tut.openPeople"), primary = true) { onClose(true) }
    }
}

@Composable
private fun Slide(app: AppState, icon: String, n: Int, note: String, buttons: @Composable RowScope.() -> Unit) {
    // Il clickable senza effetto impedisce di toccare ciò che sta sotto.
    Column(
        Modifier.fillMaxSize().background(C.bg).clickable(interactionSource = null, indication = null) {}.safeDrawingPadding().padding(24.dp),
    ) {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        ) {
            Lucide(icon, 64.dp, C.accent)
            H1(app.t("tut.title$n"))
            Text(app.t("tut.text$n"), color = C.text, fontSize = 17.sp, lineHeight = 24.sp, textAlign = TextAlign.Center)
            Muted(note)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, content = buttons)
    }
}
