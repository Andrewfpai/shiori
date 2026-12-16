package app.shiori.ui.reader

import android.graphics.Bitmap
import android.os.ParcelFileDescriptor
import androidx.compose.runtime.mutableStateListOf
import app.shiori.data.PageRect
import io.legere.pdfiumandroid.PdfDocument
import io.legere.pdfiumandroid.PdfiumCore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * A PDF opened with pdfium. It renders pages and knows where every character sits, so words can be
 * selected and highlighted. pdfium is not thread-safe, so every call takes the same lock.
 */
class PdfDoc private constructor(private val doc: PdfDocument, val pageCount: Int, firstAspect: Float) {
    private val lock = Mutex()
    private var closed = false
    private val texts = object : LinkedHashMap<Int, PageText>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, PageText>?) = size > 24
    }

    /** Width ÷ height of each page. Filled in the background after opening; unknown pages use the first page's. */
    val aspects = mutableStateListOf<Float>().apply { repeat(pageCount) { add(firstAspect) } }

    val toc: List<Pair<String, Int>> by lazy {
        runCatching {
            buildList {
                fun walk(list: List<PdfDocument.Bookmark>, depth: Int) {
                    for (b in list) {
                        val title = b.title?.trim().orEmpty()
                        val page = b.pageIdx.toInt()
                        if (title.isNotEmpty() && page in 0 until pageCount) add(("    ".repeat(depth) + title) to page)
                        if (depth < 1) walk(b.children, depth + 1)
                    }
                }
                if (!closed) walk(doc.getTableOfContents(), 0)
            }
        }.getOrDefault(emptyList())
    }

    private fun aspectOf(index: Int): Float = doc.openPage(index).use { p ->
        val w = p.getPageWidthPoint().toFloat()
        val h = p.getPageHeightPoint().toFloat()
        if (w > 0 && h > 0) w / h else 0.707f
    }

    /** Measures every page, a few at a time so rendering never waits long. */
    private fun measurePages() {
        CoroutineScope(Dispatchers.IO).launch {
            var i = 1
            while (i < pageCount) {
                val chunk = lock.withLock {
                    if (closed) return@launch
                    (i until min(i + 16, pageCount)).map { it to runCatching { aspectOf(it) }.getOrNull() }
                }
                withContext(Dispatchers.Main) { for ((idx, a) in chunk) if (a != null && abs(aspects[idx] - a) > 0.001f) aspects[idx] = a }
                i += 16
            }
        }
    }

    suspend fun render(index: Int, targetWidth: Int): Bitmap? = lock.withLock {
        withContext(Dispatchers.IO) {
            if (closed || index !in 0 until pageCount) return@withContext null
            runCatching {
                doc.openPage(index).use { page ->
                    val w0 = page.getPageWidthPoint().toFloat().coerceAtLeast(1f)
                    val h0 = page.getPageHeightPoint().toFloat().coerceAtLeast(1f)
                    var w = targetWidth.coerceIn(200, 2400)
                    var h = (w * h0 / w0).toInt()
                    if (h > 4800) { h = 4800; w = (h * w0 / h0).toInt() } // very tall pages: keep the shape, cap the memory
                    w = w.coerceAtLeast(1); h = h.coerceAtLeast(1)
                    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    page.renderPageBitmap(bmp, 0, 0, w, h, renderAnnot = true)
                    bmp
                }
            }.getOrNull()
        }
    }

    /** The page's text and where each character sits. Null when the page has no text, such as a scan. */
    suspend fun text(index: Int): PageText? = lock.withLock {
        texts[index]?.let { return@withLock it }
        val loaded = withContext(Dispatchers.IO) {
            if (closed || index !in 0 until pageCount) null else runCatching { loadText(index) }.getOrNull()
        }
        if (loaded != null) texts[index] = loaded
        loaded
    }

    private fun loadText(index: Int): PageText? = doc.openPage(index).use { page ->
        page.openTextPage().use { tp ->
            val n = tp.textPageCountChars()
            if (n <= 0) return@use null
            val s = (tp.textPageGetText(0, n) ?: return@use null).take(n)
            if (s.isBlank()) return@use null
            // pdfium measures from the page's bottom-left in points, and pages can be rotated or offset.
            // Three mapped points give the whole page-to-screen transform, so each character needs no extra call.
            val ref = 100_000
            val o = page.mapPageCoordsToDevice(0, 0, ref, ref, 0, 0.0, 0.0)
            val px = page.mapPageCoordsToDevice(0, 0, ref, ref, 0, 1000.0, 0.0)
            val py = page.mapPageCoordsToDevice(0, 0, ref, ref, 0, 0.0, 1000.0)
            val ax = (px.x - o.x) / 1000f; val ay = (px.y - o.y) / 1000f
            val bx = (py.x - o.x) / 1000f; val by = (py.y - o.y) / 1000f
            fun dx(x: Float, y: Float) = (o.x + ax * x + bx * y) / ref
            fun dy(x: Float, y: Float) = (o.y + ay * x + by * y) / ref
            val boxes = FloatArray(s.length * 4)
            for (i in s.indices) {
                val b = tp.textPageGetCharBox(i) ?: continue
                if (b.right <= b.left || b.top == b.bottom) continue
                val x1 = dx(b.left, b.top); val y1 = dy(b.left, b.top)
                val x2 = dx(b.right, b.bottom); val y2 = dy(b.right, b.bottom)
                boxes[i * 4] = min(x1, x2)
                boxes[i * 4 + 1] = min(y1, y2)
                boxes[i * 4 + 2] = max(x1, x2)
                boxes[i * 4 + 3] = max(y1, y2)
            }
            PageText(s, boxes)
        }
    }

    fun close() {
        CoroutineScope(Dispatchers.IO).launch {
            lock.withLock {
                if (!closed) {
                    closed = true
                    runCatching { doc.close() }
                }
            }
        }
    }

    companion object {
        private val core by lazy { PdfiumCore() }

        /** Opens a PDF. Throws when it's damaged or locked with a password. Call off the main thread. */
        fun open(file: File): PdfDoc {
            val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            val doc = try {
                core.newDocument(pfd)
            } catch (e: Throwable) {
                runCatching { pfd.close() }
                throw e
            }
            try {
                val n = doc.getPageCount()
                val first = if (n > 0) doc.openPage(0).use { p ->
                    val w = p.getPageWidthPoint().toFloat()
                    val h = p.getPageHeightPoint().toFloat()
                    if (w > 0 && h > 0) w / h else 0.707f
                } else 0.707f
                return PdfDoc(doc, n, first).also { if (n > 1) it.measurePages() }
            } catch (e: Throwable) {
                runCatching { doc.close() }
                throw e
            }
        }
    }
}

/** One page's characters, with each character's box as fractions of the page (left, top, right, bottom). */
class PageText(val text: String, private val boxes: FloatArray) {
    val count: Int get() = text.length

    private fun l(i: Int) = boxes[i * 4]
    private fun t(i: Int) = boxes[i * 4 + 1]
    private fun r(i: Int) = boxes[i * 4 + 2]
    private fun b(i: Int) = boxes[i * 4 + 3]
    private fun hasBox(i: Int) = r(i) > l(i) && b(i) > t(i)

    /**
     * The character at a point on the page (fractions of the page). With [nearest], the closest character
     * anywhere on the page; otherwise only one under or just next to the point.
     */
    fun charAt(x: Float, y: Float, nearest: Boolean = false): Int {
        var best = -1
        var bestD = Float.MAX_VALUE
        for (i in 0 until count) {
            if (!hasBox(i)) continue
            val dx = if (x < l(i)) l(i) - x else if (x > r(i)) x - r(i) else 0f
            val dy = if (y < t(i)) t(i) - y else if (y > b(i)) y - b(i) else 0f
            val d = dx * dx + dy * dy * 4f // being on the right line matters more than being close sideways
            if (d < bestD) { bestD = d; best = i }
        }
        if (best < 0) return -1
        return if (nearest || bestD < 0.0004f) best else -1
    }

    private fun isWordChar(c: Char) = c.isLetterOrDigit() || c == '\'' || c == '’' || c == '-'

    /** The word around a character, as first and last character. */
    fun wordAt(i: Int): IntRange {
        if (i !in 0 until count || !isWordChar(text[i])) return i..i
        var s = i
        var e = i
        while (s > 0 && isWordChar(text[s - 1]) && hasBox(s - 1)) s--
        while (e < count - 1 && isWordChar(text[e + 1]) && hasBox(e + 1)) e++
        while (s > 0 && text[s - 1] in OPENING && hasBox(s - 1)) s--
        while (e < count - 1 && text[e + 1] in CLOSING && hasBox(e + 1)) e++
        return s..e
    }

    /** Boxes covering characters [a]..[b], joined into one per line. */
    fun rects(a: Int, b: Int): List<PageRect> {
        val s = max(0, min(a, b))
        val e = min(count - 1, max(a, b))
        val out = mutableListOf<PageRect>()
        var cl = 0f; var ct = 0f; var cr = 0f; var cb = 0f
        var open = false
        for (i in s..e) {
            if (!hasBox(i)) continue
            val mid = (t(i) + b(i)) / 2
            val sameLine = open && mid > ct && mid < cb && l(i) >= cl - 0.02f
            if (sameLine) {
                cl = min(cl, l(i)); ct = min(ct, t(i)); cr = max(cr, r(i)); cb = max(cb, b(i))
            } else {
                if (open) out += PageRect(cl, ct, cr, cb)
                cl = l(i); ct = t(i); cr = r(i); cb = b(i); open = true
            }
        }
        if (open) out += PageRect(cl, ct, cr, cb)
        // A little room above and below the letters, like a highlighter stroke.
        return out.map {
            val pad = (it.b - it.t) * 0.18f
            PageRect(it.l, (it.t - pad).coerceAtLeast(0f), it.r, (it.b + pad).coerceAtMost(1f))
        }
    }

    /** The words between [a] and [b], with line breaks joined back into sentences. */
    fun textOf(a: Int, b: Int): String {
        val s = max(0, min(a, b))
        val e = min(count - 1, max(a, b))
        if (e < s) return ""
        return text.substring(s, e + 1)
            .replace("\r\n", "\n").replace('\r', '\n')
            .replace(Regex("(\\p{L})-\\n(\\p{Ll})"), "$1$2")
            .replace(Regex("\\s*\\n\\s*"), " ")
            .replace(Regex("[ \\t\\u00A0]+"), " ")
            .trim()
    }
}

/** Punctuation that belongs with the word beside it when selecting: opening quotes before, full stops and closing quotes after. */
internal const val OPENING = "\"“‘(«¿¡"
internal const val CLOSING = ".,;:!?\"”’)»…"
