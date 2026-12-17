package app.shiori.ui.reader

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.shiori.AppSettings
import app.shiori.data.Doc
import app.shiori.data.Highlight
import app.shiori.data.Library
import app.shiori.ui.Nav
import app.shiori.ui.theme.ReaderTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min

@Composable
internal fun PdfReader(doc: Doc, startPage: Int?, t: ReaderTheme, settings: AppSettings, nav: Nav, highlights: List<Highlight>) {
    val path = doc.file.path
    val opened by produceState<Result<PdfDoc>?>(null, path) {
        val result = withContext(Dispatchers.IO + NonCancellable) { runCatching { PdfDoc.open(doc.file) } }
        if (!isActive) { result.getOrNull()?.close(); return@produceState }
        value = result
    }
    val pdf = opened?.getOrNull()
    DisposableEffect(pdf) { onDispose { pdf?.close() } }
    when {
        opened == null -> Box(Modifier.fillMaxSize().background(t.bg))
        pdf == null || pdf.pageCount == 0 ->
            OtherFile(doc, t, nav, "This PDF can't be shown here. It may be locked with a password or damaged.")
        else -> PdfBody(pdf, doc, startPage, t, settings, nav, highlights)
    }
}

/** A request to show a page. A new object each time, so asking for the same page twice still moves. */
private class Jump(val page: Int)

/** Words selected on one page: [start]..[end] are characters, and the anchor is the word the long press began on. */
private class PdfSel(val page: Int, val text: PageText, val start: Int, val end: Int, val anchorStart: Int, val anchorEnd: Int)

private class TextLoad(val text: PageText?)

/** Selection and tapping state shared by every page. */
@Stable
private class PdfTouch(val toggleChrome: () -> Unit, val noText: () -> Unit) {
    var sel by mutableStateOf<PdfSel?>(null)
    var tapped by mutableStateOf<Highlight?>(null)

    /** True while a finger is selecting words, so zoom and page swipes leave the gesture alone. */
    var dragging = false

    fun clear() { sel = null; tapped = null }

    fun begin(page: Int, text: PageText, i: Int) {
        val w = text.wordAt(i)
        tapped = null
        sel = PdfSel(page, text, w.first, w.last, w.first, w.last)
    }

    private fun set(s: PdfSel, start: Int, end: Int, anchorStart: Int = s.anchorStart, anchorEnd: Int = s.anchorEnd) {
        if (start != s.start || end != s.end) sel = PdfSel(s.page, s.text, start, end, anchorStart, anchorEnd)
    }

    /** Moves the free end of a new selection to the point (fractions of the page). */
    fun extend(x: Float, y: Float) {
        val s = sel ?: return
        val i = s.text.charAt(x, y, nearest = true)
        if (i < 0) return
        val w = s.text.wordAt(i)
        if (i >= s.anchorStart) set(s, s.anchorStart, max(w.last, s.anchorEnd)) else set(s, w.first, s.anchorEnd)
    }

    /** Moves one end of the selection: [grip] 1 is the start, 2 the end. */
    fun moveGrip(grip: Int, x: Float, y: Float) {
        val s = sel ?: return
        val i = s.text.charAt(x, y, nearest = true)
        if (i < 0) return
        val w = s.text.wordAt(i)
        if (grip == 1) {
            val ns = min(w.first, s.end); set(s, ns, s.end, ns, s.end)
        } else {
            val ne = max(w.last, s.start); set(s, s.start, ne, s.start, ne)
        }
    }

    fun tap(x: Float, y: Float, onPage: List<Highlight>) {
        when {
            sel != null -> sel = null
            tapped != null -> tapped = null
            else -> {
                val hit = onPage.lastOrNull { h -> h.rects.any { x >= it.l && x <= it.r && y >= it.t && y <= it.b } }
                if (hit != null) tapped = hit else toggleChrome()
            }
        }
    }
}

@Composable
private fun PdfBody(pdf: PdfDoc, doc: Doc, startPage: Int?, t: ReaderTheme, settings: AppSettings, nav: Nav, highlights: List<Highlight>) {
    val rel = doc.relPath
    val count = pdf.pageCount
    // Kept here as well as in the library so the page switches the moment you tap, before the save lands.
    var chosen by remember(rel) { mutableStateOf(doc.meta.layout) }
    // A file you haven't set follows the default layout from Settings.
    val layout = chosen.ifEmpty { settings.defaultLayout }
    val scroll = layout == "scroll"
    val clipboard = LocalClipboardManager.current
    var current by remember { mutableIntStateOf((startPage ?: doc.meta.page).coerceIn(0, count - 1)) }
    var jump by remember { mutableStateOf<Jump?>(null) }
    var chrome by remember { mutableStateOf(true) }
    var noteFor by remember { mutableStateOf<Highlight?>(null) }
    val touch = remember(pdf) {
        PdfTouch(
            toggleChrome = { chrome = !chrome },
            noText = { nav.toast("This page is a picture, so its words can't be selected. Use ⋯ › Save a quote instead.") },
        )
    }
    val filter = remember(t.id) { themeFilter(t) }
    val byPage = remember(highlights) { highlights.filter { it.rects.isNotEmpty() }.groupBy { it.page } }
    val toc by produceState(emptyList<Pair<String, Int>>(), pdf) { value = withContext(Dispatchers.IO) { pdf.toc } }
    val busy = touch.sel != null || touch.tapped != null
    BackHandler(busy) { touch.clear() }

    LaunchedEffect(rel) { Library.recordOpen(rel, count); delay(2500); chrome = false }
    LaunchedEffect(rel) { snapshotFlow { current }.collectLatest { delay(400); Library.setPage(rel, it, count) } }

    ReaderFrame(
        doc, t, settings, nav, highlights,
        position = current,
        bookmarked = current in doc.meta.bookmarks,
        pageLabel = "Page ${current + 1} of $count",
        quietLabel = "${current + 1}",
        chrome = chrome && !busy,
        onToggleChrome = { if (busy) touch.clear() else chrome = !chrome },
        textControls = false,
        layout = layout,
        onLayout = { mode -> chosen = mode; nav.run { Library.setLayout(rel, mode) } },
        goTo = GoTo(count, current) { jump = Jump(it) },
        onJump = { jump = Jump(it) },
        canQuote = true,
        contents = toc,
        content = {
            if (scroll) PdfScroll(pdf, current, jump, { current = it }, touch, byPage, filter, t)
            else PdfBook(pdf, current, jump, { current = it }, touch, byPage, filter, t)
        },
        overlay = {
            val s = touch.sel
            val h = touch.tapped
            if (s != null || h != null) {
                HighlightBar(
                    t, existing = h,
                    onColor = { ci ->
                        if (h != null) {
                            touch.tapped = null
                            nav.run { Library.updateHighlight(h.id, color = ci) }
                        } else if (s != null) {
                            touch.sel = null
                            nav.run {
                                Library.addHighlight(rel, s.page, s.text.textOf(s.start, s.end), ci, rects = s.text.rects(s.start, s.end))
                                nav.toast("Saved to Highlights")
                            }
                        }
                    },
                    onCopy = {
                        if (s != null) { clipboard.setText(AnnotatedString(s.text.textOf(s.start, s.end))); nav.toast("Copied") }
                        touch.sel = null
                    },
                    onNote = { noteFor = h; touch.tapped = null },
                    onRemove = {
                        touch.tapped = null
                        if (h != null) nav.run { Library.deleteHighlight(h.id); nav.toast("Highlight removed") }
                    },
                    onClose = { touch.clear() },
                )
            }
        },
    )
    noteFor?.let { h ->
        NoteDialog(t, h.note, onDismiss = { noteFor = null }) { note ->
            noteFor = null
            nav.run { Library.updateHighlight(h.id, note = note) }
        }
    }
}

/** The largest size with this width ÷ height that fits in the box. */
private fun fit(aspect: Float, w: Float, h: Float): Size =
    if (w / h > aspect) Size(h * aspect, h) else Size(w, w / aspect)

// ---------- book: one page at a time, swipe sideways ----------

@Composable
private fun PdfBook(
    pdf: PdfDoc, start: Int, jump: Jump?, onPage: (Int) -> Unit,
    touch: PdfTouch, byPage: Map<Int, List<Highlight>>, filter: ColorFilter?, t: ReaderTheme,
) {
    val count = pdf.pageCount
    val pager = rememberPagerState(initialPage = start) { count }
    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    val sharp by remember { derivedStateOf { zoom > 1.6f } }
    val report by rememberUpdatedState(onPage)
    LaunchedEffect(pager) {
        snapshotFlow { pager.currentPage }.collect { report(it); zoom = 1f; pan = Offset.Zero; touch.clear() }
    }
    LaunchedEffect(jump) { jump?.let { pager.scrollToPage(it.page.coerceIn(0, count - 1)) } }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val vw = constraints.maxWidth.toFloat()
        val vh = constraints.maxHeight.toFloat()
        val center = Offset(vw / 2, vh / 2)
        fun clamp(o: Offset, s: Float): Offset {
            val ps = fit(pdf.aspects[pager.currentPage], vw, vh)
            val mx = max(0f, (s * ps.width - vw) / 2)
            val my = max(0f, (s * ps.height - vh) / 2)
            return Offset(o.x.coerceIn(-mx, mx), o.y.coerceIn(-my, my))
        }
        HorizontalPager(
            state = pager,
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(vw, vh) {
                    val slop = viewConfiguration.touchSlop
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        var moved = Offset.Zero
                        var panning = false
                        do {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            if (touch.dragging) continue
                            val pressed = event.changes.count { it.pressed }
                            if (pressed >= 2) {
                                val s0 = zoom
                                val s = (s0 * event.calculateZoom()).coerceIn(1f, 4f)
                                val q = event.calculateCentroid() - center
                                zoom = s
                                pan = clamp(q - (q - pan) * (s / s0) + event.calculatePan(), s)
                                event.changes.forEach { it.consume() }
                            } else if (pressed == 1 && zoom > 1.01f) {
                                val d = event.calculatePan()
                                if (!panning) { moved += d; panning = moved.getDistance() > slop }
                                if (panning && d != Offset.Zero) {
                                    pan = clamp(pan + d, zoom)
                                    event.changes.forEach { it.consume() }
                                }
                            }
                        } while (event.changes.any { it.pressed })
                        if (zoom < 1.05f) { zoom = 1f; pan = Offset.Zero }
                    }
                },
            beyondViewportPageCount = 1,
            userScrollEnabled = zoom <= 1.01f,
            key = { it },
        ) { i ->
            val isCurrent = i == pager.currentPage
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                PdfPageView(
                    pdf, i, (vw * if (isCurrent && sharp) 2.6f else 1.5f).toInt(), filter, t, touch, byPage[i].orEmpty(),
                    Modifier
                        .aspectRatio(pdf.aspects[i])
                        .graphicsLayer {
                            if (isCurrent) {
                                scaleX = zoom; scaleY = zoom
                                translationX = pan.x; translationY = pan.y
                            }
                        },
                    onDoubleTap = { p, size ->
                        if (zoom > 1.01f) {
                            zoom = 1f; pan = Offset.Zero
                        } else {
                            val s = 2.2f
                            zoom = s
                            pan = clamp(Offset(size.width / 2f - p.x, size.height / 2f - p.y) * (s - 1), s)
                        }
                    },
                )
            }
        }
    }
}

// ---------- scroll: every page in one long column ----------

/** The page at the top of the screen, counting a page as passed once more than half of it has scrolled away. */
private fun topPage(list: LazyListState, count: Int): Int {
    val first = list.layoutInfo.visibleItemsInfo.firstOrNull() ?: return list.firstVisibleItemIndex.coerceIn(0, count - 1)
    val idx = if (list.firstVisibleItemScrollOffset > first.size / 2) first.index + 1 else first.index
    return idx.coerceIn(0, count - 1)
}

@Composable
private fun PdfScroll(
    pdf: PdfDoc, start: Int, jump: Jump?, onPage: (Int) -> Unit,
    touch: PdfTouch, byPage: Map<Int, List<Highlight>>, filter: ColorFilter?, t: ReaderTheme,
) {
    val count = pdf.pageCount
    val list = rememberLazyListState(initialFirstVisibleItemIndex = start)
    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    val sharp by remember { derivedStateOf { zoom > 1.6f } }
    val report by rememberUpdatedState(onPage)
    LaunchedEffect(list) { snapshotFlow { topPage(list, count) }.distinctUntilChanged().collect { report(it) } }
    LaunchedEffect(jump) { jump?.let { list.scrollToItem(it.page.coerceIn(0, count - 1)) } }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val vw = constraints.maxWidth.toFloat()
        val vh = constraints.maxHeight.toFloat()
        val center = Offset(vw / 2, vh / 2)
        fun clamp(o: Offset, s: Float): Offset {
            val mx = (s - 1) * vw / 2
            val my = (s - 1) * vh / 2
            return Offset(o.x.coerceIn(-mx, mx), o.y.coerceIn(-my, my))
        }
        /** Moves zoomed content by [d]: sideways within the page, up and down through the column. */
        fun move(d: Offset) {
            val used = list.dispatchRawDelta(-d.y / zoom)
            pan = clamp(Offset(pan.x + d.x, pan.y + d.y + used * zoom), zoom)
        }
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(vw, vh) {
                    val slop = viewConfiguration.touchSlop
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        var moved = Offset.Zero
                        var panning = false
                        do {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            if (touch.dragging) continue
                            val pressed = event.changes.count { it.pressed }
                            if (pressed >= 2) {
                                val s0 = zoom
                                val s = (s0 * event.calculateZoom()).coerceIn(1f, 4f)
                                val q = event.calculateCentroid() - center
                                zoom = s
                                pan = clamp(q - (q - pan) * (s / s0), s)
                                move(event.calculatePan())
                                event.changes.forEach { it.consume() }
                            } else if (pressed == 1 && zoom > 1.01f) {
                                val d = event.calculatePan()
                                if (!panning) { moved += d; panning = moved.getDistance() > slop }
                                if (panning && d != Offset.Zero) {
                                    move(d)
                                    event.changes.forEach { it.consume() }
                                }
                            }
                        } while (event.changes.any { it.pressed })
                        if (zoom < 1.05f) { zoom = 1f; pan = Offset.Zero }
                    }
                },
        ) {
            LazyColumn(
                state = list,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = zoom; scaleY = zoom
                        translationX = pan.x; translationY = pan.y
                    },
            ) {
                items(count, key = { it }) { i ->
                    Column {
                        PdfPageView(
                            pdf, i, (vw * if (sharp) 2.4f else 1.4f).toInt(), filter, t, touch, byPage[i].orEmpty(),
                            Modifier.fillMaxWidth().aspectRatio(pdf.aspects[i]),
                            onDoubleTap = { p, _ ->
                                if (zoom > 1.01f) {
                                    zoom = 1f; pan = Offset.Zero
                                } else {
                                    zoom = 2f
                                    pan = clamp(Offset((vw / 2f - p.x) * 1f, 0f), 2f)
                                }
                            },
                        )
                        if (i < count - 1) {
                            Box(Modifier.fillMaxWidth().height(12.dp), contentAlignment = Alignment.Center) {
                                Box(Modifier.fillMaxWidth().height(1.dp).background(t.muted.copy(alpha = 0.22f)))
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---------- one page: picture, highlights, selection ----------

@Composable
private fun PdfPageView(
    pdf: PdfDoc,
    index: Int,
    renderWidth: Int,
    filter: ColorFilter?,
    t: ReaderTheme,
    touch: PdfTouch,
    pageHighlights: List<Highlight>,
    modifier: Modifier,
    onDoubleTap: (Offset, IntSize) -> Unit,
) {
    val bmp by produceState<ImageBitmap?>(null, index, renderWidth) {
        value = pdf.render(index, renderWidth)?.asImageBitmap()
    }
    // Words load a moment after the page, so flicking through pages never waits on them.
    val loaded by produceState<TextLoad?>(null, index) {
        delay(350)
        value = TextLoad(pdf.text(index))
    }
    val textNow by rememberUpdatedState(loaded)
    val highlightsNow by rememberUpdatedState(pageHighlights)
    val doubleTap by rememberUpdatedState(onDoubleTap)
    val sel = touch.sel?.takeIf { it.page == index }
    val selRects = remember(sel) { sel?.let { it.text.rects(it.start, it.end) }.orEmpty() }
    val tapped = touch.tapped?.takeIf { it.page == index }
    val blend = if (t.id == "night") BlendMode.Screen else BlendMode.Multiply

    Box(
        modifier
            .background(if (filter == null) Color.White else t.bg)
            .pointerInput(index) {
                detectTapGestures(
                    onTap = { p -> touch.tap(p.x / size.width, p.y / size.height, highlightsNow) },
                    onDoubleTap = { p -> doubleTap(p, size) },
                )
            }
            .pointerInput(index) { selectGestures(index, touch) { textNow } },
    ) {
        bmp?.let {
            Image(it, "Page ${index + 1}", Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds, colorFilter = filter)
        }
        if (pageHighlights.isNotEmpty() || selRects.isNotEmpty()) {
            Canvas(Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                for (hl in pageHighlights) {
                    val c = t.highlights[hl.color.coerceIn(0, t.highlights.lastIndex)]
                    for (r in hl.rects) drawRect(c, Offset(r.l * w, r.t * h), Size((r.r - r.l) * w, (r.b - r.t) * h), blendMode = blend)
                }
                if (tapped != null) {
                    for (r in tapped.rects) drawRect(t.ink.copy(alpha = 0.6f), Offset(r.l * w, r.b * h), Size((r.r - r.l) * w, 2.dp.toPx()))
                }
                if (selRects.isNotEmpty()) {
                    for (r in selRects) drawRect(t.select, Offset(r.l * w, r.t * h), Size((r.r - r.l) * w, (r.b - r.t) * h), blendMode = blend)
                    val a = selRects.first()
                    val b = selRects.last()
                    selectionGrip(a.l * w, a.t * h, a.b * h, t.ink)
                    selectionGrip(b.r * w, b.t * h, b.b * h, t.ink)
                }
            }
        }
    }
}

internal val GripRadius = 7.dp

/** A selection end: a thin line down the side of the word with a round grip under it. */
internal fun DrawScope.selectionGrip(x: Float, top: Float, bottom: Float, color: Color) {
    val r = GripRadius.toPx()
    drawRect(color, Offset(x - 1.dp.toPx(), top), Size(2.dp.toPx(), bottom - top))
    drawCircle(color, r, Offset(x, bottom + r))
}

/**
 * Press and hold a word to select it, then drag to select more. Once words are selected, dragging either
 * grip moves that end. Positions are worked out as fractions of the page, the same way highlights are stored.
 */
private suspend fun PointerInputScope.selectGestures(index: Int, touch: PdfTouch, text: () -> TextLoad?) {
    val lift = 20.dp.toPx() // aim at the line just above the finger or grip
    val reach = 30.dp.toPx()
    val r = GripRadius.toPx()
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val w = size.width.toFloat()
        val h = size.height.toFloat()
        val s = touch.sel
        if (s != null && s.page == index) {
            val rects = s.text.rects(s.start, s.end)
            if (rects.isNotEmpty()) {
                val a = Offset(rects.first().l * w, rects.first().b * h + r)
                val b = Offset(rects.last().r * w, rects.last().b * h + r)
                val grip = when {
                    (down.position - b).getDistance() < reach -> 2
                    (down.position - a).getDistance() < reach -> 1
                    else -> 0
                }
                if (grip != 0) {
                    down.consume()
                    touch.dragging = true
                    try {
                        drag(down.id) { ch ->
                            ch.consume()
                            touch.moveGrip(grip, ch.position.x / w, (ch.position.y - lift) / h)
                        }
                        currentEvent.changes.forEach { if (it.changedToUp()) it.consume() }
                    } finally {
                        touch.dragging = false
                    }
                    return@awaitEachGesture
                }
            }
        }
        val press = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
        val loaded = text()
        val pt = loaded?.text
        val i = pt?.charAt(press.position.x / w, press.position.y / h) ?: -1
        if (i < 0) {
            if (loaded != null && pt == null) touch.noText()
            waitForUpOrCancellation()?.consume()
            return@awaitEachGesture
        }
        touch.begin(index, pt!!, i)
        touch.dragging = true
        try {
            drag(press.id) { ch ->
                ch.consume()
                touch.extend(ch.position.x / w, (ch.position.y - lift) / h)
            }
            currentEvent.changes.forEach { if (it.changedToUp()) it.consume() }
        } finally {
            touch.dragging = false
        }
    }
}
