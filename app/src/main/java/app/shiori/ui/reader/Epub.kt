package app.shiori.ui.reader

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import app.shiori.data.Doc
import app.shiori.data.DocKind
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode
import org.jsoup.parser.Parser
import java.io.File
import java.net.URLDecoder
import java.util.zip.ZipFile

/** One piece of a reflowing book: a paragraph or heading, or a picture. */
internal sealed interface Block {
    /** True for the first block of a chapter, which starts a new page in book layout. */
    val chapterStart: Boolean
}

/**
 * A paragraph. [level] is 0 for body text and 1 to 6 for headings. Highlights count characters in [text],
 * so the way a book is read into blocks must never change for books people have already highlighted.
 */
internal class TextBlock(
    val text: AnnotatedString,
    val level: Int,
    override val chapterStart: Boolean,
    val indent: Boolean,
    val centered: Boolean = false,
) : Block

/** A picture stored inside the EPUB at [entry], [w] by [h] pixels. */
internal class ImageBlock(val entry: String, val w: Int, val h: Int, override val chapterStart: Boolean) : Block

/** A book or text file read into blocks, with its contents list (title to block index). */
internal class FlowBook(
    val blocks: List<Block>,
    val toc: List<Pair<String, Int>>,
    private val zip: ZipFile?,
) {
    fun length(i: Int): Int = (blocks.getOrNull(i) as? TextBlock)?.text?.length ?: 0

    /** Decodes a picture from the book, scaled down to about [targetWidth] pixels wide. */
    fun image(entry: String, targetWidth: Int): Bitmap? = runCatching {
        val z = zip ?: return null
        val e = z.getEntry(entry) ?: return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        z.getInputStream(e).use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= targetWidth.coerceAtLeast(1)) sample *= 2
        z.getInputStream(e).use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
    }.getOrNull()

    fun close() {
        runCatching { zip?.close() }
    }

    companion object {
        /** Reads an EPUB, or a plain text or Markdown file. Call off the main thread. */
        fun open(doc: Doc): FlowBook =
            if (doc.kind == DocKind.EPUB) Epub(doc.file).read() else FlowBook(readTextBlocks(doc.file), emptyList(), null)
    }
}

class DrmException : Exception("This book is protected with DRM")

// ---------- plain text and Markdown ----------

/** Paragraphs are split exactly as Shiori 0.1 did, so highlights saved then still point at the same words. */
internal fun readTextBlocks(file: File): List<Block> {
    val raw = file.inputStream().use { input -> String(input.readUpTo(6 * 1024 * 1024), Charsets.UTF_8) }
        .replace("\r\n", "\n").replace('\r', '\n').removePrefix("﻿")
    var parts = raw.split(Regex("\\n\\s*\\n"))
    if (parts.size <= 2 && raw.count { it == '\n' } > 20) parts = raw.split('\n')
    var afterHeading = true
    return parts.map { it.trim() }.filter { it.isNotEmpty() }.map { b ->
        if (b.startsWith("#")) {
            val level = b.takeWhile { it == '#' }.length.coerceIn(1, 6)
            afterHeading = true
            TextBlock(AnnotatedString(b.trimStart('#').trim()), level, chapterStart = false, indent = false)
        } else {
            val block = TextBlock(AnnotatedString(b.lines().joinToString(" ") { it.trim() }), 0, chapterStart = false, indent = !afterHeading)
            afterHeading = false
            block
        }
    }
}

private fun java.io.InputStream.readUpTo(max: Int): ByteArray {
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

// ---------- EPUB ----------

private class Epub(private val file: File) {
    private val zip = ZipFile(file)
    private val blocks = mutableListOf<Block>()
    /** "path#id" and "path" to the block where that place begins. */
    private val anchors = HashMap<String, Int>()

    fun read(): FlowBook {
        try {
            checkDrm()
            val opfPath = rootFile() ?: error("No package file")
            val opf = Jsoup.parse(text(opfPath) ?: error("Missing package file"), "", Parser.xmlParser())
            val base = opfPath.substringBeforeLast('/', "")
            class Item(val href: String, val type: String, val props: String)
            val items = HashMap<String, Item>()
            for (e in opf.allElements) {
                if (e.localName() != "item") continue
                val href = e.attr("href")
                if (href.isEmpty()) continue
                items[e.attr("id")] = Item(resolve(base, href), e.attr("media-type"), e.attr("properties"))
            }
            val spine = opf.allElements.firstOrNull { it.localName() == "spine" }
            val navItem = items.values.firstOrNull { it.props.split(' ').contains("nav") }
            val order = spine?.children()?.filter { it.localName() == "itemref" && it.attr("linear") != "no" }
                ?.mapNotNull { items[it.attr("idref")] }
                .orEmpty()
            for (item in order) {
                if (item === navItem) continue
                if (!item.type.contains("html") && !item.href.endsWith("html", true) && !item.href.endsWith(".htm", true)) continue
                readChapter(item.href)
            }
            var toc = navItem?.let { runCatching { navToc(it.href) }.getOrNull() }.orEmpty()
            if (toc.isEmpty()) {
                val ncx = spine?.attr("toc")?.let { items[it] } ?: items.values.firstOrNull { it.type == "application/x-dtbncx+xml" }
                toc = ncx?.let { runCatching { ncxToc(it.href) }.getOrNull() }.orEmpty()
            }
            if (toc.isEmpty()) {
                toc = blocks.mapIndexedNotNull { i, b -> if (b is TextBlock && b.level in 1..2) b.text.text.take(80) to i else null }
            }
            return FlowBook(blocks.toList(), toc.distinctBy { it.second }.take(400), zip)
        } catch (e: Throwable) {
            runCatching { zip.close() }
            throw e
        }
    }

    private fun Element.localName(): String = tagName().substringAfter(':').lowercase()

    private fun text(path: String): String? = zip.getEntry(path)?.let { e -> zip.getInputStream(e).use { String(it.readBytes(), Charsets.UTF_8) } }

    private fun rootFile(): String? {
        val container = text("META-INF/container.xml") ?: return null
        val doc = Jsoup.parse(container, "", Parser.xmlParser())
        return doc.allElements.firstOrNull { it.localName() == "rootfile" }?.attr("full-path")?.takeIf { it.isNotEmpty() }
    }

    /** Books whose chapters are encrypted can't be read. Fonts are often scrambled, which is harmless. */
    private fun checkDrm() {
        val enc = text("META-INF/encryption.xml") ?: return
        val doc = Jsoup.parse(enc, "", Parser.xmlParser())
        val locked = doc.allElements.filter { it.localName() == "cipherreference" }.any {
            val uri = it.attr("URI").lowercase()
            uri.endsWith("html") || uri.endsWith(".htm")
        }
        if (locked) throw DrmException()
    }

    /** Joins a link to the folder of the file it appears in, as a path inside the zip. */
    private fun resolve(baseDir: String, href: String): String {
        val clean = runCatching { URLDecoder.decode(href.replace("+", "%2B"), "UTF-8") }.getOrDefault(href)
        if (clean.startsWith("/")) return normalize(clean.removePrefix("/"))
        return normalize(if (baseDir.isEmpty()) clean else "$baseDir/$clean")
    }

    private fun normalize(path: String): String {
        val frag = path.substringAfter('#', "")
        val parts = ArrayDeque<String>()
        for (p in path.substringBefore('#').split('/')) {
            when (p) {
                "", "." -> {}
                ".." -> if (parts.isNotEmpty()) parts.removeLast()
                else -> parts.addLast(p)
            }
        }
        val joined = parts.joinToString("/")
        return if (frag.isEmpty()) joined else "$joined#$frag"
    }

    // ----- chapters into blocks -----

    private class Run(val text: String, val italic: Boolean, val bold: Boolean, val hard: Boolean = false)

    private var path = ""
    private var dir = ""
    private val runs = mutableListOf<Run>()
    private var level = 0
    private var centered = false
    private var chapterStart = true
    private var afterBreak = true

    private fun readChapter(href: String) {
        val html = text(href) ?: return
        path = href
        dir = href.substringBeforeLast('/', "")
        chapterStart = true
        afterBreak = true
        anchors.putIfAbsent(href, blocks.size)
        val doc = Jsoup.parse(html)
        walk(doc.body(), italic = false, bold = false)
        flush()
    }

    private fun walk(node: Node, italic: Boolean, bold: Boolean) {
        for (child in node.childNodes()) {
            when (child) {
                is TextNode -> runs += Run(child.wholeText, italic, bold)
                is Element -> element(child, italic, bold)
            }
        }
    }

    private fun element(e: Element, italic: Boolean, bold: Boolean) {
        val tag = e.localName()
        val id = e.id()
        if (id.isNotEmpty()) anchors.putIfAbsent("$path#$id", blocks.size)
        val epubType = e.attr("epub:type")
        when (tag) {
            "script", "style", "head", "title", "rt", "rp", "noscript" -> return
            "aside" -> if (epubType.contains("footnote") || epubType.contains("endnote") || epubType.contains("rearnote")) return else block(e, italic, bold)
            "br" -> runs += Run("\n", italic, bold, hard = true)
            "img" -> { flush(); image(e.attr("src")) }
            "image" -> { flush(); image(e.attr("xlink:href").ifEmpty { e.attr("href") }) }
            "h1", "h2", "h3", "h4", "h5", "h6" -> {
                flush()
                level = tag[1] - '0'
                walk(e, italic, false)
                flush()
                level = 0
            }
            "hr" -> {
                flush()
                blocks += TextBlock(AnnotatedString("⁂"), 0, takeChapterStart(), indent = false, centered = true)
                afterBreak = true
            }
            "li" -> { flush(); runs += Run("•  ", false, false); walk(e, italic, bold); flush() }
            "em", "i", "cite", "dfn", "var" -> walk(e, true, bold)
            "strong", "b" -> walk(e, italic, true)
            "td", "th" -> { walk(e, italic, bold); runs += Run("  ", italic, bold) }
            "p", "div", "section", "article", "blockquote", "dd", "dt", "figure", "figcaption", "tr", "pre", "header",
            "footer", "main", "body", "ul", "ol", "dl", "table", "tbody", "thead", "tfoot", "nav", "hgroup", "center",
            "address", "caption", "details", "summary", "svg" -> block(e, italic, bold)
            else -> walk(e, italic, bold)
        }
    }

    private fun block(e: Element, italic: Boolean, bold: Boolean) {
        flush()
        val wasCentered = centered
        val cls = e.className().lowercase()
        if (e.localName() == "center" || cls.contains("center") || e.attr("style").replace(" ", "").contains("text-align:center")) centered = true
        walk(e, italic, bold)
        flush()
        centered = wasCentered
    }

    private fun takeChapterStart(): Boolean = chapterStart.also { chapterStart = false }

    private fun image(src: String) {
        if (src.isBlank() || src.startsWith("data:")) return
        val entry = resolve(dir, src).substringBefore('#')
        val e = zip.getEntry(entry) ?: return
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching { zip.getInputStream(e).use { BitmapFactory.decodeStream(it, null, o) } }
        if (o.outWidth <= 0 || o.outHeight <= 0) return
        blocks += ImageBlock(entry, o.outWidth, o.outHeight, takeChapterStart())
        afterBreak = true
    }

    /** Ends the paragraph being collected: collapses spaces like a browser and keeps italic and bold. */
    private fun flush() {
        if (runs.isEmpty()) return
        val b = AnnotatedString.Builder()
        var lastSpace = true
        for (r in runs) {
            if (r.hard) {
                if (b.length > 0) { b.append('\n'); lastSpace = true }
                continue
            }
            val sb = StringBuilder()
            for (c in r.text) {
                if (c.isWhitespace() && c != ' ') {
                    if (!lastSpace) { sb.append(' '); lastSpace = true }
                } else if (c != '­' && c != '​') {
                    sb.append(c); lastSpace = false
                }
            }
            if (sb.isEmpty()) continue
            val start = b.length
            b.append(sb.toString())
            if (r.italic || r.bold) {
                b.addStyle(SpanStyle(fontStyle = if (r.italic) FontStyle.Italic else null, fontWeight = if (r.bold) FontWeight.Bold else null), start, b.length)
            }
        }
        runs.clear()
        var s = b.toAnnotatedString()
        var end = s.length
        while (end > 0 && s.text[end - 1].isWhitespace()) end--
        if (end < s.length) s = s.subSequence(0, end)
        if (s.text.isBlank()) return
        val heading = level > 0
        blocks += TextBlock(s, level, takeChapterStart(), indent = !heading && !afterBreak && !centered, centered = centered && !heading)
        afterBreak = heading
    }

    // ----- contents -----

    private fun place(href: String): Int? = anchors[href] ?: anchors[href.substringBefore('#')]

    private fun navToc(navHref: String): List<Pair<String, Int>> {
        val doc = Jsoup.parse(text(navHref) ?: return emptyList())
        val navDir = navHref.substringBeforeLast('/', "")
        val nav = doc.select("nav").firstOrNull { it.attr("epub:type").contains("toc") } ?: doc.selectFirst("nav") ?: return emptyList()
        val out = mutableListOf<Pair<String, Int>>()
        fun walkList(list: Element, depth: Int) {
            for (li in list.children()) {
                if (li.localName() != "li") continue
                val a = li.children().firstOrNull { it.localName() == "a" || it.localName() == "span" }
                val title = a?.text()?.trim().orEmpty()
                val href = a?.attr("href").orEmpty()
                val at = if (href.isNotEmpty()) place(resolve(navDir, href)) else null
                if (title.isNotEmpty() && at != null) out += ("    ".repeat(depth) + title) to at
                if (depth < 2) li.children().filter { it.localName() == "ol" || it.localName() == "ul" }.forEach { walkList(it, depth + 1) }
            }
        }
        nav.children().filter { it.localName() == "ol" || it.localName() == "ul" }.forEach { walkList(it, 0) }
        return out
    }

    private fun ncxToc(ncxHref: String): List<Pair<String, Int>> {
        val doc = Jsoup.parse(text(ncxHref) ?: return emptyList(), "", Parser.xmlParser())
        val ncxDir = ncxHref.substringBeforeLast('/', "")
        val map = doc.allElements.firstOrNull { it.localName() == "navmap" } ?: return emptyList()
        val out = mutableListOf<Pair<String, Int>>()
        fun walkPoints(parent: Element, depth: Int) {
            for (p in parent.children()) {
                if (p.localName() != "navpoint") continue
                val title = p.children().firstOrNull { it.localName() == "navlabel" }?.text()?.trim().orEmpty()
                val src = p.children().firstOrNull { it.localName() == "content" }?.attr("src").orEmpty()
                val at = if (src.isNotEmpty()) place(resolve(ncxDir, src)) else null
                if (title.isNotEmpty() && at != null) out += ("    ".repeat(depth) + title) to at
                if (depth < 2) walkPoints(p, depth + 1)
            }
        }
        walkPoints(map, 0)
        return out
    }
}
