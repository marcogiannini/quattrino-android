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

private val SLIDES = listOf("house", "plus", "chart-column", "cloud")

/** Quattro schede di benvenuto, a tutto schermo: al primo avvio o su richiesta dalle Impostazioni. */
@Composable
fun Tutorial(app: AppState, onClose: () -> Unit) {
    var i by rememberSaveable { mutableIntStateOf(0) }
    val last = i == SLIDES.lastIndex
    BackHandler { if (i > 0) i-- else onClose() }
    // Il clickable senza effetto impedisce di toccare ciò che sta sotto.
    Column(
        Modifier.fillMaxSize().background(C.bg).clickable(interactionSource = null, indication = null) {}.safeDrawingPadding().padding(24.dp),
    ) {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        ) {
            Lucide(SLIDES[i], 64.dp, C.accent)
            H1(app.t("tut.title${i + 1}"))
            Text(app.t("tut.text${i + 1}"), color = C.text, fontSize = 17.sp, lineHeight = 24.sp, textAlign = TextAlign.Center)
            Muted("${i + 1} / ${SLIDES.size}")
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Btn(app.t(if (i == 0) "tut.skip" else "tut.back")) { if (i == 0) onClose() else i-- }
            Btn(app.t(if (last) "tut.start" else "tut.next"), primary = true) { if (last) onClose() else i++ }
        }
    }
}
