package app.shiori.data

import android.content.ContentResolver
import android.net.Uri
import android.os.Environment
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.UUID

/**
 * The library is the real folder Documents/Shiori. Every folder in it is a real folder,
 * every document a real file. Shiori's own notes live in the hidden ".library" folder.
 */
object Library {

    private const val META_DIR = ".library"
    private const val TRASH_DAYS = 30L

    val root: File = File(
        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS),
        "Shiori",
    )
    private val metaDir get() = File(root, META_DIR)
    private val metaFile get() = File(metaDir, "library.json")
    private val trashDir get() = File(metaDir, "trash")

    private val mutex = Mutex()
    private var meta = Meta()
    private var loaded = false

    private data class Scanned(val file: File, val rel: String, val size: Long, val modified: Long)
    private var files: List<Scanned> = emptyList()
    private var dirs: List<String> = emptyList()

    private val _state = MutableStateFlow(LibraryState())
    val state: StateFlow<LibraryState> = _state.asStateFlow()

    // ---------- loading ----------

    suspend fun load() = locked {
        try {
            if (!root.exists() && !root.mkdirs()) throw IOException("Could not create ${root.path}")
            meta = MetaStore.read(metaFile)
            loaded = true
            purgeOldTrash()
            scan()
            publish()
        } catch (e: Exception) {
            _state.value = _state.value.copy(ready = true, error = e.message ?: "Could not open the library")
        }
    }

    suspend fun refresh() = locked {
        if (!loaded) meta = MetaStore.read(metaFile).also { loaded = true }
        scan(); publish()
    }

    private fun scan() {
        val f = mutableListOf<Scanned>()
        val d = mutableListOf<String>()
        fun walk(dir: File, prefix: String) {
            val children = dir.listFiles() ?: return
            for (c in children) {
                if (c.name.startsWith(".")) continue
                val rel = if (prefix.isEmpty()) c.name else "$prefix/${c.name}"
                if (c.isDirectory) {
                    d += rel
                    walk(c, rel)
                } else if (c.isFile) {
                    f += Scanned(c, rel, c.length(), c.lastModified())
                }
            }
        }
        walk(root, "")
        files = f
        dirs = d.sortedWith(String.CASE_INSENSITIVE_ORDER)
    }

    private fun publish() {
        val docs = files.map { Doc(it.file, it.rel, it.size, it.modified, meta.docs[it.rel] ?: DocMeta()) }
        fun build(parent: String): List<Folder> = dirs
            .filter { it.substringBeforeLast('/', "") == parent && (parent.isNotEmpty() || !it.contains('/')) }
            .map { rel ->
                Folder(
                    relPath = rel,
                    color = meta.folderColors[rel] ?: 0,
                    pinned = rel in meta.pinnedFolders,
                    docCount = docs.count { it.folder == rel },
                    totalCount = docs.count { it.folder == rel || it.folder.startsWith("$rel/") },
                    subfolders = build(rel),
                )
            }
        val existing = docs.map { it.relPath }.toHashSet()
        _state.value = LibraryState(
            ready = true,
            docs = docs,
            folders = build(""),
            allFolders = dirs,
            highlights = meta.highlights.filter { it.docPath in existing }.sortedByDescending { it.created },
            trash = meta.trash.sortedByDescending { it.trashedAt },
        )
    }

    private fun save() = MetaStore.write(metaFile, meta)

    private suspend fun <T> locked(block: suspend () -> T): T =
        withContext(Dispatchers.IO) { mutex.withLock { block() } }

    // ---------- paths ----------

    /** Resolves a folder path from the app or the laptop page, refusing anything outside the library. */
    fun folderFile(rel: String): File {
        val clean = rel.trim().trim('/')
        val dir = if (clean.isEmpty()) root else File(root, clean)
        val canon = dir.canonicalPath
        val rootCanon = root.canonicalPath
        require(canon == rootCanon || canon.startsWith("$rootCanon/")) { "Folder is outside the library" }
        require(!canon.startsWith(File(rootCanon, META_DIR).path)) { "That folder is private to Shiori" }
        return dir
    }

    private fun relOf(file: File): String = file.relativeTo(root).invariantSeparatorsPath

    /** Checks a name a person typed for a file or folder. Returns an error message, or null when fine. */
    fun nameProblem(name: String): String? {
        val n = name.trim()
        return when {
            n.isEmpty() -> "Type a name"
            n.startsWith(".") -> "Names can't start with a dot"
            n.any { it in "/\\:*?\"<>|" } -> "Names can't use / \\ : * ? \" < > |"
            n.length > 120 -> "That name is too long"
            else -> null
        }
    }

    private fun cleanFileName(raw: String): String {
        val base = raw.substringAfterLast('/').substringAfterLast('\\')
            .map { if (it in "/\\:*?\"<>|" || it.code < 32) '_' else it }.joinToString("")
            .trimStart('.').trim()
        return base.ifEmpty { "file" }.take(150)
    }

    private fun uniqueFile(dir: File, name: String): File {
        var f = File(dir, name)
        if (!f.exists()) return f
        val stem = name.substringBeforeLast('.', name)
        val ext = name.substringAfterLast('.', "").let { if (it.isEmpty() || it == name) "" else ".$it" }
        var i = 2
        while (f.exists()) {
            f = File(dir, "$stem ($i)$ext"); i++
        }
        return f
    }

    // ---------- adding files ----------

    /** Copies files picked on the phone into a folder. Returns how many were added. */
    suspend fun importUris(resolver: ContentResolver, uris: List<Uri>, folderRel: String): Int = locked {
        val dir = folderFile(folderRel).apply { mkdirs() }
        var n = 0
        for (uri in uris) {
            val name = displayName(resolver, uri) ?: "file"
            resolver.openInputStream(uri)?.use { input ->
                copyInto(input, uniqueFile(dir, cleanFileName(name)))
                n++
            }
        }
        scan(); publish()
        n
    }

    /** Adds a file received over Wi-Fi. Returns the saved file. */
    suspend fun importFile(source: File, originalName: String, folderRel: String): File = locked {
        val dir = folderFile(folderRel).apply { mkdirs() }
        val dest = uniqueFile(dir, cleanFileName(originalName))
        source.inputStream().use { copyInto(it, dest) }
        scan(); publish()
        dest
    }

    /**
     * A file another app (such as a file manager) asked Shiori to open. Returns its path in the library:
     * the file itself when it already lives in Documents/Shiori, the copy made earlier when the same file
     * was opened before, or a new copy at the top of the library.
     */
    suspend fun resolveIncoming(resolver: ContentResolver, uri: Uri): String = locked {
        val rootCanon = root.canonicalFile
        realFileFor(resolver, uri)?.canonicalFile?.let { f ->
            if (f.isFile && f.path.startsWith(rootCanon.path + File.separator)) {
                val rel = f.relativeTo(rootCanon).invariantSeparatorsPath
                if (!rel.startsWith("$META_DIR/")) {
                    if (files.none { it.rel == rel }) { scan(); publish() }
                    return@locked rel
                }
            }
        }
        var name = cleanFileName(displayName(resolver, uri) ?: "file")
        if (!name.contains('.')) {
            when (resolver.getType(uri)) {
                "application/pdf" -> name += ".pdf"
                "application/epub+zip" -> name += ".epub"
                "text/markdown" -> name += ".md"
                "text/plain" -> name += ".txt"
            }
        }
        val size = sizeOf(resolver, uri)
        if (size != null) {
            files.firstOrNull { it.file.name.equals(name, ignoreCase = true) && it.size == size }?.let { return@locked it.rel }
        }
        val input = resolver.openInputStream(uri) ?: throw IOException("Could not read that file")
        val dest = uniqueFile(root, name)
        input.use { copyInto(it, dest) }
        scan(); publish()
        relOf(dest)
    }

    /** The file on the phone's storage behind a link from another app, when it can be worked out. */
    private fun realFileFor(resolver: ContentResolver, uri: Uri): File? = try {
        when {
            uri.scheme == "file" -> uri.path?.let { File(it) }
            uri.authority == "com.android.externalstorage.documents" -> {
                val id = android.provider.DocumentsContract.getDocumentId(uri)
                val type = id.substringBefore(':')
                val path = id.substringAfter(':', "")
                if (type.equals("primary", ignoreCase = true)) File(Environment.getExternalStorageDirectory(), path) else null
            }
            else -> resolver.query(uri, arrayOf("_data"), null, null, null)?.use { c ->
                if (c.moveToFirst() && !c.isNull(0)) c.getString(0)?.let { File(it) } else null
            }
        }
    } catch (e: Exception) {
        null
    }

    private fun sizeOf(resolver: ContentResolver, uri: Uri): Long? = try {
        if (uri.scheme == "file") uri.path?.let { File(it).length() }
        else resolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else null
        }
    } catch (e: Exception) {
        null
    }

    private fun copyInto(input: InputStream, dest: File) {
        val tmp = File(dest.parentFile, ".${dest.name}.part")
        try {
            tmp.outputStream().use { input.copyTo(it, 64 * 1024) }
            if (!tmp.renameTo(dest)) throw IOException("Could not save ${dest.name}")
        } finally {
            if (tmp.exists()) tmp.delete()
        }
    }

    private fun displayName(resolver: ContentResolver, uri: Uri): String? = try {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    } catch (e: Exception) {
        null
    } ?: uri.lastPathSegment

    // ---------- folders ----------

    suspend fun createFolder(parentRel: String, name: String, color: Int): String = locked {
        nameProblem(name)?.let { throw IllegalArgumentException(it) }
        val parent = folderFile(parentRel)
        val dir = File(parent, name.trim())
        if (dir.exists()) throw IllegalArgumentException("A folder with that name is already here")
        if (!dir.mkdirs()) throw IOException("Could not create the folder")
        val rel = relOf(dir)
        if (color != 0) meta.folderColors[rel] = color
        save(); scan(); publish()
        rel
    }

    suspend fun renameFolder(rel: String, newName: String) = locked {
        nameProblem(newName)?.let { throw IllegalArgumentException(it) }
        val dir = folderFile(rel)
        val dest = File(dir.parentFile, newName.trim())
        if (dest.exists()) throw IllegalArgumentException("A folder with that name is already here")
        if (!dir.renameTo(dest)) throw IOException("Could not rename the folder")
        rekey(rel, relOf(dest), isDir = true)
        save(); scan(); publish()
    }

    suspend fun setFolderPinned(rel: String, pinned: Boolean) = locked {
        if (pinned) meta.pinnedFolders += rel else meta.pinnedFolders -= rel
        save(); publish()
    }

    suspend fun setFolderColor(rel: String, color: Int) = locked {
        if (color == 0) meta.folderColors.remove(rel) else meta.folderColors[rel] = color
        save(); publish()
    }

    // ---------- documents ----------

    suspend fun renameDoc(rel: String, newTitle: String) = locked {
        nameProblem(newTitle)?.let { throw IllegalArgumentException(it) }
        val file = File(root, rel)
        val ext = file.extension.let { if (it.isEmpty()) "" else ".$it" }
        val dest = File(file.parentFile, newTitle.trim() + ext)
        if (dest.exists()) throw IllegalArgumentException("A file with that name is already here")
        if (!file.renameTo(dest)) throw IOException("Could not rename the file")
        rekey(rel, relOf(dest), isDir = false)
        save(); scan(); publish()
    }

    suspend fun moveDoc(rel: String, destFolderRel: String) = locked {
        val file = File(root, rel)
        val dir = folderFile(destFolderRel).apply { mkdirs() }
        if (file.parentFile?.canonicalPath == dir.canonicalPath) return@locked
        val dest = uniqueFile(dir, file.name)
        if (!file.renameTo(dest)) {
            file.inputStream().use { copyInto(it, dest) }
            file.delete()
        }
        rekey(rel, relOf(dest), isDir = false)
        save(); scan(); publish()
    }

    private fun rekey(old: String, new: String, isDir: Boolean) {
        fun map(path: String): String? = when {
            path == old -> new
            isDir && path.startsWith("$old/") -> new + path.removePrefix(old)
            else -> null
        }
        meta.docs.keys.toList().forEach { k -> map(k)?.let { meta.docs[it] = meta.docs.remove(k)!! } }
        meta.folderColors.keys.toList().forEach { k -> map(k)?.let { meta.folderColors[it] = meta.folderColors.remove(k)!! } }
        meta.pinnedFolders.toList().forEach { k -> map(k)?.let { meta.pinnedFolders -= k; meta.pinnedFolders += it } }
        meta.highlights.replaceAll { h -> map(h.docPath)?.let { h.copy(docPath = it) } ?: h }
    }

    private fun updateDoc(rel: String, change: (DocMeta) -> DocMeta) {
        meta.docs[rel] = change(meta.docs[rel] ?: DocMeta())
    }

    suspend fun recordOpen(rel: String, pageCount: Int) = locked {
        updateDoc(rel) { it.copy(lastOpened = System.currentTimeMillis(), pageCount = if (pageCount > 0) pageCount else it.pageCount) }
        save(); publish()
    }

    suspend fun setPage(rel: String, page: Int, pageCount: Int) = locked {
        val current = meta.docs[rel]
        if (current != null && current.page == page && current.pageCount == pageCount) return@locked
        updateDoc(rel) { it.copy(page = page, pageCount = pageCount, lastOpened = System.currentTimeMillis()) }
        save(); publish()
    }

    suspend fun setPinned(rel: String, pinned: Boolean) = locked {
        updateDoc(rel) { it.copy(pinned = pinned) }; save(); publish()
    }

    /** Each file keeps its own layout, so a picture-heavy PDF can scroll while a novel turns pages. */
    suspend fun setLayout(rel: String, layout: String) = locked {
        updateDoc(rel) { it.copy(layout = layout) }; save(); publish()
    }

    suspend fun setDocColor(rel: String, color: Int) = locked {
        updateDoc(rel) { it.copy(color = color) }; save(); publish()
    }

    suspend fun setFinished(rel: String, finished: Boolean) = locked {
        updateDoc(rel) { it.copy(finishedAt = if (finished) System.currentTimeMillis() else 0) }; save(); publish()
    }

    suspend fun toggleBookmark(rel: String, page: Int): Boolean = locked {
        var added = false
        updateDoc(rel) {
            added = page !in it.bookmarks
            it.copy(bookmarks = if (added) it.bookmarks + page else it.bookmarks - page)
        }
        save(); publish()
        added
    }

    // ---------- highlights ----------

    suspend fun addHighlight(
        docRel: String,
        page: Int,
        text: String,
        color: Int,
        note: String = "",
        rects: List<PageRect> = emptyList(),
        startChar: Int = -1,
        endPara: Int = -1,
        endChar: Int = -1,
    ): Highlight = locked {
        val h = Highlight(
            UUID.randomUUID().toString(), docRel, page, text.trim(), color, note.trim(), System.currentTimeMillis(),
            rects, startChar, endPara, endChar,
        )
        meta.highlights += h
        save(); publish()
        h
    }

    suspend fun updateHighlight(id: String, color: Int? = null, note: String? = null) = locked {
        meta.highlights.replaceAll { h ->
            if (h.id == id) h.copy(color = color ?: h.color, note = note?.trim() ?: h.note) else h
        }
        save(); publish()
    }

    suspend fun deleteHighlight(id: String) = locked {
        meta.highlights.removeAll { it.id == id }; save(); publish()
    }

    // ---------- recently deleted ----------

    suspend fun trash(rel: String) = locked {
        val src = File(root, rel)
        if (!src.exists()) return@locked
        val id = UUID.randomUUID().toString().take(12)
        val holder = File(trashDir, id).apply { mkdirs() }
        val dest = File(holder, src.name)
        if (!src.renameTo(dest)) {
            if (src.isDirectory) src.copyRecursively(dest, overwrite = true) else src.copyTo(dest, overwrite = true)
            src.deleteRecursively()
        }
        meta.trash += TrashItem(id, rel, System.currentTimeMillis(), dest.isDirectory)
        save(); scan(); publish()
    }

    suspend fun restore(id: String): String? = locked {
        val item = meta.trash.firstOrNull { it.id == id } ?: return@locked null
        val stored = File(File(trashDir, id), item.name)
        val wantedParent = File(root, item.originalPath).parentFile ?: root
        wantedParent.mkdirs()
        val dest = uniqueFile(wantedParent, item.name)
        if (!stored.renameTo(dest)) {
            if (stored.isDirectory) stored.copyRecursively(dest, overwrite = true) else stored.copyTo(dest, overwrite = true)
        }
        File(trashDir, id).deleteRecursively()
        meta.trash.removeAll { it.id == id }
        val newRel = relOf(dest)
        if (newRel != item.originalPath) rekey(item.originalPath, newRel, item.isDir)
        save(); scan(); publish()
        newRel
    }

    suspend fun emptyTrash(ids: List<String>? = null) = locked {
        val doomed = meta.trash.filter { ids == null || it.id in ids }
        doomed.forEach { forget(it) }
        save(); publish()
    }

    private fun forget(item: TrashItem) {
        File(trashDir, item.id).deleteRecursively()
        meta.trash.removeAll { it.id == item.id }
        val p = item.originalPath
        meta.docs.keys.removeAll { it == p || it.startsWith("$p/") }
        meta.folderColors.keys.removeAll { it == p || it.startsWith("$p/") }
        meta.pinnedFolders.removeAll { it == p || it.startsWith("$p/") }
        meta.highlights.removeAll { it.docPath == p || it.docPath.startsWith("$p/") }
    }

    private fun purgeOldTrash() {
        val cutoff = System.currentTimeMillis() - TRASH_DAYS * 24 * 60 * 60 * 1000
        val old = meta.trash.filter { it.trashedAt < cutoff }
        if (old.isNotEmpty()) {
            old.forEach { forget(it) }
            save()
        }
    }

    // ---------- backup ----------

    /** Every file to put in a backup zip, with its path inside the zip. Skips recently deleted files. */
    fun backupFiles(): List<Pair<File, String>> {
        val trashPath = trashDir.canonicalPath
        return root.walkTopDown()
            .onEnter { it.canonicalPath != trashPath }
            .filter { it.isFile && !it.name.endsWith(".part") && !it.name.endsWith(".tmp") }
            .map { it to "Shiori/" + relOf(it) }
            .toList()
    }
}
