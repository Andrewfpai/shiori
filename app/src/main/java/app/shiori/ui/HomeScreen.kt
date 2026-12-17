package app.shiori.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.shiori.data.Doc
import app.shiori.ui.theme.Ribbon
import androidx.compose.foundation.layout.offset
import app.shiori.ui.theme.Tones
import app.shiori.data.Library
import app.shiori.data.Folder
import app.shiori.AppSettings
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.lazy.rememberLazyListState
import app.shiori.data.DocKind
import app.shiori.data.LibraryState
import app.shiori.ui.theme.Literata
import app.shiori.ui.theme.LocalColors
import app.shiori.ui.theme.ZenKaku

/** A row of books on the home screen. [folderRel] is the folder it shows ("" for loose files), or null for Pinned. */
private data class Shelf(val name: String, val folderRel: String?, val docs: List<Doc>, val count: Int, val pinned: Boolean = false)

@Composable
fun HomeScreen(state: LibraryState, settings: AppSettings, nav: Nav) {
    val c = LocalColors.current
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }

    // Files you opened and haven't finished, most recent first. Finished ones step out of the way.
    val recent = remember(state.docs) {
        state.docs.filter { it.meta.lastOpened > 0 && !it.isFinished }.sortedByDescending { it.meta.lastOpened }.take(12)
    }
    val pinned = remember(state.docs) { state.docs.filter { it.meta.pinned }.sortedBy { it.title.lowercase() } }
    // Pinned folders, at any depth, come first; then the other top-level folders.
    val folders = remember(state.folders) {
        val pinnedFolders = state.allFolders.mapNotNull { state.folder(it) }.filter { it.pinned }.sortedBy { it.name.lowercase() }
        pinnedFolders + state.folders.filter { !it.pinned }
    }
    val shelves = remember(state.docs, folders) {
        folders.map { f ->
            val docs = state.docs.filter { it.folder == f.relPath || it.folder.startsWith(f.relPath + "/") }
                .sortedByDescending { maxOf(it.meta.lastOpened, it.modified) }
            Shelf(f.name, f.relPath, docs, docs.size, f.pinned)
        }
    }
    val loose = remember(state.docs) {
        state.docs.filter { it.folder.isEmpty() }.sortedByDescending { it.modified }
            .let { if (it.isEmpty()) null else Shelf("Not in a folder", "", it, it.size) }
    }
    val grid = settings.folderView == "grid"
    val list = rememberLazyListState()

    DragLayer(nav, list, Modifier.fillMaxSize().background(c.bg)) {
        LazyColumn(
            Modifier.fillMaxSize(),
            state = list,
            contentPadding = PaddingValues(bottom = 130.dp),
        ) {
            item {
                Row(
                    Modifier.fillMaxWidth().statusBarsPadding().padding(start = 20.dp, end = 8.dp, top = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        RibbonMark(Modifier.padding(bottom = 4.dp), width = 11.dp, height = 26.dp)
                        Text(
                            "Shiori", color = c.ink, fontFamily = Literata, fontWeight = FontWeight.SemiBold,
                            fontSize = 30.sp, lineHeight = 36.sp, letterSpacing = (-0.6).sp,
                        )
                    }
                    IconButton(if (searching) Ic.Close else Ic.Search, if (searching) "Close search" else "Search", {
                        searching = !searching; query = ""
                    })
                    IconButton(Ic.Gear, "Settings", { nav.open(Screen.Settings) })
                }
            }

            if (searching) {
                item { SearchField(query) { query = it } }
                val q = query.trim().lowercase()
                val results = if (q.isEmpty()) emptyList() else state.docs.filter {
                    it.title.lowercase().contains(q) || it.folder.lowercase().contains(q)
                }.sortedBy { it.title.lowercase() }
                if (q.isNotEmpty() && results.isEmpty()) {
                    item { Hint("Nothing matches “${query.trim()}”.") }
                }
                items(results, key = { "s:" + it.relPath }) { DocRow(it, nav) }
                return@LazyColumn
            }

            if (state.docs.isEmpty() && state.folders.isEmpty()) {
                item { EmptyLibrary(nav) }
                return@LazyColumn
            }

            if (recent.isNotEmpty()) {
                item { SectionTitle("Recent", Modifier.padding(start = 20.dp, end = 20.dp, top = 22.dp)) }
                item {
                    LazyRow(
                        Modifier.padding(top = 16.dp),
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        items(recent, key = { "r:" + it.relPath }) { d ->
                            val readable = d.kind == DocKind.PDF || d.kind == DocKind.TEXT || d.kind == DocKind.EPUB
                            Column(
                                Modifier.width(92.dp).docClick(d, nav),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Cover(d, 92.dp, 124.dp)
                                if (readable) ProgressLine(d.progress, Modifier.fillMaxWidth())
                                Text(
                                    if (readable) progressLabel(d) else relativeTime(d.meta.lastOpened),
                                    color = c.muted, fontSize = 12.sp, maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }

            if (pinned.isNotEmpty()) {
                item { ShelfView(Shelf("Pinned", null, pinned, pinned.size), nav) }
            }
            item {
                SectionTitle("Folders", Modifier.padding(start = 20.dp, end = 8.dp, top = 40.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (folders.isNotEmpty()) {
                            IconButton(
                                if (grid) Ic.Shelves else Ic.Grid, if (grid) "Show folders as shelves" else "Show folders as a grid",
                                { settings.updateFolderView(if (grid) "shelves" else "grid") },
                            )
                        }
                        Text(
                            "New folder", color = Ribbon, fontSize = 14.sp, fontWeight = FontWeight.Medium,
                            modifier = Modifier.clickable { nav.add("") }.padding(horizontal = 12.dp, vertical = 12.dp),
                        )
                    }
                }
            }
            if (folders.isEmpty()) {
                item { Hint("No folders yet. Folders here are real folders in Documents/Shiori.") }
            } else {
                if (grid) {
                    items(folders.chunked(2), key = { "g:" + it.first().relPath }) { pair ->
                        Row(
                            Modifier.padding(start = 16.dp, end = 16.dp, top = 22.dp).fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            pair.forEach { f -> FolderCard(f, nav, Modifier.weight(1f)) }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                } else {
                    items(shelves, key = { "f:" + it.folderRel }) { ShelfView(it, nav, firstInSection = it === shelves.first()) }
                }
            }
            if (loose != null) item(key = "loose") { ShelfView(loose, nav) }

        }
        NavPill(onLibrary = true, goLibrary = {}, goHighlights = { nav.tab(Screen.Highlights) }, onAdd = { nav.add("") })
    }
}

fun progressLabel(d: Doc): String = when {
    d.isFinished -> "Finished"
    d.meta.pageCount <= 0 -> ""
    d.kind == DocKind.TEXT || d.kind == DocKind.EPUB -> "${(d.progress * 100).toInt()}%"
    else -> "${(d.progress * 100).toInt()}%, page ${d.meta.page + 1}"
}

@Composable
private fun SearchField(query: String, onChange: (String) -> Unit) {
    val c = LocalColors.current
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Box(
        Modifier
            .padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 8.dp)
            .fillMaxWidth()
            .height(48.dp)
            .background(c.field, RoundedCornerShape(24.dp))
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (query.isEmpty()) Text("Search titles and folders", color = c.faint, fontSize = 15.sp)
        BasicTextField(
            value = query,
            onValueChange = onChange,
            singleLine = true,
            textStyle = TextStyle(color = c.ink, fontSize = 15.sp, fontFamily = ZenKaku),
            cursorBrush = SolidColor(c.ink),
            modifier = Modifier.fillMaxWidth().focusRequester(focus),
        )
    }
}

@Composable
fun Hint(text: String) {
    Text(
        text,
        color = LocalColors.current.muted,
        fontSize = 14.sp,
        lineHeight = 21.sp,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
    )
}

private fun togglePin(nav: Nav, rel: String, name: String, pinned: Boolean) = nav.run {
    Library.setFolderPinned(rel, !pinned)
    nav.toast(if (pinned) "Unpinned $name" else "Pinned $name to the top")
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ShelfView(s: Shelf, nav: Nav, firstInSection: Boolean = false) {
    val c = LocalColors.current
    val isFolder = !s.folderRel.isNullOrEmpty()
    val hot = s.folderRel != null && LocalDocDrag.current?.hovered == s.folderRel
    // Pinned files have no folder to open, so their shelf grows in place instead.
    var expanded by rememberSaveable(s.name, s.folderRel) { mutableStateOf(false) }
    Column(
        Modifier
            .padding(top = if (firstInSection) 14.dp else 34.dp)
            .then(if (s.folderRel != null) Modifier.dropTarget(s.folderRel) else Modifier)
            .padding(horizontal = 6.dp)
            .background(c.track.copy(alpha = if (hot) 1f else 0f), RoundedCornerShape(16.dp))
            .padding(horizontal = 0.dp, vertical = if (hot) 0.dp else 0.dp),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .then(
                    if (s.folderRel == null) Modifier
                    else Modifier.combinedClickable(
                        onClick = { nav.open(Screen.Folder(s.folderRel)) },
                        onLongClick = if (isFolder) ({ togglePin(nav, s.folderRel, s.name, s.pinned) }) else null,
                    ),
                )
                .padding(horizontal = 14.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom,
        ) {
            Row(Modifier.weight(1f, fill = false), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(s.name, color = c.ink, fontFamily = Literata, fontWeight = FontWeight.SemiBold, fontSize = 22.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (s.pinned) RibbonMark(width = 9.dp, height = 20.dp)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(plural(s.count, "file"), color = c.muted, fontSize = 13.sp)
                if (s.folderRel != null) Icon(Ic.Chevron, c.muted, size = 14.dp)
            }
        }
        if (s.docs.isEmpty()) {
            Text(
                "Empty. Tap + to add files here.",
                color = c.muted, fontSize = 13.sp,
                modifier = Modifier
                    .padding(start = 14.dp, top = 14.dp)
                    .then(if (s.folderRel != null) Modifier.clickable { nav.add(s.folderRel) } else Modifier),
            )
            Spacer(Modifier.height(10.dp))
            Plank()
            return@Column
        }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            // One row of as many books as fit, each 74 to 92 dp wide. When there are more, the last place
            // becomes a "See more" tile that opens the folder, so nothing scrolls sideways.
            val side = 10.dp
            val gap = 10.dp
            val room = maxWidth - side * 2
            val cols = ((room + gap) / (74.dp + gap)).toInt().coerceAtLeast(2)
            val coverW = ((room - gap * (cols - 1)) / cols).coerceAtMost(92.dp)
            val spacing = if (cols > 1) (room - coverW * cols) / (cols - 1) else 0.dp
            val scale = coverW / 84.dp
            val more = !expanded && s.docs.size > cols
            val shown = when {
                expanded -> s.docs
                more -> s.docs.take(cols - 1)
                else -> s.docs
            }
            Column {
                shown.chunked(cols).forEachIndexed { i, row ->
                    Row(
                        Modifier.padding(start = side, end = side, top = 18.dp).fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(spacing),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        row.forEach { d -> Cover(d, coverW, coverHeight(d) * scale, Modifier.docClick(d, nav)) }
                        if (more && i == 0) {
                            Column(
                                Modifier
                                    .size(coverW, coverHeight(s.docs[cols - 1]) * scale)
                                    .clip(CoverShape)
                                    .background(if (hot) c.bg else c.track)
                                    .clickable { if (s.folderRel != null) nav.open(Screen.Folder(s.folderRel)) else expanded = true },
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text("+${s.docs.size - (cols - 1)}", color = c.ink, fontFamily = Literata, fontWeight = FontWeight.SemiBold, fontSize = 24.sp)
                                Text("See more", color = c.muted, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
                            }
                        }
                    }
                    Plank()
                }
                if (expanded) {
                    Text(
                        "Show fewer",
                        color = c.muted, fontSize = 14.sp, fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .padding(start = 2.dp, top = 6.dp)
                            .clickable { expanded = false }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                    )
                }
            }
        }
    }
}

/** A folder as a card with a colored tab, for the Grid view. Hold to pin it; drop files on it to move them. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FolderCard(f: Folder, nav: Nav, modifier: Modifier) {
    val c = LocalColors.current
    val hot = LocalDocDrag.current?.hovered == f.relPath
    val tone = if (f.color > 0) Tones[f.color - 1] else c.faint
    val shape = RoundedCornerShape(16.dp)
    Box(modifier.dropTarget(f.relPath)) { Column {
        Box(Modifier.padding(start = 2.dp).size(54.dp, 20.dp).background(tone, RoundedCornerShape(topStart = 9.dp, topEnd = 9.dp)))
        Column(
            Modifier
                .offset(y = (-9).dp)
                .fillMaxWidth()
                .height(94.dp)
                .clip(shape)
                .background(if (hot) c.track else c.field)
                .then(if (hot) Modifier.border(2.dp, c.ink, shape) else Modifier)
                .combinedClickable(
                    onClick = { nav.open(Screen.Folder(f.relPath)) },
                    onLongClick = { togglePin(nav, f.relPath, f.name, f.pinned) },
                )
                .padding(horizontal = 16.dp, vertical = 16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    f.name, color = c.ink, fontFamily = Literata, fontWeight = FontWeight.SemiBold, fontSize = 19.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
                )
            }
            Text(
                listOfNotNull(
                    plural(f.totalCount, "file"),
                    if (f.subfolders.isNotEmpty()) plural(f.subfolders.size, "folder") else null,
                ).joinToString(", "),
                color = c.muted, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
        if (f.pinned) RibbonMark(Modifier.align(Alignment.TopEnd).padding(end = 18.dp, top = 11.dp), width = 12.dp, height = 28.dp)
    }
}

/** The wooden edge books stand on. */
@Composable
private fun Plank() {
    val c = LocalColors.current
    Box(
        Modifier
            .padding(horizontal = 12.dp)
            .fillMaxWidth()
            .height(9.dp)
            .shadow(4.dp, RoundedCornerShape(2.dp))
            .background(c.shelf, RoundedCornerShape(2.dp)),
    ) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(c.shelfShine))
    }
}

@Composable
fun DocRow(d: Doc, nav: Nav, showFolder: Boolean = true) {
    val c = LocalColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .docClick(d, nav)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Cover(d, 34.dp, 46.dp, showTitle = false)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(d.title, color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val bits = buildList {
                if (showFolder) add(d.folder.ifEmpty { "Library" })
                add(d.ext.uppercase())
                add(fileSize(d.size))
                progressLabel(d).takeIf { it.isNotEmpty() }?.let { add(it) }
            }
            Text(bits.joinToString(" · "), color = c.muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun EmptyLibrary(nav: Nav) {
    val c = LocalColors.current
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(78.dp, 104.dp).shadow(3.dp, CoverShape).background(c.pageCover, CoverShape))
        Spacer(Modifier.height(10.dp))
        Text("Your shelves are empty", color = c.ink, fontFamily = Literata, fontWeight = FontWeight.SemiBold, fontSize = 22.sp)
        Text(
            "Add reports, research and notes from this phone, or send them from your laptop over Wi-Fi. They are kept in Documents/Shiori.",
            color = c.muted, fontSize = 14.sp, lineHeight = 21.sp, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "Add files",
            color = c.onPill, fontSize = 15.sp, fontWeight = FontWeight.Medium,
            modifier = Modifier
                .background(c.pill, RoundedCornerShape(24.dp))
                .clickable { nav.add("") }
                .padding(horizontal = 26.dp, vertical = 13.dp),
        )
    }
}
