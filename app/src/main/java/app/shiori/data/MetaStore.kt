package app.shiori.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Everything Shiori adds on top of the plain files: progress, pins, highlights, folder colors, trash. */
class Meta(
    val docs: MutableMap<String, DocMeta> = mutableMapOf(),
    val folderColors: MutableMap<String, Int> = mutableMapOf(),
    val pinnedFolders: MutableSet<String> = mutableSetOf(),
    val highlights: MutableList<Highlight> = mutableListOf(),
    val trash: MutableList<TrashItem> = mutableListOf(),
)

object MetaStore {

    fun read(file: File): Meta {
        if (!file.exists()) return Meta()
        return try {
            parse(JSONObject(file.readText()))
        } catch (e: Exception) {
            // Keep the unreadable file for recovery and start fresh.
            file.copyTo(File(file.parentFile, "library.broken.json"), overwrite = true)
            Meta()
        }
    }

    fun write(file: File, meta: Meta) {
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(toJson(meta).toString(1))
        if (!tmp.renameTo(file)) {
            file.delete()
            tmp.renameTo(file)
        }
    }

    private fun parse(o: JSONObject): Meta {
        val meta = Meta()
        o.optJSONObject("docs")?.let { docs ->
            for (key in docs.keys()) {
                val d = docs.getJSONObject(key)
                val marks = d.optJSONArray("bookmarks")
                meta.docs[key] = DocMeta(
                    page = d.optInt("page"),
                    pageCount = d.optInt("pageCount"),
                    lastOpened = d.optLong("lastOpened"),
                    finishedAt = d.optLong("finishedAt"),
                    pinned = d.optBoolean("pinned"),
                    bookmarks = buildSet { if (marks != null) for (i in 0 until marks.length()) add(marks.getInt(i)) },
                    layout = d.optString("layout").takeIf { it == "book" || it == "scroll" } ?: "",
                    color = d.optInt("color"),
                )
            }
        }
        o.optJSONObject("folders")?.let { f ->
            for (key in f.keys()) {
                val o2 = f.getJSONObject(key)
                o2.optInt("color").let { if (it != 0) meta.folderColors[key] = it }
                if (o2.optBoolean("pinned")) meta.pinnedFolders += key
            }
        }
        o.optJSONArray("highlights")?.let { arr ->
            for (i in 0 until arr.length()) {
                val h = arr.getJSONObject(i)
                val rects = h.optJSONArray("rects")
                meta.highlights += Highlight(
                    id = h.getString("id"),
                    docPath = h.getString("doc"),
                    page = h.optInt("page"),
                    text = h.optString("text"),
                    color = h.optInt("color"),
                    note = h.optString("note"),
                    created = h.optLong("created"),
                    rects = buildList {
                        if (rects != null) for (j in 0 until rects.length()) {
                            val r = rects.optJSONArray(j) ?: continue
                            if (r.length() == 4) {
                                add(PageRect(r.optDouble(0).toFloat(), r.optDouble(1).toFloat(), r.optDouble(2).toFloat(), r.optDouble(3).toFloat()))
                            }
                        }
                    },
                    startChar = h.optInt("start", -1),
                    endPara = h.optInt("endPara", -1),
                    endChar = h.optInt("end", -1),
                )
            }
        }
        o.optJSONArray("trash")?.let { arr ->
            for (i in 0 until arr.length()) {
                val t = arr.getJSONObject(i)
                meta.trash += TrashItem(
                    id = t.getString("id"),
                    originalPath = t.getString("path"),
                    trashedAt = t.optLong("at"),
                    isDir = t.optBoolean("dir"),
                )
            }
        }
        return meta
    }

    private fun round4(f: Float): Double = Math.round(f * 10000.0) / 10000.0

    private fun toJson(meta: Meta): JSONObject {
        val docs = JSONObject()
        for ((key, d) in meta.docs) {
            if (d == DocMeta()) continue
            docs.put(key, JSONObject().apply {
                if (d.page != 0) put("page", d.page)
                if (d.pageCount != 0) put("pageCount", d.pageCount)
                if (d.lastOpened != 0L) put("lastOpened", d.lastOpened)
                if (d.finishedAt != 0L) put("finishedAt", d.finishedAt)
                if (d.pinned) put("pinned", true)
                if (d.bookmarks.isNotEmpty()) put("bookmarks", JSONArray(d.bookmarks.sorted()))
                if (d.layout.isNotEmpty()) put("layout", d.layout)
                if (d.color != 0) put("color", d.color)
            })
        }
        val folders = JSONObject()
        for (key in (meta.folderColors.keys + meta.pinnedFolders).sorted()) {
            folders.put(key, JSONObject().apply {
                meta.folderColors[key]?.let { put("color", it) }
                if (key in meta.pinnedFolders) put("pinned", true)
            })
        }
        val highlights = JSONArray()
        for (h in meta.highlights) {
            highlights.put(JSONObject().apply {
                put("id", h.id); put("doc", h.docPath); put("page", h.page); put("text", h.text)
                put("color", h.color); if (h.note.isNotEmpty()) put("note", h.note); put("created", h.created)
                if (h.rects.isNotEmpty()) {
                    put("rects", JSONArray().apply {
                        for (r in h.rects) put(JSONArray().put(round4(r.l)).put(round4(r.t)).put(round4(r.r)).put(round4(r.b)))
                    })
                }
                if (h.startChar >= 0) { put("start", h.startChar); put("endPara", h.endPara); put("end", h.endChar) }
            })
        }
        val trash = JSONArray()
        for (t in meta.trash) {
            trash.put(JSONObject().apply {
                put("id", t.id); put("path", t.originalPath); put("at", t.trashedAt); put("dir", t.isDir)
            })
        }
        return JSONObject().apply {
            put("version", 1)
            put("docs", docs)
            put("folders", folders)
            put("highlights", highlights)
            put("trash", trash)
        }
    }
}
