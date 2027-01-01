@file:OptIn(ExperimentalMaterial3Api::class)

package com.marcosbox.quattrino.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.marcosbox.quattrino.data.BudgetStatus
import com.marcosbox.quattrino.data.Category
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset

val C: Palette @Composable get() = LocalPalette.current

private val vectors = HashMap<String, ImageVector>()

private fun vector(name: String): ImageVector = vectors.getOrPut(name) {
    val b = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
    for (d in ICON_PATHS[name] ?: ICON_PATHS.getValue("tag")) {
        b.addPath(addPathNodes(d), stroke = SolidColor(Color.Black), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
    }
    b.build()
}

@Composable
fun Lucide(name: String, size: Dp = 22.dp, tint: Color = LocalContentColor.current, label: String? = null) =
    Icon(vector(name), label, Modifier.size(size), tint)

/** Icona della categoria: Lucide per le predefinite, l'emoji scelta per le altre. */
@Composable
fun CategoryIcon(c: Category?, size: Dp = 22.dp, tint: Color = LocalContentColor.current) {
    val icon = if (c == null) "circle-question-mark" else EMOJI_ICON[c.icon] ?: if (c.icon == "🏷️") "tag" else null
    if (icon != null) Lucide(icon, size, tint) else Text(c!!.icon, fontSize = (size.value * 0.85f).sp, color = tint, maxLines = 1)
}

@Composable
fun H1(text: String) = Text(text, fontFamily = HeadFont, fontWeight = FontWeight.ExtraBold, fontSize = 32.sp, color = C.text, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))

@Composable
fun H2(text: String, modifier: Modifier = Modifier) = Text(text, fontFamily = HeadFont, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, color = C.text, modifier = modifier)

@Composable
fun H3(text: String) = Text(text, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = C.text)

@Composable
fun Muted(text: String, modifier: Modifier = Modifier) = Text(text, color = C.muted, fontSize = 14.sp, lineHeight = 19.sp, modifier = modifier)

@Composable
fun Small(text: String, color: Color = C.text) = Text(text, color = color, fontSize = 14.sp, lineHeight = 19.sp)

@Composable
fun ErrorText(text: String) {
    if (text.isNotEmpty()) Text(text, color = C.accentInk, fontWeight = FontWeight.Bold, fontSize = 14.sp)
}

@Composable
fun Card(content: @Composable ColumnScope.() -> Unit) = Column(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(C.surface).border(1.dp, C.line, RoundedCornerShape(16.dp)).padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp), content = content,
)

@Composable
fun Btn(text: String, modifier: Modifier = Modifier, primary: Boolean = false, danger: Boolean = false, small: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    val border = if (primary) C.accent else if (danger) C.accentInk else C.lineStrong
    Box(
        modifier.heightIn(min = if (small) 40.dp else 48.dp).clip(shape).background(if (primary) C.accent else Color.Transparent)
            .border(1.dp, border, shape).clickable(enabled = enabled, onClick = onClick).padding(horizontal = if (small) 12.dp else 18.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        val color = if (primary) Color.Black else if (danger) C.accentInk else C.text
        Text(text, color = if (enabled) color else color.copy(alpha = 0.45f), fontWeight = FontWeight.Bold, fontSize = if (small) 14.sp else 16.sp, textAlign = TextAlign.Center)
    }
}

/** Scelta esclusiva a segmenti. */
@Composable
fun <T> Segmented(options: List<Pair<T, String>>, selected: T, enabled: Boolean = true, fit: Boolean = false, onSelect: (T) -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(C.raised).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        for ((value, label) in options) {
            val on = value == selected
            Box(
                // `fit`: lo spazio segue la lunghezza delle etichette, così quelle lunghe non vanno a capo.
                Modifier.weight(if (fit) label.length + 3f else 1f).heightIn(min = 40.dp).clip(RoundedCornerShape(9.dp)).background(if (on) C.text else Color.Transparent)
                    .clickable(enabled = enabled) { onSelect(value) }.padding(6.dp),
                contentAlignment = Alignment.Center,
            ) { Text(label, color = if (on) C.bg else C.text, fontWeight = FontWeight.Bold, fontSize = 14.sp, textAlign = TextAlign.Center) }
        }
    }
}

@Composable
fun Chip(label: String, selected: Boolean, icon: String? = null, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Row(
        Modifier.heightIn(min = 40.dp).clip(shape).background(if (selected) C.text else Color.Transparent)
            .border(1.dp, if (selected) C.text else C.lineStrong, shape).clickable(onClick = onClick).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (icon != null) Lucide(icon, 18.dp, if (selected) C.bg else C.text)
        Text(label, color = if (selected) C.bg else C.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun Field(
    label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier.fillMaxWidth(),
    number: Boolean = false, password: Boolean = false, max: Int = 500, placeholder: String? = null, big: Boolean = false,
) = OutlinedTextField(
    value = value,
    onValueChange = { if (it.length <= max) onChange(it) },
    modifier = modifier,
    label = { Text(label) },
    placeholder = placeholder?.let { { Text(it, fontSize = if (big) 34.sp else 16.sp) } },
    singleLine = true,
    shape = RoundedCornerShape(12.dp),
    textStyle = if (big) TextStyle(fontFamily = HeadFont, fontWeight = FontWeight.ExtraBold, fontSize = 34.sp) else LocalTextStyle.current,
    visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
    keyboardOptions = KeyboardOptions(keyboardType = if (password) KeyboardType.Password else if (number) KeyboardType.Decimal else KeyboardType.Text),
)

/** Menu a tendina. */
@Composable
fun <T> Select(label: String?, options: List<Pair<T, String>>, selected: T, modifier: Modifier = Modifier.fillMaxWidth(), enabled: Boolean = true, onSelect: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Column(modifier) {
        if (label != null) Muted(label, Modifier.padding(bottom = 4.dp))
        Box {
            val shape = RoundedCornerShape(12.dp)
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(shape).border(1.dp, C.lineStrong, shape)
                    .clickable(enabled = enabled) { open = true }.padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(options.firstOrNull { it.first == selected }?.second ?: "", color = if (enabled) C.text else C.muted, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text("▾", color = C.muted)
            }
            DropdownMenu(open, { open = false }) {
                for ((value, text) in options) DropdownMenuItem({ Text(text) }, { open = false; onSelect(value) })
            }
        }
    }
}

/** Campo data: tocca per aprire il calendario. */
@Composable
fun DateField(app: AppState, label: String, value: LocalDate?, modifier: Modifier = Modifier.fillMaxWidth(), enabled: Boolean = true, clearable: Boolean = false, onChange: (LocalDate?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Column(modifier) {
        Muted(label, Modifier.padding(bottom = 4.dp))
        val shape = RoundedCornerShape(12.dp)
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(shape).border(1.dp, C.lineStrong, shape)
                .clickable(enabled = enabled) { open = true }.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(value?.let(app::dateLabel) ?: "—", color = if (enabled) C.text else C.muted, modifier = Modifier.weight(1f))
            if (clearable && value != null) Box(Modifier.size(40.dp).clickable { onChange(null) }, contentAlignment = Alignment.Center) { Lucide("x", 18.dp, label = app.t("common.remove")) }
            else Lucide("calendar-days", 18.dp, C.muted)
        }
    }
    if (open) {
        val state = rememberDatePickerState(initialSelectedDateMillis = (value ?: LocalDate.now()).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextButton({
                    state.selectedDateMillis?.let { onChange(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                    open = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton({ open = false }) { Text(app.t("common.cancel")) } },
        ) { DatePicker(state) }
    }
}

/** Foglio dal basso per inserire e modificare. */
@Composable
fun Sheet(title: String, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.surface) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp).imePadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            H2(title)
            content()
        }
    }
}

@Composable
fun Confirm(app: AppState, text: String, onNo: () -> Unit, onYes: () -> Unit) = AlertDialog(
    onDismissRequest = onNo,
    text = { Text(text) },
    confirmButton = { TextButton(onYes) { Text("OK") } },
    dismissButton = { TextButton(onNo) { Text(app.t("common.cancel")) } },
)

@Composable
fun MonthNav(app: AppState, month: YearMonth, onChange: (YearMonth) -> Unit, byYear: Boolean = false) {
    var picking by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        @Composable
        fun arrow(icon: String, label: String, step: Long) = Box(
            Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).border(1.dp, C.lineStrong, RoundedCornerShape(12.dp)).clickable { onChange(month.plusMonths(if (byYear) step * 12 else step)) },
            contentAlignment = Alignment.Center,
        ) { Lucide(icon, 20.dp, C.text, label) }
        arrow("chevron-left", app.t(if (byYear) "common.prevYear" else "common.prevMonth"), -1)
        Text(
            if (byYear) "${month.year}" else app.monthLabel(month).replaceFirstChar { it.titlecase(app.locale) } + " ▾",
            Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable(enabled = !byYear) { picking = true }.padding(vertical = 12.dp), textAlign = TextAlign.Center, fontWeight = FontWeight.Bold, color = C.text)
        arrow("chevron-right", app.t(if (byYear) "common.nextYear" else "common.nextMonth"), 1)
    }
    if (picking) MonthPicker(app, month, { picking = false }) {
        picking = false
        onChange(it)
    }
}

/** Mese e anno scelti direttamente, senza scorrere. */
@Composable
private fun MonthPicker(app: AppState, month: YearMonth, onClose: () -> Unit, onPick: (YearMonth) -> Unit) {
    var shown by remember { mutableStateOf(month) }
    Sheet(app.t("mp.title"), onClose) {
        MonthNav(app, shown, { shown = it }, byYear = true)
        for (row in (1..12).chunked(3)) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (m in row) {
                val value = YearMonth.of(shown.year, m)
                val on = value == month
                val shape = RoundedCornerShape(12.dp)
                Box(
                    Modifier.weight(1f).height(48.dp).clip(shape).background(if (on) C.text else Color.Transparent).border(1.dp, if (on) C.text else C.lineStrong, shape)
                        .semantics { contentDescription = app.monthLabel(value) }.clickable { onPick(value) },
                    contentAlignment = Alignment.Center,
                ) {
                    val name = value.month.getDisplayName(java.time.format.TextStyle.SHORT_STANDALONE, app.locale).removeSuffix(".")
                    Text(name.replaceFirstChar { it.titlecase(app.locale) }, color = if (on) C.bg else C.text, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Btn(app.t("mp.today")) { onPick(YearMonth.now()) }
            Btn(app.t("common.cancel"), onClick = onClose)
        }
    }
}

/** Barra piena sottile. */
@Composable
fun Track(ratio: Double, color: Color, label: String = "") {
    Box(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(4.dp)).background(C.track).semantics { contentDescription = label }) {
        Box(Modifier.fillMaxWidth(ratio.toFloat().coerceIn(0f, 1f)).fillMaxHeight().background(color))
    }
}

/** Avanzamento in centesimi: la luce che scorre dice che si sta lavorando anche quando la barra è ferma. */
@Composable
fun WorkingBar(percent: Int, label: String) {
    val p = C
    val width by animateFloatAsState(percent / 100f, tween(250, easing = LinearEasing), label = "barra")
    val light by rememberInfiniteTransition(label = "luce").animateFloat(-1f, 1f, infiniteRepeatable(tween(1600, easing = LinearEasing)), label = "luce")
    Canvas(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(4.dp)).semantics {
        contentDescription = label
        progressBarRangeInfo = ProgressBarRangeInfo(percent / 100f, 0f..1f)
    }) {
        drawRect(p.track)
        drawRect(p.accent, size = Size(size.width * width, size.height))
        val x = size.width * light
        drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(alpha = .35f), Color.Transparent), x, x + size.width), Offset(x, 0f), size)
    }
}

/** Il "misuratore" del budget: tacca finale, arancione in avviso, rigato se superato. */
@Composable
fun Meter(s: BudgetStatus, height: Dp, label: String) {
    val p = C
    Canvas(Modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(4.dp)).semantics { contentDescription = label }) {
        drawRect(p.track)
        val w = size.width * s.ratio.toFloat().coerceIn(0f, 1f)
        drawRect(if (s.state == "ok") p.text else p.accent, size = Size(w, size.height))
        if (s.state == "over") clipRect(right = w) {
            var x = -size.height
            while (x < w) {
                drawLine(Color.Black, Offset(x, size.height), Offset(x + size.height, 0f), strokeWidth = 4.dp.toPx())
                x += 12.dp.toPx()
            }
        }
        drawRect(p.text, Offset(size.width - 3.dp.toPx(), 0f), Size(3.dp.toPx(), size.height))
    }
}

@Composable
fun Badge(app: AppState, state: String) {
    val on = state != "ok"
    Text(
        app.t("bu.$state"), fontSize = 12.sp, fontWeight = FontWeight.Bold,
        color = if (state == "over") Color.Black else if (on) C.accentInk else C.muted,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(if (state == "over") C.accent else Color.Transparent)
            .border(1.dp, if (on) C.accent else C.lineStrong, RoundedCornerShape(50)).padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

/** Riga etichetta a sinistra, importo a destra. */
@Composable
fun Line(left: String, right: String, leftColor: Color = C.text, rightColor: Color = C.text) = Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(left, color = leftColor, fontSize = 14.sp, modifier = Modifier.weight(1f))
    Text(right, color = rightColor, fontSize = 14.sp, fontWeight = FontWeight.Bold)
}

@Composable
fun Divider1() = HorizontalDivider(color = C.line)
