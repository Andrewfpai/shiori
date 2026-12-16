package app.shiori.data

import java.io.File

enum class DocKind { PDF, TEXT, IMAGE, OTHER }

fun kindOf(ext: String): DocKind = when (ext.lowercase()) {
    "pdf" -> DocKind.PDF
    "txt", "md", "markdown", "text", "csv", "log", "json" -> DocKind.TEXT
    "jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif" -> DocKind.IMAGE
    else -> DocKind.OTHER
}

/** What Shiori remembers about one file. Stored in Documents/Shiori/.library/library.json. */
data class DocMeta(
    val page: Int = 0,
    val pageCount: Int = 0,
    val lastOpened: Long = 0,
    val finishedAt: Long = 0,
    val pinned: Boolean = false,
    val bookmarks: Set<Int> = emptySet(),
)

data class Doc(
    val file: File,
    /** Path inside the library, with "/" separators, e.g. "Research/Drafts/outline.pdf". */
    val relPath: String,
    val size: Long,
    val modified: Long,
    val meta: DocMeta,
) {
    val fileName: String get() = relPath.substringAfterLast('/')
    val ext: String get() = fileName.substringAfterLast('.', "").lowercase()
    val title: String get() = fileName.substringBeforeLast('.').ifBlank { fileName }.replace('_', ' ')
    /** Folder path inside the library; "" for files at the top. */
    val folder: String get() = relPath.substringBeforeLast('/', "")
    val topFolder: String get() = relPath.substringBefore('/', "").let { if (relPath.contains('/')) it else "" }
    val kind: DocKind get() = kindOf(ext)
    val isFinished: Boolean get() = meta.finishedAt > 0
    val progress: Float
        get() = if (meta.pageCount > 0) ((meta.page + 1).toFloat() / meta.pageCount).coerceIn(0f, 1f) else 0f
}

data class Folder(
    val relPath: String,
    val color: Int,
    val docCount: Int,
    val totalCount: Int,
    val subfolders: List<Folder>,
) {
    val name: String get() = relPath.substringAfterLast('/')
}

data class Highlight(
    val id: String,
    val docPath: String,
    val page: Int,
    val text: String,
    val color: Int,
    val note: String,
    val created: Long,
)

data class TrashItem(
    val id: String,
    val originalPath: String,
    val trashedAt: Long,
    val isDir: Boolean,
) {
    val name: String get() = originalPath.substringAfterLast('/')
}

data class LibraryState(
    val ready: Boolean = false,
    val error: String? = null,
    val docs: List<Doc> = emptyList(),
    /** Top-level folders, each with its subfolders. */
    val folders: List<Folder> = emptyList(),
    /** Every folder path, sorted, for pickers. */
    val allFolders: List<String> = emptyList(),
    val highlights: List<Highlight> = emptyList(),
    val trash: List<TrashItem> = emptyList(),
) {
    fun doc(relPath: String): Doc? = docs.firstOrNull { it.relPath == relPath }
    fun folder(relPath: String): Folder? {
        fun find(list: List<Folder>): Folder? {
            for (f in list) {
                if (f.relPath == relPath) return f
                find(f.subfolders)?.let { return it }
            }
            return null
        }
        return find(folders)
    }
}
