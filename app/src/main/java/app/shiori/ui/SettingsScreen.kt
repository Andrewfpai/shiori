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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.shiori.AppSettings
import app.shiori.BuildConfig
import app.shiori.data.Library
import app.shiori.data.LibraryState
import app.shiori.ui.theme.Literata
import app.shiori.ui.theme.LocalColors
import app.shiori.ui.theme.ReaderThemes

@Composable
fun SettingsScreen(state: LibraryState, settings: AppSettings, nav: Nav) {
    val c = LocalColors.current
    Box(Modifier.fillMaxSize().background(c.bg)) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 60.dp)) {
            item { Row(Modifier.statusBarsPadding().padding(start = 6.dp, top = 8.dp)) { IconButton(Ic.Back, "Back", nav.back) } }
            item {
                Text(
                    "Settings", color = c.ink, fontFamily = Literata, fontWeight = FontWeight.SemiBold,
                    fontSize = 40.sp, lineHeight = 46.sp, modifier = Modifier.padding(horizontal = 20.dp),
                )
            }
            item {
                Group("Appearance") {
                    Text("Light or dark", color = c.ink, fontSize = 16.sp, lineHeight = 22.sp)
                    Text("Auto follows your phone's setting.", color = c.muted, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 2.dp, bottom = 12.dp))
                    val modes = listOf("auto", "light", "dark")
                    Segmented(listOf("Auto", "Light", "Dark"), modes.indexOf(settings.themeMode).coerceAtLeast(0), { settings.updateTheme(modes[it]) })
                    Text("Reader page color", color = c.ink, fontSize = 16.sp, lineHeight = 22.sp, modifier = Modifier.padding(top = 24.dp))
                    Text("The same for every file. You can also change it while reading, under Aa.", color = c.muted, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 2.dp, bottom = 12.dp))
                    Segmented(ReaderThemes.map { it.label }, ReaderThemes.indexOfFirst { it.id == settings.readerTheme }.coerceAtLeast(0), {
                        settings.updateReaderTheme(ReaderThemes[it].id)
                    })
                    Text("Reading layout", color = c.ink, fontSize = 16.sp, lineHeight = 22.sp, modifier = Modifier.padding(top = 24.dp))
                    Text(
                        "How books and PDFs open. A file you set differently under Aa keeps its own layout.",
                        color = c.muted, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 2.dp, bottom = 12.dp),
                    )
                    Segmented(listOf("Book (swipe)", "Scroll"), if (settings.defaultLayout == "scroll") 1 else 0, {
                        settings.updateDefaultLayout(if (it == 1) "scroll" else "book")
                    })
                }
            }
            item {
                Group("Library") {
                    LinkRow(
                        "Recently deleted",
                        if (state.trash.isEmpty()) "Empty" else plural(state.trash.size, "item") + ", kept for 30 days",
                    ) { nav.open(Screen.Trash) }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(c.hairline))
                    LinkRow("Back up to a laptop", "Open Add from laptop, then tap Download everything on the laptop page") { nav.open(Screen.Wifi) }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(c.hairline))
                    Text("Where your files live", color = c.ink, fontSize = 16.sp, lineHeight = 22.sp, modifier = Modifier.padding(top = 18.dp))
                    Text(
                        "Documents/Shiori on this phone. Folders here are real folders, so you can also reach them with a USB cable or any file app. Shiori keeps its notes (progress, highlights) in a hidden .library folder inside.",
                        color = c.muted, fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 2.dp),
                    )
                    Text(
                        "${plural(state.docs.size, "file")} in ${plural(state.allFolders.size, "folder")}",
                        color = c.muted, fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp),
                    )
                }
            }
            item {
                Group("About") {
                    Text("Shiori ${BuildConfig.VERSION_NAME}", color = c.ink, fontSize = 16.sp, lineHeight = 22.sp)
                    Text(
                        "Shiori (栞) means bookmark: the ribbon left between the pages. Fonts: Literata and Zen Kaku Gothic New, under the SIL Open Font License.",
                        color = c.muted, fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }
    }
}

/** A row that opens another screen: a title, a line of detail under it, and a chevron. */
@Composable
private fun LinkRow(title: String, detail: String, onClick: () -> Unit) {
    val c = LocalColors.current
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, color = c.ink, fontSize = 16.sp, lineHeight = 22.sp)
            Text(detail, color = c.muted, fontSize = 13.sp, lineHeight = 18.sp)
        }
        Icon(Ic.Chevron, c.muted, size = 16.dp)
    }
}

@Composable
private fun Group(title: String, content: @Composable () -> Unit) {
    val c = LocalColors.current
    Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 34.dp)) {
        Text(title.uppercase(), color = c.muted, fontSize = 12.sp, letterSpacing = 1.4.sp, fontWeight = FontWeight.Medium)
        Box(Modifier.padding(top = 8.dp, bottom = 14.dp).fillMaxWidth().height(1.dp).background(c.ink))
        content()
    }
}

@Composable
fun TrashScreen(state: LibraryState, nav: Nav) {
    val c = LocalColors.current
    var confirmEmpty by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().background(c.bg)) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 60.dp)) {
            item {
                Row(
                    Modifier.fillMaxWidth().statusBarsPadding().padding(start = 6.dp, end = 12.dp, top = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(Ic.Back, "Back", nav.back)
                    if (state.trash.isNotEmpty()) {
                        Text(
                            "Empty now", color = c.ink, fontSize = 14.sp, fontWeight = FontWeight.Medium,
                            modifier = Modifier.clickable { confirmEmpty = true }.padding(12.dp),
                        )
                    }
                }
            }
            item {
                Column(Modifier.padding(horizontal = 20.dp)) {
                    Text(
                        "Recently deleted", color = c.ink, fontFamily = Literata, fontWeight = FontWeight.SemiBold,
                        fontSize = 36.sp, lineHeight = 42.sp,
                    )
                    Text(
                        "Deleted files and folders stay here for 30 days, then they are removed for good.",
                        color = c.muted, fontSize = 14.sp, lineHeight = 21.sp, modifier = Modifier.padding(top = 8.dp, bottom = 16.dp),
                    )
                }
            }
            if (state.trash.isEmpty()) item { Hint("Nothing here.") }
            items(state.trash, key = { it.id }) { item ->
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Icon(if (item.isDir) Ic.Folder else Ic.File, c.muted, size = 22.dp)
                    Column(Modifier.weight(1f)) {
                        Text(item.name, color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val from = item.originalPath.substringBeforeLast('/', "").ifEmpty { "Library" }
                        Text("From $from, deleted ${relativeTime(item.trashedAt).lowercase()}", color = c.muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text(
                        "Restore", color = c.ink, fontSize = 14.sp, fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .background(c.track, RoundedCornerShape(18.dp))
                            .clickable { nav.run { Library.restore(item.id); nav.toast("Restored “${item.name}”") } }
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                    )
                }
                Box(Modifier.padding(horizontal = 20.dp).fillMaxWidth().height(1.dp).background(c.hairline))
            }
        }
    }
    if (confirmEmpty) {
        ConfirmDialog(
            title = "Empty Recently deleted?",
            body = "${plural(state.trash.size, "item")} will be removed from this phone for good. Their highlights go too.",
            confirm = "Empty",
            onDismiss = { confirmEmpty = false },
            onConfirm = { confirmEmpty = false; nav.run { Library.emptyTrash(); nav.toast("Recently deleted is empty") } },
        )
    }
}
