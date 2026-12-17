package app.shiori.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.shiori.data.Library
import app.shiori.data.LibraryState
import app.shiori.ui.theme.Literata
import app.shiori.ui.theme.LocalColors
import app.shiori.ui.theme.Tones

@Composable
fun FolderScreen(rel: String, state: LibraryState, nav: Nav) {
    val c = LocalColors.current
    // "" is the top of the library: the files that aren't in any folder, opened from "See more".
    val top = rel.isEmpty()
    val folder = if (top) {
        val n = state.docs.count { it.folder.isEmpty() }
        app.shiori.data.Folder("", 0, false, n, n, emptyList())
    } else state.folder(rel)
    val list = androidx.compose.foundation.lazy.rememberLazyListState()
    var menu by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var coloring by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }

    DragLayer(nav, list, Modifier.fillMaxSize().background(c.bg)) {
        if (folder == null) {
            Column(Modifier.statusBarsPadding().padding(10.dp)) {
                IconButton(Ic.Back, "Back", nav.back)
                Hint("This folder is no longer in your library.")
            }
            return@DragLayer
        }
        val docs = state.docs.filter { it.folder == rel }.sortedWith(
            compareByDescending<app.shiori.data.Doc> { it.meta.pinned }.thenBy { it.title.lowercase() },
        )
        LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(bottom = 120.dp)) {
            item {
                Row(
                    Modifier.fillMaxWidth().statusBarsPadding().padding(start = 6.dp, end = 6.dp, top = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    IconButton(Ic.Back, "Back", nav.back)
                    if (!top) IconButton(Ic.Dots, "Folder options", { menu = true })
                }
            }
            item {
                Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 6.dp)) {
                    val parent = rel.substringBeforeLast('/', "")
                    Text(
                        if (parent.isEmpty()) "Library" else "Library / " + parent.replace("/", " / "),
                        color = c.muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (folder.color > 0) Box(Modifier.size(10.dp, 30.dp).background(Tones[folder.color - 1], RoundedCornerShape(2.dp)))
                        Text(
                            if (top) "Not in a folder" else folder.name, color = c.ink, fontFamily = Literata, fontWeight = FontWeight.SemiBold,
                            fontSize = 40.sp, lineHeight = 46.sp, letterSpacing = (-0.6).sp,
                        )
                    }
                    Text(
                        listOfNotNull(
                            plural(folder.totalCount, "file"),
                            if (folder.subfolders.isNotEmpty()) plural(folder.subfolders.size, "folder") else null,
                        ).joinToString(", "),
                        color = c.muted, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
            if (folder.subfolders.isNotEmpty()) {
                item { SectionTitle("Folders", Modifier.padding(start = 20.dp, end = 20.dp, top = 30.dp, bottom = 4.dp)) }
                items(folder.subfolders, key = { "d:" + it.relPath }) { sub ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .dropTarget(sub.relPath)
                            .background(if (LocalDocDrag.current?.hovered == sub.relPath) c.track else c.bg)
                            .clickable { nav.open(Screen.Folder(sub.relPath)) }
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Icon(Ic.Folder, if (sub.color > 0) Tones[sub.color - 1] else c.muted, size = 22.dp)
                        Text(sub.name, color = c.ink, fontFamily = Literata, fontSize = 18.sp, modifier = Modifier.weight(1f))
                        Text("${sub.totalCount}", color = c.muted, fontSize = 13.sp)
                        Icon(Ic.Chevron, c.muted, size = 14.dp)
                    }
                    Box(Modifier.padding(horizontal = 20.dp).fillMaxWidth().height(1.dp).background(c.hairline))
                }
            }
            item {
                SectionTitle("Files", Modifier.padding(start = 20.dp, end = 20.dp, top = 30.dp, bottom = 4.dp))
            }
            if (docs.isEmpty()) {
                item { Hint("No files here yet. Tap + to add some, or press and hold a file elsewhere and choose Move.") }
            }
            items(docs, key = { it.relPath }) { d ->
                DocRow(d, nav, showFolder = false)
                Box(Modifier.padding(horizontal = 20.dp).fillMaxWidth().height(1.dp).background(c.hairline))
            }
        }
        RoundButton(
            Ic.Plus, "Add to this folder", { nav.add(rel) },
            Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(end = 20.dp, bottom = 26.dp),
        )

        Sheet(visible = menu, onDismiss = { menu = false }) {
            Text(folder.name, color = c.ink, fontFamily = Literata, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, modifier = Modifier.padding(bottom = 6.dp))
            SheetRow(Ic.Pin, if (folder.pinned) "Unpin" else "Pin to the top", "Pinned folders come first on the home screen") {
                menu = false
                nav.run { Library.setFolderPinned(rel, !folder.pinned) }
            }
            SheetRow(Ic.NewFolder, "New folder inside") { menu = false; nav.add(rel) }
            SheetRow(Ic.File, "Rename") { menu = false; renaming = true }
            SheetRow(Ic.Folder, "Color") { menu = false; coloring = true }
            SheetRow(Ic.Trash, "Delete folder", sub = "Moves it and everything inside to Recently deleted") { menu = false; deleting = true }
        }
    }

    if (folder != null && renaming) {
        TextInputDialog(
            title = "Rename folder", initial = folder.name, confirm = "Rename",
            onDismiss = { renaming = false },
            validate = { n -> Library.nameProblem(n) ?: if (n.trim() != folder.name && state.allFolders.contains(siblingPath(rel, n.trim()))) "A folder with that name is already here" else null },
            onConfirm = { n ->
                renaming = false
                if (n != folder.name) nav.run {
                    Library.renameFolder(rel, n)
                    nav.back(); nav.open(Screen.Folder(siblingPath(rel, n)))
                }
            },
        )
    }
    if (folder != null && coloring) {
        var pick by remember { mutableIntStateOf(folder.color) }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { coloring = false },
            containerColor = c.sheet,
            title = { Text("Folder color", fontFamily = Literata, fontWeight = FontWeight.SemiBold, fontSize = 21.sp, color = c.ink) },
            text = { Column { ColorChoice(pick) { pick = it } } },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = { coloring = false; nav.run { Library.setFolderColor(rel, pick) } }) {
                    Text("Save", color = c.ink, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { coloring = false }) { Text("Cancel", color = c.muted) } },
        )
    }
    if (folder != null && deleting) {
        ConfirmDialog(
            title = "Delete “${folder.name}”?",
            body = "The folder and its ${plural(folder.totalCount, "file")} go to Recently deleted in Settings. You can restore them for 30 days.",
            confirm = "Delete",
            onDismiss = { deleting = false },
            onConfirm = {
                deleting = false
                nav.run { Library.trash(rel); nav.back(); nav.toast("Moved “${folder.name}” to Recently deleted") }
            },
        )
    }
}

fun siblingPath(rel: String, newName: String): String {
    val parent = rel.substringBeforeLast('/', "")
    return if (parent.isEmpty()) newName else "$parent/$newName"
}
