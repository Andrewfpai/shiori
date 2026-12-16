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
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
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
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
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
import app.shiori.ui.theme.ZenKaku
import app.shiori.ui.theme.readerTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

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
        DocKind.TEXT -> TextReader(doc, startPage, t, settings, nav, highlights)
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

@Composable
private fun ReaderFrame(
    doc: Doc,
    t: ReaderTheme,
    settings: AppSettings,
    nav: Nav,
    highlights: List<Highlight>,
    page: Int,
    pageLabel: String,
    quietLabel: String,
    chrome: Boolean,
    onToggleChrome: () -> Unit,
    textControls: Boolean,
    onGoTo: ((Int) -> Unit)?,
    pageCount: Int,
    canQuote: Boolean,
    content: @Composable BoxScope.() -> Unit,
    overlay: @Composable BoxScope.() -> Unit = {},
) {
    val context = LocalContext.current
    var sheet by remember { mutableStateOf<String?>(null) }
    var goTo by remember { mutableStateOf(false) }
    var quote by remember { mutableStateOf(false) }
    val bookmarked = page in doc.meta.bookmarks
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
                            .clickable(enabled = onGoTo != null) { goTo = true }
                            .padding(horizontal = 18.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text(pageLabel, color = t.pillFg, fontSize = 14.sp, fontWeight = FontWeight.Medium) }
                    if (pageCount > 0) {
                        RoundPill(t, if (bookmarked) "Remove bookmark" else "Bookmark this page", {
                            nav.run {
                                val added = Library.toggleBookmark(doc.relPath, page)
                                nav.toast(if (added) "Bookmarked" else "Bookmark removed")
                            }
                        }) { Icon(Ic.Bookmark, t.pillFg, size = 17.dp, stroke = 1.8f, filled = bookmarked) }
                    }
                    RoundPill(t, "Page color and text size", { sheet = "type" }) {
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
                modifier = Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.navigationBars).padding(bottom = 18.dp),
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
                    "Pinch or double-tap a page to zoom.",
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
            if (canQuote) ReaderRow(t, "Save a quote from this page") { sheet = null; quote = true }
            if (onGoTo != null) ReaderRow(t, "Go to page") { sheet = null; goTo = true }
            ReaderRow(t, "Open in another app") { sheet = null; openExternally(context, doc, nav.toast) }
            if (doc.meta.bookmarks.isNotEmpty() && onGoTo != null) {
                Text("Bookmarks", color = t.muted, fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp, bottom = 8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(doc.meta.bookmarks.sorted()) { p ->
                        Box(
                            Modifier
                                .height(40.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .border(1.dp, t.muted.copy(alpha = 0.4f), RoundedCornerShape(20.dp))
                                .clickable { sheet = null; onGoTo(p) }
                                .padding(horizontal = 16.dp),
                            contentAlignment = Alignment.Center,
                        ) { Text(if (doc.kind == DocKind.TEXT) "¶ ${p + 1}" else "Page ${p + 1}", color = t.ink, fontSize = 14.sp) }
                    }
                }
            }
        }
    }

    if (goTo && onGoTo != null) {
        GoToDialog(pageCount, page, t, onDismiss = { goTo = false }) { goTo = false; onGoTo(it) }
    }
    if (quote) {
        QuoteDialog(t, onDismiss = { quote = false }) { text, color, note ->
            quote = false
            nav.run { Library.addHighlight(doc.relPath, page, text, color, note); nav.toast("Saved to Highlights, page ${page + 1}") }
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
private fun PillText(text: String, t: ReaderTheme, onClick: () -> Unit) {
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
                Text("Type or paste the words you want to keep. In most PDF apps you can copy text with a long press.", color = t.muted, fontSize = 13.sp, lineHeight = 19.sp)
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

// ---------- PDF ----------

/** Maps white paper to the theme's page color and black ink to the theme's ink. */
private fun themeFilter(t: ReaderTheme): ColorFilter? {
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

@Composable
private fun PdfReader(doc: Doc, startPage: Int?, t: ReaderTheme, settings: AppSettings, nav: Nav, highlights: List<Highlight>) {
    val path = doc.file.path
    val rel = doc.relPath
    val opened = remember(path) { runCatching { PdfDoc(doc.file) } }
    DisposableEffect(path) { onDispose { opened.getOrNull()?.close() } }
    val pdf = opened.getOrNull()
    if (pdf == null || pdf.pageCount == 0) {
        OtherFile(doc, t, nav, "This PDF can't be shown here. It may be locked with a password or damaged.")
        return
    }
    val count = pdf.pageCount
    val pager = rememberPagerState(initialPage = (startPage ?: doc.meta.page).coerceIn(0, count - 1)) { count }
    val scope = rememberCoroutineScope()
    var chrome by remember { mutableStateOf(true) }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val filter = remember(t.id) { themeFilter(t) }

    LaunchedEffect(path) { Library.recordOpen(rel, count); delay(2500); chrome = false }
    LaunchedEffect(pager) {
        snapshotFlow { pager.currentPage }.collectLatest { delay(400); Library.setPage(rel, it, count) }
    }
    LaunchedEffect(pager.currentPage) { scale = 1f; offset = Offset.Zero }

    ReaderFrame(
        doc, t, settings, nav, highlights,
        page = pager.currentPage,
        pageLabel = "Page ${pager.currentPage + 1} of $count",
        quietLabel = "${pager.currentPage + 1}",
        chrome = chrome, onToggleChrome = { chrome = !chrome },
        textControls = false,
        onGoTo = { p -> scope.launch { pager.scrollToPage(p) } },
        pageCount = count,
        canQuote = true,
        content = {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val wPx = constraints.maxWidth.toFloat()
                val hPx = constraints.maxHeight.toFloat()
                fun clamp(o: Offset, s: Float) = Offset(
                    o.x.coerceIn(-(s - 1) * wPx / 2, (s - 1) * wPx / 2),
                    o.y.coerceIn(-(s - 1) * hPx / 2, (s - 1) * hPx / 2),
                )
                HorizontalPager(
                    state = pager,
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(wPx, hPx) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                do {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    val pressed = event.changes.count { it.pressed }
                                    if (pressed >= 2) {
                                        val s = (scale * event.calculateZoom()).coerceIn(1f, 4f)
                                        scale = s
                                        offset = clamp(offset + event.calculatePan(), s)
                                        event.changes.forEach { it.consume() }
                                    } else if (pressed == 1 && scale > 1.01f) {
                                        val pan = event.calculatePan()
                                        if (pan != Offset.Zero) {
                                            offset = clamp(offset + pan, scale)
                                            event.changes.forEach { it.consume() }
                                        }
                                    }
                                } while (event.changes.any { it.pressed })
                                if (scale < 1.05f) { scale = 1f; offset = Offset.Zero }
                            }
                        }
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onTap = { chrome = !chrome },
                                onDoubleTap = { if (scale > 1.01f) { scale = 1f; offset = Offset.Zero } else scale = 2.2f },
                            )
                        },
                    beyondViewportPageCount = 1,
                    userScrollEnabled = scale <= 1.01f,
                    key = { it },
                ) { i ->
                    val current = i == pager.currentPage
                    PdfPage(pdf, i, wPx.toInt(), filter, if (current) scale else 1f, if (current) offset else Offset.Zero)
                }
            }
        },
    )
}

@Composable
private fun PdfPage(pdf: PdfDoc, index: Int, widthPx: Int, filter: ColorFilter?, scale: Float, offset: Offset) {
    val bmp by produceState<ImageBitmap?>(null, index, widthPx) {
        value = pdf.render(index, (widthPx * 1.6f).toInt())?.asImageBitmap()
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        bmp?.let {
            Image(
                it, "Page ${index + 1}",
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = scale; scaleY = scale
                        translationX = offset.x; translationY = offset.y
                    },
                contentScale = ContentScale.Fit,
                colorFilter = filter,
            )
        }
    }
}

// ---------- plain text and Markdown ----------

private data class Para(val text: String, val heading: Boolean)

private fun readParagraphs(file: File): List<Para> {
    val raw = file.inputStream().use { input ->
        val bytes = input.readNBytesCompat(6 * 1024 * 1024)
        String(bytes, Charsets.UTF_8)
    }.replace("\r\n", "\n").replace('\r', '\n').removePrefix("﻿")
    var blocks = raw.split(Regex("\\n\\s*\\n"))
    if (blocks.size <= 2 && raw.count { it == '\n' } > 20) blocks = raw.split('\n')
    return blocks.map { it.trim() }.filter { it.isNotEmpty() }.map { b ->
        if (b.startsWith("#")) Para(b.trimStart('#').trim(), heading = true)
        else Para(b.lines().joinToString(" ") { it.trim() }, heading = false)
    }
}

private fun java.io.InputStream.readNBytesCompat(max: Int): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val buf = ByteArray(64 * 1024)
    var total = 0
    while (total < max) {
        val n = read(buf, 0, minOf(buf.size, max - total))
        if (n < 0) break
        out.write(buf, 0, n); total += n
    }
    return out.toByteArray()
}

@Composable
private fun TextReader(doc: Doc, startPage: Int?, t: ReaderTheme, settings: AppSettings, nav: Nav, highlights: List<Highlight>) {
    val path = doc.file.path
    val rel = doc.relPath
    val paras by produceState<List<Para>?>(null, path) {
        value = withContext(Dispatchers.IO) { runCatching { readParagraphs(doc.file) }.getOrDefault(emptyList()) }
    }
    val list = paras
    if (list == null) {
        Box(Modifier.fillMaxSize().background(t.bg))
        return
    }
    if (list.isEmpty()) {
        OtherFile(doc, t, nav, "This file is empty, or its text can't be read.")
        return
    }
    val count = list.size
    val start = (startPage ?: doc.meta.page).coerceIn(0, count - 1)
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = if (start == 0) 0 else start + 1)
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    var chrome by remember { mutableStateOf(true) }
    var sel by remember { mutableStateOf<Int?>(null) }
    val byPara = remember(highlights) { highlights.associateBy { it.page } }
    val page = (listState.firstVisibleItemIndex - 1).coerceIn(0, count - 1)
    val size = settings.textSize
    BackHandler(sel != null) { sel = null }

    LaunchedEffect(path) { Library.recordOpen(rel, count); delay(2500); chrome = false }
    LaunchedEffect(listState) {
        snapshotFlow { (listState.firstVisibleItemIndex - 1).coerceIn(0, count - 1) }
            .collectLatest { delay(600); Library.setPage(rel, it, count) }
    }

    ReaderFrame(
        doc, t, settings, nav, highlights,
        page = page,
        pageLabel = "${((page + 1) * 100) / count}%",
        quietLabel = "${((page + 1) * 100) / count}%",
        chrome = chrome && sel == null,
        onToggleChrome = { if (sel != null) sel = null else chrome = !chrome },
        textControls = true,
        onGoTo = { p -> scope.launch { listState.scrollToItem(p + 1) } },
        pageCount = count,
        canQuote = false,
        content = {
            val body = TextStyle(
                color = t.ink, fontFamily = Literata, fontSize = size.sp, lineHeight = (size * 1.65f).sp,
                textAlign = TextAlign.Justify, textIndent = TextIndent(firstLine = 1.4.em),
            )
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = 76.dp, bottom = 120.dp),
            ) {
                item {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(doc.folder.ifEmpty { "Library" }, color = t.muted, fontFamily = ZenKaku, fontSize = 13.sp)
                        Text(
                            doc.title, color = t.ink, fontFamily = Literata, fontWeight = FontWeight.SemiBold,
                            fontSize = 22.sp, lineHeight = 29.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp, bottom = 22.dp),
                        )
                    }
                }
                itemsIndexed(list) { i, para ->
                    val h = byPara[i]
                    val bg = when {
                        sel == i -> t.select
                        h != null -> t.highlights[h.color.coerceIn(0, t.highlights.lastIndex)]
                        else -> Color.Transparent
                    }
                    Text(
                        para.text,
                        style = if (para.heading) body.copy(
                            fontWeight = FontWeight.SemiBold, fontSize = (size * 1.2f).sp, lineHeight = (size * 1.6f).sp,
                            textAlign = TextAlign.Start, textIndent = TextIndent.None,
                        ) else body,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp)
                            .padding(top = if (para.heading) 18.dp else 0.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(bg)
                            .pointerInput(i) {
                                detectTapGestures(
                                    onTap = { if (sel != null) sel = null else chrome = !chrome },
                                    onLongPress = { sel = i },
                                )
                            }
                            .padding(horizontal = 4.dp, vertical = 3.dp),
                    )
                }
                item {
                    Text(
                        "End of file",
                        color = t.muted, fontSize = 12.sp, textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(top = 36.dp),
                    )
                }
            }
        },
        overlay = {
            val s = sel
            if (s != null) {
                val existing = byPara[s]
                Row(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(start = 16.dp, end = 16.dp, bottom = 26.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(26.dp))
                        .background(t.pillBg)
                        .padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Highlight", color = t.pillFg, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(end = 2.dp))
                    t.highlights.forEachIndexed { ci, hex ->
                        Box(
                            Modifier.size(38.dp, 44.dp).clickable {
                                sel = null
                                nav.run {
                                    if (existing != null) Library.updateHighlight(existing.id, color = ci)
                                    else Library.addHighlight(rel, s, list[s].text, ci)
                                    nav.toast("Saved to Highlights")
                                }
                            }.semantics { contentDescription = "Highlight " + HighlightNames[ci].lowercase() },
                            contentAlignment = Alignment.Center,
                        ) { Box(Modifier.size(22.dp).background(hex, CircleShape)) }
                    }
                    Spacer(Modifier.weight(1f))
                    if (existing != null) {
                        Text(
                            "Remove", color = t.pillFg, fontSize = 13.sp, fontWeight = FontWeight.Medium,
                            modifier = Modifier.clickable { sel = null; nav.run { Library.deleteHighlight(existing.id) } }.padding(horizontal = 8.dp, vertical = 12.dp),
                        )
                    } else {
                        Text(
                            "Copy", color = t.pillFg, fontSize = 13.sp, fontWeight = FontWeight.Medium,
                            modifier = Modifier.clickable { clipboard.setText(AnnotatedString(list[s].text)); sel = null; nav.toast("Copied") }
                                .padding(horizontal = 8.dp, vertical = 12.dp),
                        )
                    }
                    Box(
                        Modifier.size(44.dp).clip(CircleShape).clickable { sel = null }.semantics { contentDescription = "Cancel selection" },
                        contentAlignment = Alignment.Center,
                    ) { Icon(Ic.Close, t.pillFg, size = 16.dp, stroke = 2f) }
                }
            }
        },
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
        page = 0, pageLabel = doc.ext.uppercase(), quietLabel = "",
        chrome = chrome, onToggleChrome = { chrome = !chrome },
        textControls = false, onGoTo = null, pageCount = 0, canQuote = false,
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
private fun OtherFile(doc: Doc, t: ReaderTheme, nav: Nav, message: String = "Shiori can't show this kind of file yet. Another app on your phone can open it.") {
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
