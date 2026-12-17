package app.shiori.ui.reader

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toSize
import app.shiori.AppSettings
import app.shiori.data.Doc
import app.shiori.data.DocKind
import app.shiori.data.Highlight
import app.shiori.data.Library
import app.shiori.ui.Nav
import app.shiori.ui.theme.Literata
import app.shiori.ui.theme.ReaderTheme
import app.shiori.ui.theme.ZenKaku
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** EPUB books and text files: text that flows to fit the screen, laid out as turning pages or one long scroll. */
@Composable
internal fun FlowReader(doc: Doc, startPage: Int?, t: ReaderTheme, settings: AppSettings, nav: Nav, highlights: List<Highlight>) {
    val path = doc.file.path
    val opened by produceState<Result<FlowBook>?>(null, path) {
        val result = withContext(Dispatchers.IO + NonCancellable) { runCatching { FlowBook.open(doc) } }
        if (!isActive) { result.getOrNull()?.close(); return@produceState }
        value = result
    }
    val book = opened?.getOrNull()
    DisposableEffect(book) { onDispose { book?.close() } }
    val result = opened
    when {
        result == null -> Box(Modifier.fillMaxSize().background(t.bg))
        book == null -> OtherFile(
            doc, t, nav,
            when {
                result.exceptionOrNull() is DrmException -> "This book is locked with DRM, so only the app of the shop that sold it can open it."
                doc.kind == DocKind.EPUB -> "This book can't be opened here. It may be damaged."
                else -> "This file is empty, or its text can't be read."
            },
        )
        book.blocks.isEmpty() -> OtherFile(doc, t, nav, "This file is empty, or its text can't be read.")
        else -> FlowBody(book, doc, startPage, t, settings, nav, highlights)
    }
}

// ---------- type ----------

/** How the text looks at one text size. One object per size, so it can be used as a key. */
internal class FlowStyle(val size: Int) {
    val body = TextStyle(
        // Left-aligned, not justified: on stretched lines Android draws selection shading short of the words.
        fontFamily = Literata, fontSize = size.sp, lineHeight = (size * 1.6f).sp, textAlign = TextAlign.Start,
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
        lineBreak = LineBreak.Paragraph, hyphens = Hyphens.Auto,
    )
    private val indented = body.copy(textIndent = TextIndent(firstLine = (size * 1.4f).sp))
    private val centered = body.copy(textAlign = TextAlign.Center, hyphens = Hyphens.None)
    private val headings = listOf(1.45f, 1.3f, 1.15f).map { k ->
        body.copy(
            fontWeight = FontWeight.SemiBold, fontSize = (size * k).sp, lineHeight = (size * k * 1.3f).sp,
            textAlign = TextAlign.Start, hyphens = Hyphens.None,
        )
    }

    fun of(b: TextBlock): TextStyle = when {
        b.level > 0 -> headings[min(b.level, 3) - 1]
        b.centered -> centered
        b.indent -> indented
        else -> body
    }

    /** Space above a block. */
    fun gapBefore(b: Block): TextUnit = when {
        b is TextBlock && b.level > 0 -> (size * 1.5f).sp
        b is ImageBlock -> (size * 0.8f).sp
        else -> (size * 0.35f).sp
    }
}

private fun TextMeasurer.layout(b: TextBlock, style: FlowStyle, width: Int): TextLayoutResult =
    measure(b.text, style.of(b), constraints = Constraints(maxWidth = width.coerceAtLeast(1)))

@Composable
private fun rememberFlowMeasurer(): TextMeasurer {
    val resolver = LocalFontFamilyResolver.current
    val density = LocalDensity.current
    return remember(resolver, density) { TextMeasurer(resolver, density, LayoutDirection.Ltr, 0) }
}

/** A picture's size on the page: small ones stay small, big ones fill the width, none taller than the page. */
private fun imageSize(b: ImageBlock, w: Float, h: Float, density: Float): Size {
    var dw = if (b.w * density >= w * 0.5f) w else min(w, b.w * density)
    var dh = dw * b.h / b.w
    if (dh > h) { dh = h; dw = dh * b.w / b.h }
    return Size(dw, dh)
}

// ---------- pages ----------

internal sealed class PageItem(val block: Int, val top: Float)

/** Lines [firstLine]..[lastLine] of a paragraph, placed [top] pixels down the page. */
internal class SliceItem(block: Int, top: Float, val firstLine: Int, val lastLine: Int) : PageItem(block, top)

internal class PicItem(block: Int, top: Float, val size: Size) : PageItem(block, top)

internal class FlowPage(val items: List<PageItem>) {
    /** The block this page is remembered by: the first one that begins on it, so reopening lands on this page. */
    val mark: Int = items.firstOrNull { it !is SliceItem || it.firstLine == 0 }?.block ?: items.first().block
    val first: Int get() = items.first().block
    val last: Int get() = items.last().block
}

private fun pageOf(pages: List<FlowPage>, block: Int): Int {
    val i = pages.indexOfFirst { p -> p.items.any { it.block == block && (it !is SliceItem || it.firstLine == 0) } }
    if (i >= 0) return i
    val j = pages.indexOfFirst { it.last >= block }
    return if (j >= 0) j else pages.lastIndex
}

/**
 * Splits the book into pages of [w] by [h] pixels. Paragraphs are measured whole and cut between lines,
 * so a page shows exactly the lines the full paragraph would have.
 */
private suspend fun paginate(book: FlowBook, measurer: TextMeasurer, style: FlowStyle, density: Density, w: Int, h: Float): List<FlowPage> {
    val pages = ArrayList<FlowPage>()
    var items = ArrayList<PageItem>()
    var y = 0f
    fun newPage() {
        if (items.isNotEmpty()) { pages += FlowPage(items); items = ArrayList(); y = 0f }
    }
    val line = with(density) { style.body.lineHeight.toPx() }
    for ((i, b) in book.blocks.withIndex()) {
        if (i % 64 == 0) currentCoroutineContext().ensureActive()
        if (b.chapterStart && i > 0) newPage()
        val gap = with(density) { style.gapBefore(b).toPx() }
        when (b) {
            is ImageBlock -> {
                val s = imageSize(b, w.toFloat(), h, density.density)
                if (items.isNotEmpty() && y + gap + s.height > h) newPage()
                val g = if (items.isEmpty()) 0f else gap
                items += PicItem(i, y + g, s)
                y += g + s.height
            }
            is TextBlock -> {
                val layout = measurer.layout(b, style, w)
                val n = layout.lineCount
                var g = if (items.isEmpty()) 0f else gap
                // A heading low on the page moves on with the text it introduces.
                if (b.level > 0 && items.isNotEmpty() && y + g + layout.size.height + line * 2 > h) { newPage(); g = 0f }
                var first = 0
                while (first < n) {
                    val top = layout.getLineTop(first)
                    val room = h - y - g
                    var last = first - 1
                    while (last + 1 < n && layout.getLineBottom(last + 1) - top <= room) last++
                    // Don't leave a paragraph's first line alone at the bottom of a page.
                    val orphan = first == 0 && last == 0 && n > 1 && items.isNotEmpty()
                    if (last < first || orphan) {
                        if (items.isEmpty()) last = first else { newPage(); g = 0f; continue }
                    }
                    items += SliceItem(i, y + g, first, last)
                    y += g + layout.getLineBottom(last) - top
                    first = last + 1
                    if (first < n) { newPage(); g = 0f }
                }
            }
        }
    }
    newPage()
    return pages
}

/** Layouts of recently opened books, so going back to one doesn't lay it out again. */
private object PageCache {
    private val map = object : LinkedHashMap<String, List<FlowPage>>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<FlowPage>>?) = size > 4
    }

    @Synchronized fun get(key: String): List<FlowPage>? = map[key]

    @Synchronized fun put(key: String, pages: List<FlowPage>) { map[key] = pages }
}

// ---------- selection ----------

private data class FlowPos(val block: Int, val char: Int) : Comparable<FlowPos> {
    override fun compareTo(other: FlowPos): Int = if (block != other.block) block.compareTo(other.block) else char.compareTo(other.char)
}

/** Selected text from [start] up to [end] (not included). The anchor is the word the long press began on. */
private class FlowSel(val start: FlowPos, val end: FlowPos, val anchorStart: FlowPos, val anchorEnd: FlowPos)

private class CoordsHolder { var coords: LayoutCoordinates? = null }

/** Lines [firstLine]..[lastLine] of block [block] as shown on screen. */
private class Piece(val block: Int, val layout: TextLayoutResult, val firstLine: Int, val lastLine: Int, private val holder: CoordsHolder) {
    val coords: LayoutCoordinates? get() = holder.coords?.takeIf { it.isAttached }
    val top = layout.getLineTop(firstLine)
    val bottom = layout.getLineBottom(lastLine)
    val start = layout.getLineStart(firstLine)
    val end = layout.getLineEnd(lastLine)
}

private class FlowJump(val value: Int, val byPage: Boolean)

@Stable
private class FlowTouch(val book: FlowBook) {
    var sel by mutableStateOf<FlowSel?>(null)
    var tapped by mutableStateOf<Highlight?>(null)

    /** Everything below is kept current by the composition and read by gestures. */
    val pieces = HashMap<Long, Piece>()
    var container: LayoutCoordinates? = null
    var highlights: Map<Int, List<Highlight>> = emptyMap()
    var onTapEmpty: (Offset) -> Unit = {}

    fun key(block: Int, firstLine: Int): Long = (block.toLong() shl 32) or firstLine.toLong()

    fun clear() { sel = null; tapped = null }

    private fun pieceAt(p: Offset, nearest: Boolean): Pair<Piece, Offset>? {
        val c = container?.takeIf { it.isAttached } ?: return null
        val view = Rect(Offset.Zero, c.size.toSize())
        var best: Piece? = null
        var bestD = Float.MAX_VALUE
        for (pc in pieces.values) {
            val pcCoords = pc.coords ?: continue
            val r = c.localBoundingBoxOf(pcCoords, clipBounds = false)
            if (!r.overlaps(view)) continue
            val dx = max(0f, max(r.left - p.x, p.x - r.right))
            val dy = max(0f, max(r.top - p.y, p.y - r.bottom))
            val d = dx * dx + dy * dy * 4f
            if (d < bestD) { bestD = d; best = pc }
        }
        val pc = best ?: return null
        if (!nearest && bestD > 0f) return null
        return pc to pc.coords!!.localPositionOf(c, p)
    }

    private fun charAt(p: Offset, nearest: Boolean): Pair<FlowPos, Piece>? {
        val (pc, local) = pieceAt(p, nearest) ?: return null
        val w = pc.coords?.size?.width?.toFloat() ?: return null
        val y = local.y.coerceIn(0f, max(0f, pc.bottom - pc.top - 1f)) + pc.top
        val off = pc.layout.getOffsetForPosition(Offset(local.x.coerceIn(0f, w), y)).coerceIn(pc.start, pc.end)
        return FlowPos(pc.block, off) to pc
    }

    private fun word(pos: FlowPos, pc: Piece): Pair<FlowPos, FlowPos>? {
        val len = pc.layout.layoutInput.text.length
        if (len == 0) return null
        val c = pos.char.coerceIn(0, len - 1)
        val r = pc.layout.getWordBoundary(c)
        var s = r.start
        var e = r.end
        if (e <= s) { s = c; e = c + 1 }
        val text = pc.layout.layoutInput.text.text
        while (s > 0 && text[s - 1] in OPENING) s--
        while (e < len && text[e] in CLOSING) e++
        return FlowPos(pos.block, s) to FlowPos(pos.block, e)
    }

    fun begin(p: Offset): Boolean {
        val (pos, pc) = charAt(p, nearest = false) ?: return false
        val (s, e) = word(pos, pc) ?: return false
        tapped = null
        sel = FlowSel(s, e, s, e)
        return true
    }

    fun extend(p: Offset) {
        val cur = sel ?: return
        val (pos, pc) = charAt(p, nearest = true) ?: return
        val (s, e) = word(pos, pc) ?: return
        val next = if (s >= cur.anchorStart) FlowSel(cur.anchorStart, maxOf(e, cur.anchorEnd), cur.anchorStart, cur.anchorEnd)
        else FlowSel(s, cur.anchorEnd, cur.anchorStart, cur.anchorEnd)
        if (next.start != cur.start || next.end != cur.end) sel = next
    }

    /** Moves one end of the selection: [grip] 1 is the start, 2 the end. */
    fun moveGrip(grip: Int, p: Offset) {
        val cur = sel ?: return
        val (pos, pc) = charAt(p, nearest = true) ?: return
        val (s, e) = word(pos, pc) ?: return
        val next = if (grip == 1) {
            if (s >= cur.end) return
            FlowSel(s, cur.end, s, cur.end)
        } else {
            if (e <= cur.start) return
            FlowSel(cur.start, e, cur.start, e)
        }
        if (next.start != cur.start || next.end != cur.end) sel = next
    }

    /** Which grip, if any, is under the point: 1 for the start, 2 for the end. */
    fun gripAt(p: Offset, reach: Float, radius: Float): Int {
        val s = sel ?: return 0
        val c = container?.takeIf { it.isAttached } ?: return 0
        val b = gripPoint(c, FlowPos(s.end.block, s.end.char - 1), left = false, radius)
        val a = gripPoint(c, s.start, left = true, radius)
        return when {
            b != null && (p - b).getDistance() < reach -> 2
            a != null && (p - a).getDistance() < reach -> 1
            else -> 0
        }
    }

    private fun gripPoint(c: LayoutCoordinates, pos: FlowPos, left: Boolean, r: Float): Offset? {
        val pc = pieces.values.firstOrNull { it.block == pos.block && pos.char >= it.start && pos.char < it.end && it.coords != null } ?: return null
        val box = pc.layout.getBoundingBox(pos.char)
        return c.localPositionOf(pc.coords!!, Offset(if (left) box.left else box.right, box.bottom - pc.top + r))
    }

    fun tap(p: Offset) {
        when {
            sel != null -> sel = null
            tapped != null -> tapped = null
            else -> {
                val pos = charAt(p, nearest = false)?.first
                val hit = pos?.let { at ->
                    highlights[at.block]?.lastOrNull { it.rangeIn(at.block, book.length(at.block))?.contains(at.char) == true }
                }
                if (hit != null) tapped = hit else onTapEmpty(p)
            }
        }
    }

    /** The characters of [block] (of length [len]) that are selected. */
    fun selRange(block: Int, len: Int): IntRange? {
        val s = sel ?: return null
        if (block < s.start.block || block > s.end.block) return null
        val a = if (block == s.start.block) s.start.char else 0
        val b = if (block == s.end.block) s.end.char else len
        return if (b > a) a until b else null
    }

    fun selectedText(): String {
        val s = sel ?: return ""
        return (s.start.block..s.end.block).mapNotNull { b ->
            val tb = book.blocks.getOrNull(b) as? TextBlock ?: return@mapNotNull null
            val r = selRange(b, tb.text.length) ?: return@mapNotNull null
            tb.text.text.substring(r.first, r.last + 1).trim().ifEmpty { null }
        }.joinToString("\n")
    }
}

/**
 * Press and hold a word to select it, then drag to select more; drag a grip to move that end. Moves are
 * taken before the page or list sees them, so selecting never scrolls or turns the page.
 */
private suspend fun PointerInputScope.flowSelectGestures(touch: FlowTouch) {
    val lift = 18.dp.toPx()
    val reach = 30.dp.toPx()
    val radius = GripRadius.toPx()
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val grip = touch.gripAt(down.position, reach, radius)
        val id: PointerId
        val move: (Offset) -> Unit
        if (grip != 0) {
            id = down.id
            move = { p -> touch.moveGrip(grip, p - Offset(0f, lift)) }
        } else {
            val press = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
            if (!touch.begin(press.position)) {
                waitForUpOrCancellation()?.consume()
                return@awaitEachGesture
            }
            id = press.id
            move = { p -> touch.extend(p - Offset(0f, lift)) }
        }
        while (true) {
            val ev = awaitPointerEvent(PointerEventPass.Initial)
            val ch = ev.changes.firstOrNull { it.id == id } ?: break
            if (!ch.pressed) { ch.consume(); break }
            if (ch.positionChange() != Offset.Zero) move(ch.position)
            ch.consume()
        }
    }
}

// ---------- drawing ----------

/** Some lines of a paragraph, with highlights and the selection painted behind the words. */
@Composable
private fun TextPiece(
    touch: FlowTouch,
    block: Int,
    layout: TextLayoutResult,
    firstLine: Int,
    lastLine: Int,
    marks: List<Pair<IntRange, Color>>,
    t: ReaderTheme,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val holder = remember { CoordsHolder() }
    val piece = remember(layout, firstLine, lastLine) { Piece(block, layout, firstLine, lastLine, holder) }
    val key = touch.key(block, firstLine)
    DisposableEffect(piece) {
        touch.pieces[key] = piece
        onDispose { if (touch.pieces[key] === piece) touch.pieces.remove(key) }
    }
    val len = layout.layoutInput.text.length
    Box(
        modifier
            .fillMaxWidth()
            .height(with(density) { (piece.bottom - piece.top).toDp() })
            .onGloballyPositioned { holder.coords = it }
            .drawBehind {
                val sel = touch.sel
                val tapped = touch.tapped?.rangeIn(block, len)
                fun paint(r: IntRange, c: Color) {
                    val a = max(r.first, piece.start)
                    val b = min(r.last + 1, piece.end)
                    if (b > a) drawPath(layout.getPathForRange(a, b), c)
                }
                translate(top = -piece.top) {
                    clipRect(left = -size.width, top = piece.top, right = size.width * 2, bottom = piece.bottom) {
                        for ((r, c) in marks) paint(r, c)
                        tapped?.let { paint(it, t.ink.copy(alpha = 0.14f)) }
                        touch.selRange(block, len)?.let { paint(it, t.select) }
                        drawText(layout, color = t.ink)
                    }
                    if (sel != null) {
                        if (sel.start.block == block && sel.start.char >= piece.start && sel.start.char < piece.end) {
                            val box = layout.getBoundingBox(sel.start.char)
                            selectionGrip(box.left, box.top, box.bottom, t.ink)
                        }
                        val ec = sel.end.char - 1
                        if (sel.end.block == block && ec >= piece.start && ec < piece.end) {
                            val box = layout.getBoundingBox(ec)
                            selectionGrip(box.right, box.top, box.bottom, t.ink)
                        }
                    }
                }
            },
    )
}

@Composable
private fun PicView(book: FlowBook, b: ImageBlock, widthPx: Int, modifier: Modifier) {
    val bmp by produceState<ImageBitmap?>(null, b.entry, widthPx) {
        value = withContext(Dispatchers.IO) { book.image(b.entry, widthPx)?.asImageBitmap() }
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        bmp?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
    }
}

private fun marksFor(highlights: List<Highlight>?, block: Int, len: Int, t: ReaderTheme): List<Pair<IntRange, Color>> =
    highlights.orEmpty().mapNotNull { h -> h.rangeIn(block, len)?.let { it to t.highlights[h.color.coerceIn(0, t.highlights.lastIndex)] } }

// ---------- the reader ----------

@Composable
private fun FlowBody(book: FlowBook, doc: Doc, startPage: Int?, t: ReaderTheme, settings: AppSettings, nav: Nav, highlights: List<Highlight>) {
    val rel = doc.relPath
    val count = book.blocks.size
    // Kept here as well as in the library so the page switches the moment you tap, before the save lands.
    var chosen by remember(rel) { mutableStateOf(doc.meta.layout) }
    // A file you haven't set follows the default layout from Settings.
    val layout = chosen.ifEmpty { settings.defaultLayout }
    val scroll = layout == "scroll"
    val style = remember(settings.textSize) { FlowStyle(settings.textSize) }
    val clipboard = LocalClipboardManager.current
    var pos by remember { mutableIntStateOf((startPage ?: doc.meta.page).coerceIn(0, count - 1)) }
    var pageNo by remember { mutableIntStateOf(-1) }
    var pages by remember { mutableStateOf<List<FlowPage>?>(null) }
    var jump by remember { mutableStateOf<FlowJump?>(null) }
    var chrome by remember { mutableStateOf(true) }
    var noteFor by remember { mutableStateOf<Highlight?>(null) }
    val touch = remember(book) { FlowTouch(book) }
    val byBlock = remember(highlights) {
        val m = HashMap<Int, MutableList<Highlight>>()
        for (h in highlights) for (b in h.page..h.lastPara) m.getOrPut(b) { mutableListOf() } += h
        m
    }
    touch.highlights = byBlock
    val busy = touch.sel != null || touch.tapped != null
    BackHandler(busy) { touch.clear() }

    LaunchedEffect(rel) { Library.recordOpen(rel, count); delay(2500); chrome = false }
    LaunchedEffect(rel) { snapshotFlow { pos }.collectLatest { delay(600); Library.setPage(rel, it, count) } }

    val ps = pages
    val inBook = !scroll && ps != null && pageNo in ps.indices
    val range = if (inBook) ps!![pageNo].let { it.first..it.last } else pos..pos
    val markHere = doc.meta.bookmarks.filter { it in range }.minOrNull()
    val percent = ((pos + 1) * 100) / count
    val toggle = { chrome = !chrome }

    ReaderFrame(
        doc, t, settings, nav, highlights,
        position = markHere ?: pos,
        bookmarked = markHere != null,
        pageLabel = if (inBook) "Page ${pageNo + 1} of ${ps!!.size}" else "$percent%",
        quietLabel = if (inBook) "${pageNo + 1}" else "$percent%",
        chrome = chrome && !busy,
        onToggleChrome = { if (busy) touch.clear() else toggle() },
        textControls = true,
        layout = layout,
        onLayout = { mode -> chosen = mode; nav.run { Library.setLayout(rel, mode) } },
        goTo = if (inBook) GoTo(ps!!.size, pageNo) { jump = FlowJump(it, byPage = true) } else null,
        onJump = { jump = FlowJump(it, byPage = false) },
        canQuote = false,
        bookmarkLabel = { b -> if (!scroll && ps != null) "Page ${pageOf(ps, b) + 1}" else "${((b + 1) * 100) / count}%" },
        contents = book.toc,
        content = {
            Box(
                Modifier
                    .fillMaxSize()
                    .onGloballyPositioned { touch.container = it }
                    .pointerInput(touch) { detectTapGestures(onTap = { touch.tap(it) }) }
                    .pointerInput(touch) { flowSelectGestures(touch) },
            ) {
                if (scroll) {
                    SideEffect { touch.onTapEmpty = { toggle() } }
                    FlowScroll(book, doc, style, pos, jump, { pos = it }, touch, byBlock, t)
                } else {
                    FlowPages(
                        book, doc, style, pos, jump, touch, byBlock, t, toggle,
                        onPages = { pages = it; if (it == null) pageNo = -1 },
                        onPage = { i, mark -> pageNo = i; if (mark != null) pos = mark },
                    )
                }
            }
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
                            val text = touch.selectedText()
                            touch.sel = null
                            if (text.isNotBlank()) nav.run {
                                Library.addHighlight(rel, s.start.block, text, ci, startChar = s.start.char, endPara = s.end.block, endChar = s.end.char)
                                nav.toast("Saved to Highlights")
                            }
                        }
                    },
                    onCopy = {
                        val text = touch.selectedText()
                        if (text.isNotBlank()) { clipboard.setText(AnnotatedString(text)); nav.toast("Copied") }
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

// ---------- scroll ----------

@Composable
private fun FlowScroll(
    book: FlowBook, doc: Doc, style: FlowStyle, start: Int, jump: FlowJump?, onPos: (Int) -> Unit,
    touch: FlowTouch, byBlock: Map<Int, List<Highlight>>, t: ReaderTheme,
) {
    val count = book.blocks.size
    val header = if (doc.kind == DocKind.TEXT) 1 else 0
    val list = rememberLazyListState(initialFirstVisibleItemIndex = if (start == 0) 0 else start + header)
    val report by rememberUpdatedState(onPos)
    LaunchedEffect(list) {
        snapshotFlow { (list.firstVisibleItemIndex - header).coerceIn(0, count - 1) }.distinctUntilChanged().collect { report(it) }
    }
    LaunchedEffect(jump) { jump?.let { if (!it.byPage) list.scrollToItem(it.value.coerceIn(0, count - 1) + header) } }
    val measurer = rememberFlowMeasurer()
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val pad = 26.dp
        val wPx = with(density) { (maxWidth - pad * 2).roundToPx() }
        val hPx = with(density) { maxHeight.toPx() }
        LazyColumn(
            state = list,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = pad, end = pad, top = 72.dp, bottom = 120.dp),
        ) {
            if (header == 1) {
                item(key = "header") {
                    Column(Modifier.fillMaxWidth().padding(bottom = 22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(doc.folder.ifEmpty { "Library" }, color = t.muted, fontFamily = ZenKaku, fontSize = 13.sp)
                        Text(
                            doc.title, color = t.ink, fontFamily = Literata, fontWeight = FontWeight.SemiBold,
                            fontSize = 22.sp, lineHeight = 29.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                }
            }
            items(count, key = { it }) { i ->
                val b = book.blocks[i]
                val gap = if (i == 0) 0.dp else with(density) { style.gapBefore(b).toDp() } + if (b.chapterStart) 48.dp else 0.dp
                when (b) {
                    is TextBlock -> {
                        val layout = remember(b, wPx, style) { measurer.layout(b, style, wPx) }
                        TextPiece(
                            touch, i, layout, 0, layout.lineCount - 1,
                            marksFor(byBlock[i], i, b.text.length, t), t, Modifier.padding(top = gap),
                        )
                    }
                    is ImageBlock -> {
                        val s = imageSize(b, wPx.toFloat(), hPx * 0.8f, density.density)
                        PicView(
                            book, b, s.width.roundToInt(),
                            Modifier.padding(top = gap).fillMaxWidth().height(with(density) { s.height.toDp() }),
                        )
                    }
                }
            }
            item(key = "end") {
                Text(
                    if (doc.kind == DocKind.EPUB) "End of book" else "End of file",
                    color = t.muted, fontSize = 12.sp, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 36.dp),
                )
            }
        }
    }
}

// ---------- book ----------

@Composable
private fun FlowPages(
    book: FlowBook, doc: Doc, style: FlowStyle, start: Int, jump: FlowJump?,
    touch: FlowTouch, byBlock: Map<Int, List<Highlight>>, t: ReaderTheme, toggleChrome: () -> Unit,
    onPages: (List<FlowPage>?) -> Unit,
    /** The page now showing, and the block to remember it by; null when the page was only laid out again. */
    onPage: (Int, Int?) -> Unit,
) {
    val density = LocalDensity.current
    val resolver = LocalFontFamilyResolver.current
    val measurer = rememberFlowMeasurer()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val padH = 26.dp
        val padTop = 56.dp
        val padBottom = 52.dp
        val wPx = with(density) { (maxWidth - padH * 2).roundToPx() }
        val hPx = with(density) { (maxHeight - padTop - padBottom).toPx() }
        val pages by produceState<List<FlowPage>?>(null, book, wPx, hPx, style) {
            value = null
            val key = "${doc.file.path}|${doc.modified}|$wPx|${hPx.roundToInt()}|${style.size}|${density.density}|${density.fontScale}"
            value = PageCache.get(key) ?: withContext(Dispatchers.Default) {
                paginate(book, TextMeasurer(resolver, density, LayoutDirection.Ltr, 0), style, density, wPx, hPx)
            }.also { PageCache.put(key, it) }
        }
        val ps = pages
        val reportPages by rememberUpdatedState(onPages)
        LaunchedEffect(ps) { reportPages(ps) }
        if (ps.isNullOrEmpty()) {
            Text("Laying out pages…", color = t.muted, fontSize = 13.sp, modifier = Modifier.align(Alignment.Center))
            return@BoxWithConstraints
        }
        key(ps) {
            val pager = rememberPagerState(initialPage = remember { pageOf(ps, start) }) { ps.size }
            val scope = rememberCoroutineScope()
            val layouts = remember { android.util.LruCache<Int, TextLayoutResult>(80) }
            val report by rememberUpdatedState(onPage)
            LaunchedEffect(pager) {
                // The first page shown after laying out keeps the reading position as it was, so changing
                // the text size again and again never drifts backwards through the book.
                var first = true
                snapshotFlow { pager.currentPage }.collect {
                    report(it, if (first) null else ps[it].mark)
                    first = false
                    touch.clear()
                }
            }
            LaunchedEffect(jump) {
                jump?.let { j -> pager.scrollToPage((if (j.byPage) j.value else pageOf(ps, j.value)).coerceIn(0, ps.lastIndex)) }
            }
            val widthPx = with(density) { maxWidth.toPx() }
            SideEffect {
                // Tap the edges to turn the page, like a printed book; tap the middle for the controls.
                touch.onTapEmpty = { p ->
                    when {
                        p.x < widthPx * 0.22f -> scope.launch { pager.animateScrollToPage(max(0, pager.currentPage - 1)) }
                        p.x > widthPx * 0.78f -> scope.launch { pager.animateScrollToPage(min(ps.lastIndex, pager.currentPage + 1)) }
                        else -> toggleChrome()
                    }
                }
            }
            HorizontalPager(state = pager, modifier = Modifier.fillMaxSize(), beyondViewportPageCount = 1, key = { it }) { pi ->
                Box(Modifier.fillMaxSize().padding(start = padH, end = padH, top = padTop, bottom = padBottom)) {
                    for (item in ps[pi].items) {
                        val b = book.blocks[item.block]
                        when {
                            item is SliceItem && b is TextBlock -> {
                                val layout = layouts.get(item.block) ?: measurer.layout(b, style, wPx).also { layouts.put(item.block, it) }
                                val last = min(item.lastLine, layout.lineCount - 1)
                                TextPiece(
                                    touch, item.block, layout, min(item.firstLine, last), last,
                                    marksFor(byBlock[item.block], item.block, b.text.length, t), t,
                                    Modifier.offset { IntOffset(0, item.top.roundToInt()) },
                                )
                            }
                            item is PicItem && b is ImageBlock -> {
                                PicView(
                                    book, b, item.size.width.roundToInt(),
                                    Modifier
                                        .offset { IntOffset(((wPx - item.size.width) / 2).roundToInt(), item.top.roundToInt()) }
                                        .size(with(density) { item.size.width.toDp() }, with(density) { item.size.height.toDp() }),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
