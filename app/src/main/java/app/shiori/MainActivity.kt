package app.shiori

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.shiori.data.Doc
import app.shiori.data.Library
import app.shiori.ui.ColorChoice
import app.shiori.ui.ConfirmDialog
import app.shiori.ui.FolderPickerDialog
import app.shiori.ui.FolderScreen
import app.shiori.ui.HighlightsScreen
import app.shiori.ui.HomeScreen
import app.shiori.ui.Ic
import app.shiori.ui.Nav
import app.shiori.ui.Screen
import app.shiori.ui.SettingsScreen
import app.shiori.ui.Sheet
import app.shiori.ui.SheetRow
import app.shiori.ui.TextInputDialog
import app.shiori.ui.Toast
import app.shiori.ui.TrashScreen
import app.shiori.ui.WifiScreen
import app.shiori.ui.plural
import app.shiori.ui.reader.ReaderScreen
import app.shiori.ui.reader.openExternally
import app.shiori.ui.theme.DarkColors
import app.shiori.ui.theme.LightColors
import app.shiori.ui.theme.Literata
import app.shiori.ui.theme.LocalColors
import app.shiori.ui.theme.ShioriTheme
import app.shiori.ui.theme.isDarkFor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private lateinit var settings: AppSettings

    /** A file another app asked Shiori to open, waiting until the library is ready. */
    private val incoming = mutableStateOf<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settings = AppSettings(applicationContext)
        if (savedInstanceState == null) incoming.value = viewedFile(intent)
        setContent {
            val dark = isDarkFor(settings.themeMode)
            DisposableEffect(dark) {
                val bg = (if (dark) DarkColors.bg else LightColors.bg).toArgb()
                val style = if (dark) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                else SystemBarStyle.light(android.graphics.Color.TRANSPARENT, bg)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                window.decorView.setBackgroundColor(bg)
                onDispose {}
            }
            ShioriTheme(dark) {
                StorageGate { ShioriApp(settings, incoming.value) { incoming.value = null } }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        viewedFile(intent)?.let { incoming.value = it }
    }

    private fun viewedFile(intent: Intent?): Uri? = intent?.takeIf { it.action == Intent.ACTION_VIEW }?.data
}

// ---------- storage permission ----------

private fun hasStorageAccess(context: android.content.Context): Boolean =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        Environment.isExternalStorageManager()
    } else {
        ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
    }

@Composable
private fun StorageGate(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val c = LocalColors.current
    var granted by remember { mutableStateOf(hasStorageAccess(context)) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) granted = hasStorageAccess(context) }
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs) }
    }
    val legacy = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        granted = hasStorageAccess(context)
    }
    if (granted) {
        content()
        return
    }
    Box(Modifier.fillMaxSize().background(c.bg).padding(32.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.size(14.dp, 40.dp).background(app.shiori.ui.theme.Ribbon, app.shiori.ui.CoverShape))
            Spacer(Modifier.height(8.dp))
            Text("Welcome to Shiori", color = c.ink, fontFamily = Literata, fontWeight = FontWeight.SemiBold, fontSize = 30.sp)
            Text(
                "Shiori keeps your library as real folders in Documents/Shiori on this phone, so your files stay yours and you can reach them from a computer too.\n\nTo do that, Android asks you to allow Shiori to manage files.",
                color = c.muted, fontSize = 15.sp, lineHeight = 22.sp, textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "Allow access",
                color = c.onPill, fontSize = 16.sp, fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .background(c.pill, RoundedCornerShape(26.dp))
                    .clickable {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            val pkg = Uri.parse("package:" + context.packageName)
                            try {
                                context.startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, pkg))
                            } catch (e: Exception) {
                                context.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
                            }
                        } else {
                            legacy.launch(arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE))
                        }
                    }
                    .padding(horizontal = 28.dp, vertical = 14.dp),
            )
            Text("Turn on “Allow access to manage all files”, then come back.", color = c.faint, fontSize = 13.sp, textAlign = TextAlign.Center)
        }
    }
}

// ---------- the app ----------

@Composable
private fun ShioriApp(settings: AppSettings, incoming: Uri?, onIncomingHandled: () -> Unit) {
    val context = LocalContext.current
    val c = LocalColors.current
    val scope = rememberCoroutineScope()
    val state by Library.state.collectAsState()

    var stack by remember { mutableStateOf(listOf<Screen>(Screen.Home)) }
    var toast by remember { mutableStateOf<String?>(null) }
    var toastId by remember { mutableIntStateOf(0) }
    var addTarget by remember { mutableStateOf<String?>(null) }
    var newFolderIn by remember { mutableStateOf<String?>(null) }
    var actionsFor by remember { mutableStateOf<Doc?>(null) }
    var renaming by remember { mutableStateOf<Doc?>(null) }
    var coloring by remember { mutableStateOf<Doc?>(null) }
    val selection = remember { app.shiori.ui.DocSelection() }
    var movingMany by remember { mutableStateOf(false) }
    var deletingMany by remember { mutableStateOf(false) }
    var moving by remember { mutableStateOf<Doc?>(null) }
    var deleting by remember { mutableStateOf<Doc?>(null) }
    var pendingFolder by remember { mutableStateOf("") }

    fun showToast(msg: String) { toast = msg; toastId++ }
    LaunchedEffect(toastId) { if (toast != null) { delay(2600); toast = null } }
    LaunchedEffect(Unit) { Library.load() }
    LaunchedEffect(incoming, state.ready) {
        // Opened from a file manager: copy the file into the library (or find it there) and open it.
        val uri = incoming ?: return@LaunchedEffect
        if (!state.ready) return@LaunchedEffect
        // Clearing the request restarts this effect, so the copy runs in the screen's own scope.
        onIncomingHandled()
        scope.launch {
            try {
                val rel = Library.resolveIncoming(context.contentResolver, uri)
                stack = listOf(Screen.Home, Screen.Reader(rel))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                showToast("Shiori couldn't open that file")
            }
        }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        // Files may change from a USB cable or another app while Shiori is in the background.
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) scope.launch { Library.refresh() } }
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs) }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) scope.launch {
            try {
                val n = Library.importUris(context.contentResolver, uris, pendingFolder)
                showToast("Added ${plural(n, "file")}" + if (pendingFolder.isEmpty()) "" else " to ${pendingFolder.substringAfterLast('/')}")
            } catch (e: Exception) {
                showToast(e.message ?: "Could not add those files")
            }
        }
    }

    val nav = remember {
        Nav(
            open = { s -> stack = stack + s },
            tab = { s -> stack = listOf(s) },
            back = { if (stack.size > 1) stack = stack.dropLast(1) },
            toast = { showToast(it) },
            add = { folder -> addTarget = folder },
            docActions = { actionsFor = it },
            run = { block ->
                scope.launch {
                    try { block() } catch (e: Exception) { showToast(e.message ?: "Something went wrong") }
                }
            },
        )
    }
    val sheetOpen = addTarget != null || actionsFor != null
    BackHandler(enabled = stack.size > 1 && !sheetOpen) { nav.back() }
    BackHandler(enabled = selection.active && !sheetOpen) { selection.clear() }
    BackHandler(enabled = sheetOpen) { addTarget = null; actionsFor = null }
    // Picking is for the screen you started on; going elsewhere lets it go.
    LaunchedEffect(stack.last()) { selection.clear() }
    // Files that disappear (moved, deleted, renamed elsewhere) drop out of the selection.
    LaunchedEffect(state.docs) { selection.paths.retainAll { rel -> state.doc(rel) != null } }

    androidx.compose.runtime.CompositionLocalProvider(app.shiori.ui.LocalDocSelection provides selection) {
    Box(Modifier.fillMaxSize().background(c.bg)) {
        if (!state.ready) {
            Box(Modifier.fillMaxSize())
        } else if (state.error != null) {
            Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Text("Shiori couldn't open Documents/Shiori.\n\n${state.error}", color = c.ink, textAlign = TextAlign.Center)
            }
        } else {
            AnimatedContent(
                targetState = stack.last(),
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "screen",
            ) { screen ->
                when (screen) {
                    Screen.Home -> HomeScreen(state, settings, nav)
                    Screen.Highlights -> HighlightsScreen(state, nav)
                    is Screen.Folder -> FolderScreen(screen.rel, state, nav)
                    is Screen.Reader -> ReaderScreen(screen.rel, screen.page, state, settings, nav)
                    Screen.Wifi -> WifiScreen(nav)
                    Screen.Settings -> SettingsScreen(state, settings, nav)
                    Screen.Trash -> TrashScreen(state, nav)
                }
            }
        }

        // Add sheet
        Sheet(visible = addTarget != null, onDismiss = { addTarget = null }) {
            val target = addTarget ?: ""
            Text(
                if (target.isEmpty()) "Add to Shiori" else "Add to ${target.substringAfterLast('/')}",
                color = c.ink, fontFamily = Literata, fontWeight = FontWeight.SemiBold, fontSize = 20.sp,
                modifier = Modifier.padding(bottom = 8.dp),
            )
            SheetRow(Ic.File, "Choose files on this phone", "Pick one or many, from any app") {
                pendingFolder = target; addTarget = null
                picker.launch(arrayOf("*/*"))
            }
            SheetRow(Ic.Laptop, "Add from laptop", "Drag files in from a browser over Wi-Fi") {
                addTarget = null; nav.open(Screen.Wifi)
            }
            SheetRow(Ic.NewFolder, "New folder", "A real folder in Documents/Shiori") {
                newFolderIn = target; addTarget = null
            }
        }

        // File actions sheet
        Sheet(visible = actionsFor != null, onDismiss = { actionsFor = null }) {
            val d = actionsFor
            if (d != null) {
                val live = state.doc(d.relPath) ?: d
                Text(live.title, color = c.ink, fontFamily = Literata, fontWeight = FontWeight.SemiBold, fontSize = 19.sp, lineHeight = 24.sp)
                Text(live.folder.ifEmpty { "Library" }, color = c.muted, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp, bottom = 6.dp))
                SheetRow(Ic.Select, "Select", "Pick more files to move or delete together") {
                    actionsFor = null; selection.toggle(live.relPath)
                }
                SheetRow(Ic.Pin, if (live.meta.pinned) "Unpin" else "Pin to the top") {
                    actionsFor = null; nav.run { Library.setPinned(live.relPath, !live.meta.pinned) }
                }
                SheetRow(Ic.Check, if (live.isFinished) "Mark as not finished" else "Mark as finished") {
                    actionsFor = null; nav.run { Library.setFinished(live.relPath, !live.isFinished) }
                }
                SheetRow(Ic.File, "Rename") { actionsFor = null; renaming = live }
                SheetRow(Ic.Palette, "Color", "The color of its cover") { actionsFor = null; coloring = live }
                SheetRow(Ic.Folder, "Move to folder") { actionsFor = null; moving = live }
                SheetRow(Ic.Share, "Open in another app") { actionsFor = null; openExternally(context, live, nav.toast) }
                SheetRow(Ic.Trash, "Delete", "Moves it to Recently deleted") { actionsFor = null; deleting = live }
            }
        }

        if (selection.active) {
            SelectionBar(
                count = selection.paths.size,
                onClose = { selection.clear() },
                onMove = { movingMany = true },
                onDelete = { deletingMany = true },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }

        Toast(toast)
    }
    }

    newFolderIn?.let { parent ->
        var color by remember { mutableIntStateOf(0) }
        TextInputDialog(
            title = if (parent.isEmpty()) "New folder" else "New folder in ${parent.substringAfterLast('/')}",
            initial = "",
            confirm = "Create folder",
            onDismiss = { newFolderIn = null },
            validate = { n ->
                Library.nameProblem(n) ?: run {
                    val path = if (parent.isEmpty()) n.trim() else "$parent/${n.trim()}"
                    if (state.allFolders.any { it.equals(path, ignoreCase = true) }) "A folder with that name is already here" else null
                }
            },
            onConfirm = { name ->
                newFolderIn = null
                nav.run {
                    val rel = Library.createFolder(parent, name, color)
                    showToast("Created folder $name")
                    nav.open(Screen.Folder(rel))
                }
            },
            extra = { ColorChoice(color) { color = it } },
        )
    }
    renaming?.let { d ->
        TextInputDialog(
            title = "Rename file", initial = d.fileName.substringBeforeLast('.'), confirm = "Rename",
            onDismiss = { renaming = null },
            validate = { Library.nameProblem(it) },
            onConfirm = { n -> renaming = null; nav.run { Library.renameDoc(d.relPath, n) } },
        )
    }
    if (movingMany) {
        val picked = selection.paths.toList()
        val n = picked.size
        FolderPickerDialog(
            title = "Move ${plural(n, "file")}",
            folders = state.allFolders,
            current = state.doc(picked.firstOrNull() ?: "")?.folder ?: "",
            onDismiss = { movingMany = false },
        ) { dest ->
            movingMany = false
            nav.run {
                var moved = 0
                for (rel in picked) {
                    val d = state.doc(rel) ?: continue
                    if (d.folder != dest) { Library.moveDoc(rel, dest); moved++ }
                }
                selection.clear()
                showToast(if (moved == 0) "Already there" else "Moved ${plural(moved, "file")} to " + dest.ifEmpty { "Library" }.substringAfterLast('/'))
            }
        }
    }
    if (deletingMany) {
        val picked = selection.paths.toList()
        ConfirmDialog(
            title = "Delete ${plural(picked.size, "file")}?",
            body = "They go to Recently deleted in Settings, where you can restore them for 30 days.",
            confirm = "Delete",
            onDismiss = { deletingMany = false },
        ) {
            deletingMany = false
            nav.run {
                for (rel in picked) if (state.doc(rel) != null) Library.trash(rel)
                selection.clear()
                showToast("Moved ${plural(picked.size, "file")} to Recently deleted")
            }
        }
    }
    coloring?.let { d ->
        var pick by remember(d.relPath) { mutableIntStateOf(d.meta.color) }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { coloring = null },
            containerColor = c.sheet,
            title = { Text("Cover color", fontFamily = Literata, fontWeight = FontWeight.SemiBold, fontSize = 21.sp, color = c.ink) },
            text = { Column { ColorChoice(pick, noneLabel = "White", noneFill = c.pageCover) { pick = it } } },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = { coloring = null; nav.run { Library.setDocColor(d.relPath, pick) } }) {
                    Text("Save", color = c.ink, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { coloring = null }) { Text("Cancel", color = c.muted) } },
        )
    }
    moving?.let { d ->
        FolderPickerDialog(
            title = "Move “${d.title}”", folders = state.allFolders, current = d.folder,
            onDismiss = { moving = null },
        ) { dest ->
            moving = null
            nav.run { Library.moveDoc(d.relPath, dest); showToast("Moved to " + dest.ifEmpty { "Library" }.substringAfterLast('/')) }
        }
    }
    deleting?.let { d ->
        ConfirmDialog(
            title = "Delete “${d.title}”?",
            body = "It goes to Recently deleted in Settings, where you can restore it for 30 days.",
            confirm = "Delete",
            onDismiss = { deleting = null },
        ) {
            deleting = null
            nav.run {
                Library.trash(d.relPath)
                stack = stack.filterNot { it is Screen.Reader && it.rel == d.relPath }.ifEmpty { listOf(Screen.Home) }
                showToast("Moved to Recently deleted")
            }
        }
    }
}

/** Shown while files are picked: how many, and what to do with them. Sits over the tab bar. */
@Composable
private fun SelectionBar(count: Int, onClose: () -> Unit, onMove: () -> Unit, onDelete: () -> Unit, modifier: Modifier = Modifier) {
    val c = LocalColors.current
    androidx.compose.foundation.layout.Row(
        modifier
            .navigationBarsPadding()
            .padding(start = 16.dp, end = 16.dp, bottom = 22.dp)
            .fillMaxWidth()
            .height(60.dp)
            .background(c.pill, RoundedCornerShape(30.dp))
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(44.dp).clickable(onClickLabel = "Stop selecting", onClick = onClose),
            contentAlignment = Alignment.Center,
        ) { app.shiori.ui.Icon(Ic.Close, c.onPill, size = 20.dp) }
        Text("$count selected", color = c.onPill, fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f).padding(start = 4.dp))
        Text(
            "Move", color = c.onPill, fontSize = 15.sp, fontWeight = FontWeight.Medium,
            modifier = Modifier.clip(RoundedCornerShape(22.dp)).clickable(onClick = onMove).padding(horizontal = 14.dp, vertical = 12.dp),
        )
        Text(
            // Shiori red on the light bar of dark mode; a lighter red so it reads on the black bar of light mode.
            "Delete", color = if (c.isDark) app.shiori.ui.theme.Ribbon else androidx.compose.ui.graphics.Color(0xFFFF8A8A),
            fontSize = 15.sp, fontWeight = FontWeight.Medium,
            modifier = Modifier.clip(RoundedCornerShape(22.dp)).clickable(onClick = onDelete).padding(horizontal = 14.dp, vertical = 12.dp),
        )
    }
}
