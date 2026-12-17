package app.shiori.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.shiori.data.Doc
import app.shiori.ui.theme.CoverInk
import app.shiori.ui.theme.Literata
import app.shiori.ui.theme.LocalColors
import app.shiori.ui.theme.ShioriColors
import app.shiori.ui.theme.ToneNames
import app.shiori.ui.theme.Tones
import app.shiori.ui.theme.ZenKaku
import kotlin.math.abs
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

// ---------- covers ----------

val CoverShape: Shape = RoundedCornerShape(topStart = 2.dp, bottomStart = 2.dp, topEnd = 4.dp, bottomEnd = 4.dp)

/** A stable cover look for each file: about a third are plain "paper", the rest take a tone. */
/** A new file has a plain white cover; you can give it a color from its press-and-hold menu. */
fun coverColors(doc: Doc, c: ShioriColors): Pair<Color, Color> {
    val i = doc.meta.color
    return if (i in 1..Tones.size) Tones[i - 1] to CoverInk else c.pageCover to c.ink
}

fun coverHeight(doc: Doc, base: Int = 108): Dp = (base + abs(doc.relPath.hashCode() / 7) % 13).dp

@Composable
fun Cover(
    doc: Doc,
    width: Dp,
    height: Dp,
    modifier: Modifier = Modifier,
    textSize: TextUnit = 11.sp,
    showTitle: Boolean = true,
) {
    val c = LocalColors.current
    val (bg, fg) = coverColors(doc, c)
    Box(
        modifier
            .size(width, height)
            .shadow(3.dp, CoverShape, clip = false)
            .background(bg, CoverShape)
            .drawBehind { drawRect(Color.Black.copy(alpha = 0.07f), size = Size(3.dp.toPx(), size.height)) }
            .padding(start = 9.dp, end = 8.dp, top = 11.dp, bottom = 7.dp),
    ) {
        if (showTitle) {
            Text(
                doc.title,
                color = fg,
                fontFamily = Literata,
                fontWeight = FontWeight.SemiBold,
                fontSize = textSize,
                lineHeight = textSize * 1.25f,
                maxLines = 6,
                overflow = TextOverflow.Ellipsis,
            )
            // The file type as a small chip, gray on a white cover and frosted on a colored one.
            val white = bg == c.pageCover
            Text(
                doc.ext.uppercase(),
                color = if (white) c.muted else fg.copy(alpha = 0.9f),
                fontFamily = ZenKaku,
                fontSize = 8.sp,
                lineHeight = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.4.sp,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .background(if (white) c.track else Color.White.copy(alpha = 0.18f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 5.dp, vertical = 2.dp),
            )
        }
        val selection = LocalDocSelection.current
        if (selection != null && selection.active) {
            // In selection mode every cover shows a circle: empty, or red with a check once picked.
            val picked = doc.relPath in selection
            val dot = (width.value / 4.5f).coerceIn(16f, 22f).dp
            Box(
                Modifier
                    .align(Alignment.TopStart)
                    // Hangs off the cover's top-left corner, clear of the title.
                    .offset(x = (-9).dp - dot / 3, y = (-11).dp - dot / 3)
                    .size(dot)
                    .background(if (picked) app.shiori.ui.theme.Ribbon else Color.White.copy(alpha = 0.85f), CircleShape)
                    .border(1.5.dp, if (picked) app.shiori.ui.theme.Ribbon else c.muted, CircleShape)
                    .semantics { contentDescription = if (picked) "Selected" else "Not selected" },
                contentAlignment = Alignment.Center,
            ) { if (picked) Icon(Ic.Check, Color.White, size = dot * 0.65f, stroke = 3f) }
        }
        if (doc.meta.pinned) {
            // Shiori's red ribbon, the bookmark the app is named after, marks pinned files.
            RibbonMark(Modifier.align(Alignment.TopEnd).offset(x = 2.dp, y = (-11).dp), width = (width.value / 7f).coerceIn(8f, 13f).dp)
        }
        if (doc.isFinished) {
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .size(20.dp)
                    .background(c.ink, CircleShape)
                    .semantics { contentDescription = "Finished" },
                contentAlignment = Alignment.Center,
            ) { Icon(Ic.Check, c.bg, size = 12.dp, stroke = 3f) }
        }
    }
}

/** The red bookmark ribbon: Shiori's mark, with a notch cut into its tail. */
@Composable
fun RibbonMark(modifier: Modifier = Modifier, width: Dp = 12.dp, height: Dp = width * 2.2f) {
    androidx.compose.foundation.Canvas(modifier.size(width, height)) {
        val w = size.width; val h = size.height
        drawPath(
            androidx.compose.ui.graphics.Path().apply {
                moveTo(0f, 0f); lineTo(w, 0f); lineTo(w, h); lineTo(w / 2f, h - w * 0.55f); lineTo(0f, h); close()
            },
            app.shiori.ui.theme.Ribbon,
        )
    }
}

@Composable
fun ProgressLine(fraction: Float, modifier: Modifier = Modifier) {
    val c = LocalColors.current
    Box(modifier.height(2.dp).background(c.progressTrack)) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(fraction.coerceIn(0f, 1f)).background(app.shiori.ui.theme.Ribbon))
    }
}

// ---------- small building blocks ----------

@Composable
fun IconButton(ic: Ic, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, tint: Color = LocalColors.current.ink, size: Dp = 21.dp) {
    Box(
        modifier
            .size(44.dp)
            .clip(CircleShape)
            .clickable(onClickLabel = label, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Icon(ic, tint, size = size) }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, trailing: @Composable () -> Unit = {}) {
    val c = LocalColors.current
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Text(text, color = c.ink, fontFamily = Literata, fontWeight = FontWeight.SemiBold, fontSize = 22.sp)
        trailing()
    }
}

@Composable
fun Segmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val c = LocalColors.current
    Row(modifier.background(c.track, RoundedCornerShape(22.dp)).padding(3.dp)) {
        options.forEachIndexed { i, label ->
            val on = i == selected
            Box(
                Modifier
                    .height(38.dp)
                    .clip(RoundedCornerShape(19.dp))
                    .background(if (on) c.ink else Color.Transparent)
                    .clickable { onSelect(i) }
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, color = if (on) c.bg else c.ink, fontFamily = ZenKaku, fontWeight = FontWeight.Medium, fontSize = 13.sp)
            }
        }
    }
}

@Composable
fun BoxScope.NavPill(onLibrary: Boolean, goLibrary: () -> Unit, goHighlights: () -> Unit, onAdd: (() -> Unit)?) {
    val c = LocalColors.current
    Row(
        Modifier
            .align(Alignment.BottomCenter)
            .navigationBarsPadding()
            .padding(bottom = 22.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.shadow(8.dp, RoundedCornerShape(28.dp)).background(c.pill, RoundedCornerShape(28.dp)).padding(5.dp)) {
            listOf("Library" to onLibrary, "Highlights" to !onLibrary).forEachIndexed { i, (label, on) ->
                Box(
                    Modifier
                        .height(46.dp)
                        .clip(RoundedCornerShape(23.dp))
                        .background(if (on) c.pillSelected else Color.Transparent)
                        .clickable { if (i == 0) goLibrary() else goHighlights() }
                        .padding(horizontal = 22.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(label, color = if (on) c.ink else c.pillInactive, fontFamily = ZenKaku, fontWeight = FontWeight.Medium, fontSize = 15.sp)
                }
            }
        }
        if (onAdd != null) RoundButton(Ic.Plus, "Add files or folders", onAdd)
    }
}

@Composable
fun RoundButton(ic: Ic, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = LocalColors.current
    Box(
        modifier
            .size(56.dp)
            .shadow(8.dp, CircleShape)
            .background(app.shiori.ui.theme.Ribbon, CircleShape)
            .clip(CircleShape)
            .clickable(onClickLabel = label, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Icon(ic, Color.White, size = 22.dp, stroke = 1.8f) }
}

/** A plain list row used in sheets: icon, title and a short line under it. */
@Composable
fun SheetRow(ic: Ic?, title: String, sub: String? = null, color: Color = LocalColors.current.ink, onClick: () -> Unit) {
    val c = LocalColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (ic != null) {
            Box(Modifier.size(44.dp).background(c.track, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                Icon(ic, color, size = 20.dp)
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = color, fontFamily = ZenKaku, fontWeight = FontWeight.Medium, fontSize = 16.sp)
            if (sub != null) Text(sub, color = c.muted, fontFamily = ZenKaku, fontSize = 13.sp)
        }
    }
}

/** A bottom sheet with a scrim, styled to the current colors. */
@Composable
fun Sheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    background: Color = LocalColors.current.sheet,
    handle: Color = LocalColors.current.muted,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(Modifier.fillMaxSize()) {
        AnimatedVisibility(visible, enter = fadeIn(), exit = fadeOut()) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color(0x47140E06))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
            )
        }
        AnimatedVisibility(
            visible,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically { it },
            exit = slideOutVertically { it },
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp)
                    .background(background, RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                    .navigationBarsPadding()
                    .padding(start = 22.dp, end = 22.dp, top = 12.dp, bottom = 22.dp),
            ) {
                Box(Modifier.align(Alignment.CenterHorizontally).size(36.dp, 4.dp).background(handle.copy(alpha = 0.4f), CircleShape))
                Spacer(Modifier.height(14.dp))
                content()
            }
        }
    }
}

// ---------- dialogs ----------

@Composable
fun TextInputDialog(
    title: String,
    initial: String,
    confirm: String,
    onDismiss: () -> Unit,
    validate: (String) -> String?,
    onConfirm: (String) -> Unit,
    label: String = "Name",
    extra: @Composable ColumnScope.() -> Unit = {},
) {
    val c = LocalColors.current
    var value by remember { mutableStateOf(initial) }
    var touched by remember { mutableStateOf(false) }
    val problem = validate(value)
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.sheet,
        titleContentColor = c.ink,
        textContentColor = c.ink,
        title = { Text(title, fontFamily = Literata, fontWeight = FontWeight.SemiBold, fontSize = 21.sp) },
        text = {
            Column {
                OutlinedTextField(
                    value = value,
                    onValueChange = { value = it; touched = true },
                    label = { Text(label) },
                    singleLine = true,
                    isError = touched && problem != null,
                    supportingText = { if (touched && problem != null) Text(problem) },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
                extra()
            }
        },
        confirmButton = {
            TextButton(onClick = { touched = true; if (problem == null) onConfirm(value.trim()) }, enabled = problem == null) {
                Text(confirm, color = if (problem == null) c.ink else c.faint, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = c.muted) } },
    )
}

@Composable
fun ColorChoice(selected: Int, noneLabel: String = "No color", noneFill: Color? = null, onSelect: (Int) -> Unit) {
    val c = LocalColors.current
    Text("Color", color = c.muted, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp, bottom = 4.dp))
    Row {
        (0..Tones.size).forEach { i ->
            val label = if (i == 0) noneLabel else ToneNames[i - 1]
            Box(
                Modifier.size(44.dp).clip(CircleShape).clickable { onSelect(i) }.semantics { contentDescription = label },
                contentAlignment = Alignment.Center,
            ) {
                val ring = if (i == selected) Modifier.border(2.dp, c.ink, CircleShape).padding(4.dp) else Modifier.padding(4.dp)
                Box(ring.size(30.dp)) {
                    if (i == 0) {
                        Box(Modifier.fillMaxSize().background(noneFill ?: Color.Transparent, CircleShape).border(1.5.dp, c.muted, CircleShape))
                    } else {
                        Box(Modifier.fillMaxSize().background(Tones[i - 1], CircleShape))
                    }
                }
            }
        }
    }
}

@Composable
fun ConfirmDialog(title: String, body: String, confirm: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    val c = LocalColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.sheet,
        titleContentColor = c.ink,
        textContentColor = c.muted,
        title = { Text(title, fontFamily = Literata, fontWeight = FontWeight.SemiBold, fontSize = 21.sp) },
        text = { Text(body, fontSize = 15.sp, lineHeight = 22.sp) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirm, color = c.ink, fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = c.muted) } },
    )
}

/** Choose a folder to move a file into. "" means the top of the library. */
@Composable
fun FolderPickerDialog(title: String, folders: List<String>, current: String, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    val c = LocalColors.current
    var picked by remember { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.sheet,
        titleContentColor = c.ink,
        title = { Text(title, fontFamily = Literata, fontWeight = FontWeight.SemiBold, fontSize = 21.sp) },
        text = {
            androidx.compose.foundation.lazy.LazyColumn(Modifier.heightIn(max = 380.dp)) {
                val all = listOf("") + folders
                items(all.size) { i ->
                    val rel = all[i]
                    val depth = if (rel.isEmpty()) 0 else rel.count { it == '/' }
                    val on = rel == picked
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (on) c.track else Color.Transparent)
                            .clickable { picked = rel }
                            .padding(start = (12 + depth * 18).dp, end = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(Ic.Folder, if (on) c.ink else c.muted, size = 18.dp)
                        Text(
                            if (rel.isEmpty()) "Library (no folder)" else rel.substringAfterLast('/'),
                            color = c.ink, fontSize = 15.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onPick(picked) }) { Text("Move here", color = c.ink, fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = c.muted) } },
    )
}

// ---------- toast ----------

@Composable
fun BoxScope.Toast(message: String?, bottom: Dp = 100.dp) {
    val c = LocalColors.current
    AnimatedVisibility(
        message != null,
        modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(start = 24.dp, end = 24.dp, bottom = bottom),
        enter = fadeIn() + slideInVertically { it / 2 },
        exit = fadeOut(),
    ) {
        val last = remember { arrayOf("") }
        if (message != null) last[0] = message
        Text(
            last[0],
            color = c.onPill,
            fontSize = 14.sp,
            modifier = Modifier
                .background(c.pill, RoundedCornerShape(14.dp))
                .padding(horizontal = 16.dp, vertical = 13.dp),
        )
    }
}

// ---------- text helpers ----------

fun relativeTime(millis: Long, now: Long = System.currentTimeMillis()): String {
    if (millis <= 0) return ""
    val diff = now - millis
    val min = diff / 60_000
    val cal = Calendar.getInstance().apply { timeInMillis = now }
    val then = Calendar.getInstance().apply { timeInMillis = millis }
    val sameDay = cal.get(Calendar.YEAR) == then.get(Calendar.YEAR) && cal.get(Calendar.DAY_OF_YEAR) == then.get(Calendar.DAY_OF_YEAR)
    cal.add(Calendar.DAY_OF_YEAR, -1)
    val yesterday = cal.get(Calendar.YEAR) == then.get(Calendar.YEAR) && cal.get(Calendar.DAY_OF_YEAR) == then.get(Calendar.DAY_OF_YEAR)
    return when {
        min < 1 -> "Just now"
        min < 60 -> "$min min ago"
        sameDay -> "${min / 60} h ago"
        yesterday -> "Yesterday"
        else -> shortDate(millis)
    }
}

fun shortDate(millis: Long): String {
    val now = Calendar.getInstance()
    val then = Calendar.getInstance().apply { timeInMillis = millis }
    val pattern = if (now.get(Calendar.YEAR) == then.get(Calendar.YEAR)) "d MMM" else "d MMM yyyy"
    return SimpleDateFormat(pattern, Locale.getDefault()).format(Date(millis))
}

fun fileSize(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> "${bytes / 1024} KB"
    else -> String.format(Locale.getDefault(), "%.1f MB", bytes / (1024.0 * 1024.0))
}

fun plural(n: Int, one: String, many: String = one + "s") = "$n " + if (n == 1) one else many

val ScreenPadding = PaddingValues(horizontal = 20.dp)
