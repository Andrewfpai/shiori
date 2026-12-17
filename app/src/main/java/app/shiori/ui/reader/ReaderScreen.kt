package app.shiori.ui.reader

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.os.Build
import android.webkit.MimeTypeMap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import app.shiori.AppSettings
import app.shiori.data.Doc
import app.shiori.data.DocKind
import app.shiori.data.Highlight
import app.shiori.data.Library
import app.shiori.data.LibraryState
import app.shiori.ui.Cover
import app.shiori.ui.Ic
import app.shiori.ui.Icon
import app.shiori.ui.Nav
import app.shiori.ui.Screen
import app.shiori.ui.Sheet
import app.shiori.ui.theme.HighlightNames
import app.shiori.ui.theme.Literata
import app.shiori.ui.theme.ReaderTheme
import app.shiori.ui.theme.ReaderThemes
import app.shiori.ui.theme.Ribbon
import app.shiori.ui.theme.readerTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

@Composable
fun ReaderScreen(rel: String, startPage: Int?, state: LibraryState, settings: AppSettings, nav: Nav) {
    val t = readerTheme(settings.readerTheme)
    Immersive()
    val doc = state.doc(rel)
    if (doc == null) {
        Box(Modifier.fillMaxSize().background(t.bg).padding(32.dp), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("This file is no longer in your library.", color = t.ink, fontFamily = Literata, fontSize = 18.sp, textAlign = TextAlign.Center)
                PillText("Back", t, nav.back)
            }
        }
        return
    }
    val highlights = remember(state.highlights, rel) { state.highlights.filter { it.docPath == rel } }
    when (doc.kind) {
        DocKind.PDF -> PdfReader(doc, startPage, t, settings, nav, highlights)
        DocKind.EPUB, DocKind.TEXT -> FlowReader(doc, startPage, t, settings, nav, highlights)
        DocKind.IMAGE -> ImageReader(doc, t, settings, nav, highlights)
        DocKind.OTHER -> OtherFile(doc, t, nav)
    }
}

// ---------- full screen ----------

@Composable
private fun Immersive() {
    val view = LocalView.current
    DisposableEffect(view) {
        val window = view.context.findActivity()?.window
        val ctl = window?.let { WindowCompat.getInsetsController(it, view) }
        ctl?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        ctl?.hide(WindowInsetsCompat.Type.systemBars())
        view.keepScreenOn = true
        onDispose {
            ctl?.show(WindowInsetsCompat.Type.systemBars())
            view.keepScreenOn = false
        }
    }
}

fun Context.findActivity(): Activity? {
    var c: Context = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

/** Hands a file to another app on the phone, such as Word or a photo editor. */
fun openExternally(context: Context, doc: Doc, toast: (String) -> Unit) {
    try {
        val uri = FileProvider.getUriForFile(context, context.packageName + ".files", doc.file)
        val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(doc.ext) ?: "*/*"
        val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(intent, "Open with"))
    } catch (e: ActivityNotFoundException) {
        toast("No app on this phone can open this file")
    } catch (e: Exception) {
        toast("Could not open this file")
    }
}

// ---------- the frame around every reader: chrome, ribbon, sheets ----------

private val RibbonShape = GenericShape { size, _ ->
    moveTo(0f, 0f); lineTo(size.width, 0f); lineTo(size.width, size.height)
    lineTo(size.width / 2f, size.height * 0.8f); lineTo(0f, size.height); close()
}

/** What the Go to page dialog needs: how many pages, which one is showing, and how to go to one. */
internal class GoTo(val count: Int, val current: Int, val go: (Int) -> Unit)

@Composable
internal fun ReaderFrame(
    doc: Doc,
    t: ReaderTheme,
    settings: AppSettings,
    nav: Nav,
    highlights: List<Highlight>,
    /** Where the reader is, as stored for bookmarks and quotes: a PDF page, or a paragraph in text. */
    position: Int,
    bookmarked: Boolean,
    pageLabel: String,
    quietLabel: String,
    chrome: Boolean,
    onToggleChrome: () -> Unit,
    textControls: Boolean,
    /** This file's layout ("book" or "scroll") and how to change it; null hides the choice. */
    layout: String?,
    onLayout: (String) -> Unit,
    goTo: GoTo?,
    /** Jumps to a stored position (a bookmark or a contents entry). Null hides bookmarks. */
    onJump: ((Int) -> Unit)?,
    canQuote: Boolean,
    content: @Composable BoxScope.() -> Unit,
    bookmarkLabel: (Int) -> String = { "Page ${it + 1}" },
    contents: List<Pair<String, Int>> = emptyList(),
    overlay: @Composable BoxScope.() -> Unit = {},
) {
    val context = LocalContext.current
    var sheet by remember { mutableStateOf<String?>(null) }
    var goToOpen by remember { mutableStateOf(false) }
    var quote by remember { mutableStateOf(false) }
    BackHandler(sheet != null) { sheet = null }

    Box(
        Modifier
            .fillMaxSize()
            .background(t.bg)
            .pointerInput(Unit) { detectTapGestures(onTap = { onToggleChrome() }) },
    ) {
        content()

        if (bookmarked) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = 30.dp)
                    .size(16.dp, 46.dp)
                    .background(Ribbon, RibbonShape),
            )
        }

        AnimatedVisibility(chrome, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.displayCutout)
                        .padding(start = 16.dp, end = 16.dp, top = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(t.sheet)
                            .clickable(onClickLabel = "Back to library", onClick = nav.back)
                            .semantics { contentDescription = "Back to library" },
                        contentAlignment = Alignment.Center,
                    ) { Icon(Ic.Back, t.ink, size = 20.dp, stroke = 1.8f) }
                    Text(
                        doc.title,
                        color = t.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f).padding(horizontal = 16.dp),
                    )
                    Spacer(Modifier.width(44.dp))
                }
                Row(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(bottom = 30.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .height(44.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .background(t.pillBg)
                            .clickable(enabled = goTo != null) { goToOpen = true }
                            .padding(horizontal = 18.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text(pageLabel, color = t.pillFg, fontSize = 14.sp, fontWeight = FontWeight.Medium) }
                    if (onJump != null) {
                        RoundPill(t, if (bookmarked) "Remove bookmark" else "Bookmark this page", {
                            nav.run {
                                val added = Library.toggleBookmark(doc.relPath, position)
                                nav.toast(if (added) "Bookmarked" else "Bookmark removed")
                            }
                        }) { Icon(Ic.Bookmark, t.pillFg, size = 17.dp, stroke = 1.8f, filled = bookmarked) }
                    }
                    RoundPill(t, "Page color, layout and text size", { sheet = "type" }) {
                        Text("Aa", color = t.pillFg, fontFamily = Literata, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                    }
                    RoundPill(t, "More options", { sheet = "more" }) { Icon(Ic.Dots, t.pillFg, size = 18.dp) }
                }
            }
        }
        if (!chrome && quietLabel.isNotEmpty()) {
            Text(
                quietLabel,
                color = t.muted, fontSize = 12.sp,
                modifier = Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.navigationBars).padding(bottom = 16.dp),
            )
        }

        overlay()

        Sheet(visible = sheet == "type", onDismiss = { sheet = null }, background = t.sheet, handle = t.muted) {
            Text("Page color", color = t.muted, fontSize = 13.sp, modifier = Modifier.padding(bottom = 10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ReaderThemes.forEach { th ->
                    val on = th.id == t.id
                    Column(
                        Modifier
                            .weight(1f)
                            .height(76.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(th.bg)
                            .border(if (on) 2.dp else 1.dp, if (on) t.ink else Color.Black.copy(alpha = 0.12f), RoundedCornerShape(16.dp))
                            .clickable { settings.updateReaderTheme(th.id) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text("Aa", color = th.ink, fontFamily = Literata, fontWeight = FontWeight.Medium, fontSize = 22.sp)
                        Text(th.label, color = th.ink, fontSize = 12.sp)
                    }
                }
            }
            if (layout != null) {
                Text("Layout for this file", color = t.muted, fontSize = 13.sp, modifier = Modifier.padding(top = 20.dp, bottom = 8.dp))
                Row(
                    Modifier.fillMaxWidth().background(t.bg, RoundedCornerShape(26.dp)).padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    listOf("book" to "Book", "scroll" to "Scroll").forEach { (id, label) ->
                        val on = layout == id
                        Column(
                            Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(22.dp))
                                .background(if (on) t.pillBg else Color.Transparent)
                                .clickable { if (!on) onLayout(id) }
                                .padding(vertical = 9.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(label, color = if (on) t.pillFg else t.ink, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                            Text(
                                if (id == "book") "Swipe to turn pages" else "Scroll top to bottom",
                                color = if (on) t.pillFg.copy(alpha = 0.75f) else t.muted, fontSize = 11.sp,
                            )
                        }
                    }
                }
            }
            if (textControls) {
                Text("Text size", color = t.muted, fontSize = 13.sp, modifier = Modifier.padding(top = 20.dp, bottom = 8.dp))
                Row(
                    Modifier.fillMaxWidth().height(52.dp).background(t.bg, RoundedCornerShape(26.dp)).padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Box(Modifier.size(64.dp, 44.dp).clip(CircleShape).clickable { settings.updateTextSize(settings.textSize - 1) }, contentAlignment = Alignment.Center) {
                        Text("A", color = t.ink, fontFamily = Literata, fontSize = 14.sp)
                    }
                    Text("${settings.textSize} pt", color = t.muted, fontSize = 13.sp)
                    Box(Modifier.size(64.dp, 44.dp).clip(CircleShape).clickable { settings.updateTextSize(settings.textSize + 1) }, contentAlignment = Alignment.Center) {
                        Text("A", color = t.ink, fontFamily = Literata, fontSize = 22.sp)
                    }
                }
            } else {
                Text(
                    "Pinch or double-tap a page to zoom. Press and hold words to highlight them.",
                    color = t.muted, fontSize = 13.sp, modifier = Modifier.padding(top = 16.dp),
                )
            }
        }

        Sheet(visible = sheet == "more", onDismiss = { sheet = null }, background = t.sheet, handle = t.muted) {
            Text(doc.title, color = t.ink, fontFamily = Literata, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, lineHeight = 23.sp)
            val meta = buildList {
                add(doc.folder.ifEmpty { "Library" })
                if (doc.meta.pageCount > 1 && doc.kind == DocKind.PDF) add("${doc.meta.pageCount} pages")
                if (doc.meta.pageCount > 1) add("${(doc.progress * 100).toInt()}% read")
            }
            Text(meta.joinToString(", "), color = t.muted, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp, bottom = 8.dp))
            ReaderRow(t, if (doc.isFinished) "Marked as finished" else "Mark as finished", check = doc.isFinished) {
                sheet = null
                val now = !doc.isFinished
                nav.run { Library.setFinished(doc.relPath, now); nav.toast(if (now) "Marked as finished" else "Moved back to Reading") }
            }
            ReaderRow(t, "Highlights in this file (${highlights.size})", swatch = t.highlights[0]) {
                sheet = null; nav.open(Screen.Highlights)
            }
            if (contents.isNotEmpty() && onJump != null) ReaderRow(t, "Contents") { sheet = "contents" }
            if (canQuote) ReaderRow(t, "Save a quote by typing it") { sheet = null; quote = true }
            if (goTo != null) ReaderRow(t, "Go to page") { sheet = null; goToOpen = true }
            ReaderRow(t, "Open in another app") { sheet = null; openExternally(context, doc, nav.toast) }
            if (doc.meta.bookmarks.isNotEmpty() && onJump != null) {
                Text("Bookmarks", color = t.muted, fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp, bottom = 8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(doc.meta.bookmarks.sorted()) { p ->
                        Box(
                            Modifier
                                .height(40.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .border(1.dp, t.muted.copy(alpha = 0.4f), RoundedCornerShape(20.dp))
                                .clickable { sheet = null; onJump(p) }
                                .padding(horizontal = 16.dp),
                            contentAlignment = Alignment.Center,
                        ) { Text(bookmarkLabel(p), color = t.ink, fontSize = 14.sp) }
                    }
                }
            }
        }

        Sheet(visible = sheet == "contents", onDismiss = { sheet = null }, background = t.sheet, handle = t.muted) {
            Text("Contents", color = t.ink, fontFamily = Literata, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, modifier = Modifier.padding(bottom = 6.dp))
            LazyColumn(Modifier.heightIn(max = 460.dp)) {
                items(contents) { (label, target) ->
                    val indent = label.takeWhile { it == ' ' }.length / 4
                    Text(
                        label.trim(),
                        color = t.ink, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 46.dp)
                            .clickable { sheet = null; onJump?.invoke(target) }
                            .padding(start = (indent * 16).dp, top = 12.dp, bottom = 12.dp),
                    )
                }
            }
        }
    }

    if (goToOpen && goTo != null) {
        GoToDialog(goTo.count, goTo.current, t, onDismiss = { goToOpen = false }) { goToOpen = false; goTo.go(it) }
    }
    if (quote) {
        QuoteDialog(t, onDismiss = { quote = false }) { text, color, note ->
            quote = false
            nav.run { Library.addHighlight(doc.relPath, position, text, color, note); nav.toast("Saved to Highlights, page ${position + 1}") }
        }
    }
}

@Composable
private fun RoundPill(t: ReaderTheme, label: String, onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(t.pillBg)
            .clickable(onClickLabel = label, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Composable
internal fun PillText(text: String, t: ReaderTheme, onClick: () -> Unit) {
    Text(
        text, color = t.pillFg, fontSize = 15.sp, fontWeight = FontWeight.Medium,
        modifier = Modifier.clip(RoundedCornerShape(24.dp)).background(t.pillBg).clickable(onClick = onClick).padding(horizontal = 24.dp, vertical = 13.dp),
    )
}

@Composable
private fun ReaderRow(t: ReaderTheme, label: String, check: Boolean? = null, swatch: Color? = null, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.width(24.dp), contentAlignment = Alignment.Center) {
            when {
                check != null -> Box(
                    Modifier
                        .size(24.dp)
                        .border(1.5.dp, t.ink, CircleShape)
                        .background(if (check) t.ink else Color.Transparent, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { if (check) Icon(Ic.Check, t.bg, size = 13.dp, stroke = 3f) }
                swatch != null -> Box(Modifier.size(24.dp, 14.dp).background(swatch, RoundedCornerShape(3.dp)))
            }
        }
        Text(label, color = t.ink, fontSize = 16.sp)
    }
}

@Composable
private fun GoToDialog(pageCount: Int, current: Int, t: ReaderTheme, onDismiss: () -> Unit, onGo: (Int) -> Unit) {
    var value by remember { mutableStateOf("${current + 1}") }
    val n = value.toIntOrNull()
    val ok = n != null && n in 1..pageCount
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = t.sheet,
        title = { Text("Go to page", color = t.ink, fontFamily = Literata, fontWeight = FontWeight.SemiBold) },
        text = {
            OutlinedTextField(
                value = value, onValueChange = { v -> value = v.filter { it.isDigit() }.take(6) },
                label = { Text("1 to $pageCount") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
        },
        confirmButton = { TextButton(onClick = { if (ok) onGo(n!! - 1) }, enabled = ok) { Text("Go", color = t.ink, fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = t.muted) } },
    )
}

@Composable
private fun QuoteDialog(t: ReaderTheme, onDismiss: () -> Unit, onSave: (String, Int, String) -> Unit) {
    var text by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var color by remember { mutableIntStateOf(0) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = t.sheet,
        title = { Text("Save a quote", color = t.ink, fontFamily = Literata, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "For pages whose words can't be selected, such as scans: type or paste the words you want to keep.",
                    color = t.muted, fontSize = 13.sp, lineHeight = 19.sp,
                )
                OutlinedTextField(value = text, onValueChange = { text = it }, label = { Text("Quote") }, minLines = 3, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Note (optional)") }, modifier = Modifier.fillMaxWidth())
                Row {
                    t.highlights.forEachIndexed { i, hex ->
                        Box(
                            Modifier.size(44.dp).clip(CircleShape).clickable { color = i }.semantics { contentDescription = HighlightNames[i] },
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                Modifier.size(26.dp).background(hex, CircleShape)
                                    .border(if (i == color) 2.dp else 0.dp, if (i == color) t.ink else Color.Transparent, CircleShape),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { if (text.isNotBlank()) onSave(text, color, note) }, enabled = text.isNotBlank()) {
                Text("Save", color = t.ink, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = t.muted) } },
    )
}

@Composable
internal fun NoteDialog(t: ReaderTheme, initial: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var note by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = t.sheet,
        title = { Text(if (initial.isBlank()) "Add a note" else "Edit note", color = t.ink, fontFamily = Literata, fontWeight = FontWeight.SemiBold) },
        text = {
            OutlinedTextField(
                value = note, onValueChange = { note = it }, label = { Text("Note") }, minLines = 3,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = { TextButton(onClick = { onSave(note) }) { Text("Save", color = t.ink, fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = t.muted) } },
    )
}

// ---------- selecting and highlighting, shared by the PDF and text readers ----------

/**
 * The bar shown while words are selected, or when a saved highlight is tapped.
 * For a new selection it offers colors and Copy; for a saved highlight, colors, Note and Remove.
 */
@Composable
internal fun BoxScope.HighlightBar(
    t: ReaderTheme,
    existing: Highlight?,
    onColor: (Int) -> Unit,
    onCopy: () -> Unit,
    onNote: () -> Unit,
    onRemove: () -> Unit,
    onClose: () -> Unit,
) {
    Row(
        Modifier
            .align(Alignment.BottomCenter)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(start = 12.dp, end = 12.dp, bottom = 24.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(t.pillBg)
            .pointerInput(Unit) { detectTapGestures { } }
            .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (existing == null) Text("Highlight", color = t.pillFg, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(end = 2.dp))
        t.highlights.forEachIndexed { ci, hex ->
            Box(
                Modifier.size(38.dp, 44.dp).clickable { onColor(ci) }.semantics { contentDescription = "Highlight " + HighlightNames[ci].lowercase() },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier.size(22.dp).background(hex, CircleShape)
                        .border(if (existing?.color == ci) 2.dp else 0.dp, if (existing?.color == ci) t.pillFg else Color.Transparent, CircleShape),
                )
            }
        }
        Spacer(Modifier.weight(1f))
        if (existing != null) {
            BarText("Note", t, onNote)
            BarText("Remove", t, onRemove)
        } else {
            BarText("Copy", t, onCopy)
        }
        Box(
            Modifier.size(44.dp).clip(CircleShape).clickable(onClick = onClose).semantics { contentDescription = "Close" },
            contentAlignment = Alignment.Center,
        ) { Icon(Ic.Close, t.pillFg, size = 16.dp, stroke = 2f) }
    }
}

@Composable
private fun BarText(label: String, t: ReaderTheme, onClick: () -> Unit) {
    Text(
        label, color = t.pillFg, fontSize = 13.sp, fontWeight = FontWeight.Medium,
        modifier = Modifier.clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 12.dp),
    )
}

/** Maps white paper to the theme's page color and black ink to the theme's ink. */
internal fun themeFilter(t: ReaderTheme): ColorFilter? {
    if (t.id == "paper") return null
    val bg = t.bg; val ink = t.ink
    return ColorFilter.colorMatrix(
        ColorMatrix(
            floatArrayOf(
                bg.red - ink.red, 0f, 0f, 0f, ink.red * 255f,
                0f, bg.green - ink.green, 0f, 0f, ink.green * 255f,
                0f, 0f, bg.blue - ink.blue, 0f, ink.blue * 255f,
                0f, 0f, 0f, 1f, 0f,
            ),
        ),
    )
}

// ---------- images ----------

private fun decodeImage(file: File, maxSide: Int): Bitmap? = try {
    if (Build.VERSION.SDK_INT >= 28) {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
            val largest = maxOf(info.size.width, info.size.height)
            var sample = 1
            while (largest / sample > maxSide) sample *= 2
            decoder.setTargetSampleSize(sample)
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
    } else {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > maxSide) sample *= 2
        BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
    }
} catch (e: Exception) {
    null
}

@Composable
private fun ImageReader(doc: Doc, t: ReaderTheme, settings: AppSettings, nav: Nav, highlights: List<Highlight>) {
    val path = doc.file.path
    val loaded by produceState<Result<ImageBitmap?>?>(null, path) {
        value = withContext(Dispatchers.IO) { runCatching { decodeImage(doc.file, 2560)?.asImageBitmap() } }
    }
    var chrome by remember { mutableStateOf(true) }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val transform = rememberTransformableState { zoom, pan, _ ->
        scale = (scale * zoom).coerceIn(1f, 6f)
        offset = if (scale <= 1.01f) Offset.Zero else offset + pan
    }
    LaunchedEffect(path) { Library.recordOpen(doc.relPath, 0) }
    val result = loaded
    if (result != null && result.getOrNull() == null) {
        OtherFile(doc, t, nav, "This picture can't be shown here.")
        return
    }
    ReaderFrame(
        doc, t, settings, nav, highlights,
        position = 0, bookmarked = false, pageLabel = doc.ext.uppercase(), quietLabel = "",
        chrome = chrome, onToggleChrome = { chrome = !chrome },
        textControls = false, layout = null, onLayout = {}, goTo = null, onJump = null, canQuote = false,
        content = {
            result?.getOrNull()?.let { bmp ->
                Image(
                    bmp, doc.title,
                    Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onTap = { chrome = !chrome },
                                onDoubleTap = { if (scale > 1.01f) { scale = 1f; offset = Offset.Zero } else scale = 2.5f },
                            )
                        }
                        .transformable(transform)
                        .graphicsLayer { scaleX = scale; scaleY = scale; translationX = offset.x; translationY = offset.y },
                    contentScale = ContentScale.Fit,
                )
            }
        },
    )
}

// ---------- anything else ----------

@Composable
internal fun OtherFile(doc: Doc, t: ReaderTheme, nav: Nav, message: String = "Shiori can't show this kind of file yet. Another app on your phone can open it.") {
    val context = LocalContext.current
    LaunchedEffect(doc.relPath) { Library.recordOpen(doc.relPath, 0) }
    Box(Modifier.fillMaxSize().background(t.bg)) {
        Box(
            Modifier
                .windowInsetsPadding(WindowInsets.displayCutout)
                .padding(start = 16.dp, top = 18.dp)
                .size(44.dp)
                .clip(CircleShape)
                .background(t.sheet)
                .clickable(onClickLabel = "Back", onClick = nav.back),
            contentAlignment = Alignment.Center,
        ) { Icon(Ic.Back, t.ink, size = 20.dp, stroke = 1.8f) }
        Column(
            Modifier.align(Alignment.Center).padding(horizontal = 36.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Cover(doc, 104.dp, 140.dp)
            Spacer(Modifier.height(6.dp))
            Text(doc.title, color = t.ink, fontFamily = Literata, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, textAlign = TextAlign.Center)
            Text(message, color = t.muted, fontSize = 14.sp, lineHeight = 21.sp, textAlign = TextAlign.Center)
            Spacer(Modifier.height(4.dp))
            PillText("Open in another app", t) { openExternally(context, doc, nav.toast) }
        }
    }
}
