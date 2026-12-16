package app.shiori.ui

import android.content.Intent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.shiori.data.Doc
import app.shiori.data.DocKind
import app.shiori.data.Highlight
import app.shiori.data.Library
import app.shiori.data.LibraryState
import app.shiori.ui.theme.Literata
import app.shiori.ui.theme.LocalColors
import app.shiori.ui.theme.ZenKaku

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HighlightsScreen(state: LibraryState, nav: Nav) {
    val c = LocalColors.current
    val context = LocalContext.current
    var filter by rememberSaveable { mutableStateOf("All") }
    var editing by remember { mutableStateOf<Highlight?>(null) }

    val byDoc = remember(state.highlights, state.docs) {
        val docs = state.docs.associateBy { it.relPath }
        state.highlights.groupBy { it.docPath }
            .mapNotNull { (path, list) -> docs[path]?.let { it to list.sortedBy { h -> h.page } } }
            .sortedByDescending { (_, list) -> list.maxOf { it.created } }
    }
    val chips = remember(byDoc) { listOf("All") + byDoc.map { it.first.topFolder.ifEmpty { "Library" } }.distinct().sorted() }
    val active = if (filter in chips) filter else "All"
    val shown = byDoc.filter { active == "All" || it.first.topFolder.ifEmpty { "Library" } == active }
    val count = shown.sumOf { it.second.size }

    Box(Modifier.fillMaxSize().background(c.bg)) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 130.dp)) {
            item {
                Row(
                    Modifier.fillMaxWidth().statusBarsPadding().padding(start = 10.dp, end = 10.dp, top = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    IconButton(Ic.Sliders, "Settings", { nav.open(Screen.Settings) })
                    IconButton(Ic.Share, "Share highlights", {
                        if (count == 0) nav.toast("No highlights to share yet")
                        else {
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, "Highlights from Shiori")
                                putExtra(Intent.EXTRA_TEXT, exportText(shown))
                            }
                            context.startActivity(Intent.createChooser(send, "Share highlights"))
                        }
                    })
                }
            }
            item {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        "${plural(count, "highlight")} in ${plural(shown.size, "file")}",
                        color = c.muted, fontSize = 14.sp,
                    )
                    Text(
                        "Highlights", color = c.ink, fontFamily = Literata, fontWeight = FontWeight.SemiBold,
                        fontSize = 52.sp, lineHeight = 57.sp, letterSpacing = (-1.3).sp,
                    )
                }
            }
            if (byDoc.isEmpty()) {
                item {
                    Column(Modifier.padding(horizontal = 32.dp, vertical = 36.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            "Nothing highlighted yet",
                            color = c.ink, fontFamily = Literata, fontWeight = FontWeight.SemiBold, fontSize = 20.sp,
                        )
                        Text(
                            "In the reader, press and hold a paragraph and pick a color. For a PDF, open … and choose Save a quote. Every highlight is kept here with its file and page.",
                            color = c.muted, fontSize = 14.sp, lineHeight = 21.sp,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            modifier = Modifier.padding(top = 10.dp),
                        )
                    }
                }
                return@LazyColumn
            }
            item {
                LazyRow(
                    Modifier.padding(top = 22.dp),
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(chips) { label ->
                        val on = label == active
                        Box(
                            Modifier
                                .height(40.dp)
                                .background(if (on) c.ink else Color.Transparent, RoundedCornerShape(20.dp))
                                .border(1.dp, if (on) c.ink else c.progressTrack, RoundedCornerShape(20.dp))
                                .clickable { filter = label }
                                .padding(horizontal = 16.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(label, color = if (on) c.bg else c.ink, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
            shown.forEach { (doc, list) ->
                item(key = "g:" + doc.relPath) {
                    Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 30.dp)) {
                        Box(Modifier.fillMaxWidth().height(1.dp).background(c.hairline))
                        Row(
                            Modifier.padding(top = 22.dp).clickable { nav.open(Screen.Reader(doc.relPath)) },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Cover(doc, 36.dp, 48.dp, showTitle = false)
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(doc.title, color = c.ink, fontFamily = Literata, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, lineHeight = 22.sp)
                                Text("${doc.folder.ifEmpty { "Library" }}, ${plural(list.size, "highlight")}", color = c.muted, fontSize = 13.sp)
                            }
                        }
                    }
                }
                items(list, key = { it.id }) { h ->
                    QuoteItem(h, doc, Modifier.combinedClickable(
                        onClick = { nav.open(Screen.Reader(doc.relPath, h.page)) },
                        onLongClick = { editing = h },
                    ))
                }
            }
        }
        NavPill(onLibrary = false, goLibrary = { nav.tab(Screen.Home) }, goHighlights = {}, onAdd = { nav.add("") })
    }

    editing?.let { h ->
        TextInputDialog(
            title = "Note for this highlight",
            initial = h.note,
            confirm = "Save",
            label = "Note",
            onDismiss = { editing = null },
            validate = { null },
            onConfirm = { note -> editing = null; nav.run { Library.updateHighlight(h.id, note = note) } },
            extra = {
                Text(
                    "Delete highlight",
                    color = c.muted,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .padding(top = 12.dp)
                        .clickable { editing = null; nav.run { Library.deleteHighlight(h.id); nav.toast("Highlight deleted") } }
                        .padding(vertical = 10.dp),
                )
            },
        )
    }
}

@Composable
private fun QuoteItem(h: Highlight, doc: Doc, modifier: Modifier) {
    val c = LocalColors.current
    val hl = c.highlights[h.color.coerceIn(0, c.highlights.lastIndex)]
    Column(modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 20.dp)) {
        Text(
            buildAnnotatedString { withStyle(SpanStyle(background = hl)) { append(h.text) } },
            color = c.ink, fontFamily = Literata, fontSize = 17.sp, lineHeight = 30.sp,
        )
        if (h.note.isNotBlank()) {
            Text(
                h.note, color = c.muted, fontFamily = Literata, fontStyle = FontStyle.Italic,
                fontSize = 14.sp, lineHeight = 21.sp, modifier = Modifier.padding(top = 10.dp),
            )
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("${pageWord(doc)} ${h.page + 1}, ${relativeTime(h.created)}", color = c.muted, fontSize = 13.sp, fontFamily = ZenKaku)
            Text("Open page", color = c.ink, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }
    }
}

fun pageWord(doc: Doc) = if (doc.kind == DocKind.TEXT) "Paragraph" else "Page"

private fun exportText(groups: List<Pair<Doc, List<Highlight>>>): String = buildString {
    for ((doc, list) in groups) {
        append(doc.title).append('\n')
        for (h in list) {
            append("“").append(h.text).append("” (").append(pageWord(doc).lowercase()).append(' ').append(h.page + 1).append(")\n")
            if (h.note.isNotBlank()) append("  Note: ").append(h.note).append('\n')
        }
        append('\n')
    }
}.trim()
