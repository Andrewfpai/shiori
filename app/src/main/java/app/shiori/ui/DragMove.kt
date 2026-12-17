package app.shiori.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.shiori.data.Doc
import app.shiori.data.Library
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.roundToInt

/**
 * A file being carried to a folder: press and hold a cover or row, then drag it onto a folder.
 * Letting go without moving opens the file's actions instead, as a press and hold always has.
 */
@Stable
class DocDrag {
    var doc by mutableStateOf<Doc?>(null)
        private set
    /** Where the finger is, in the window's coordinates. */
    var pointer by mutableStateOf(Offset.Zero)
    internal var start = Offset.Zero
    internal var grab = Offset.Zero
    internal var size = IntSize.Zero
    /** Every folder on screen that takes a drop, by its path ("" for the top of the library), and where it is. */
    internal val targets = mutableStateMapOf<String, Rect>()

    /** The folder under the finger, unless it's where the file already is. */
    val hovered: String?
        get() {
            val d = doc ?: return null
            return targets.entries.firstOrNull { it.value.contains(pointer) }?.key?.takeIf { it != d.folder }
        }

    internal fun begin(d: Doc, at: Offset, grab: Offset, size: IntSize) {
        this.grab = grab; this.size = size; start = at; pointer = at; doc = d
    }

    internal fun clear() { doc = null }
}

val LocalDocDrag = staticCompositionLocalOf<DocDrag?> { null }

/** Files picked to move or delete together. While any are picked, a tap picks or unpicks a file instead of opening it. */
@Stable
class DocSelection {
    val paths = androidx.compose.runtime.mutableStateListOf<String>()
    val active: Boolean get() = paths.isNotEmpty()
    operator fun contains(rel: String) = rel in paths
    fun toggle(rel: String) { if (rel in paths) paths.remove(rel) else paths.add(rel) }
    fun clear() = paths.clear()
}

val LocalDocSelection = staticCompositionLocalOf<DocSelection?> { null }

/**
 * Lets files inside [content] be dragged onto folders. Draws the carried cover above everything and
 * scrolls [list] when the finger nears its top or bottom edge, so far-off folders can be reached.
 */
@Composable
fun DragLayer(nav: Nav, list: LazyListState?, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val drag = remember { DocDrag() }
    val density = LocalDensity.current
    var origin by remember { mutableStateOf(Offset.Zero) }
    var height by remember { mutableFloatStateOf(0f) }
    val dragging = drag.doc != null

    LaunchedEffect(dragging, list) {
        if (!dragging || list == null) return@LaunchedEffect
        val edge = with(density) { 110.dp.toPx() }
        val fastest = with(density) { 14.dp.toPx() }
        while (true) {
            withFrameNanos { }
            val y = drag.pointer.y - origin.y
            val speed = when {
                y < edge -> -fastest * (edge - y) / edge
                y > height - edge -> fastest * (y - (height - edge)) / edge
                else -> 0f
            }
            if (speed != 0f) list.dispatchRawDelta(speed)
        }
    }

    CompositionLocalProvider(LocalDocDrag provides drag) {
        Box(
            modifier
                .onGloballyPositioned { origin = it.positionInRoot(); height = it.size.height.toFloat() }
                .pointerInput(drag) {
                    // Once a drag has begun, this layer follows the finger, whatever is under it, until it lifts.
                    awaitPointerEventScope {
                        while (true) {
                            val e = awaitPointerEvent(PointerEventPass.Initial)
                            val d = drag.doc ?: continue
                            val ch = e.changes.firstOrNull() ?: continue
                            drag.pointer = origin + ch.position
                            val lifted = !ch.pressed
                            e.changes.forEach { it.consume() }
                            if (lifted) {
                                val moved = (drag.pointer - drag.start).getDistance() > viewConfiguration.touchSlop * 2
                                val target = drag.hovered
                                drag.clear()
                                when {
                                    !moved -> nav.docActions(d)
                                    target != null -> nav.run {
                                        Library.moveDoc(d.relPath, target)
                                        nav.toast("Moved to " + target.ifEmpty { "Library" }.substringAfterLast('/'))
                                    }
                                }
                            }
                        }
                    }
                },
        ) {
            content()
            drag.doc?.let { d ->
                val w = with(density) { drag.size.width.toDp() }
                val h = with(density) { drag.size.height.toDp() }
                Cover(
                    d, w, h,
                    Modifier
                        .offset {
                            val p = drag.pointer - drag.grab - origin
                            IntOffset(p.x.roundToInt(), p.y.roundToInt())
                        }
                        .graphicsLayer { scaleX = 1.08f; scaleY = 1.08f; rotationZ = -3f; alpha = 0.94f; shadowElevation = 18f },
                )
            }
        }
    }
}

/** Marks a folder that takes dropped files. */
fun Modifier.dropTarget(rel: String): Modifier = composed {
    val drag = LocalDocDrag.current ?: return@composed this
    DisposableEffect(drag, rel) { onDispose { drag.targets.remove(rel) } }
    onGloballyPositioned { drag.targets[rel] = it.boundsInRoot() }
}

/** Tap to open a file; press and hold for its actions, or hold and drag it onto a folder. */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.docClick(d: Doc, nav: Nav): Modifier = composed {
    val selection = LocalDocSelection.current
    if (selection != null && selection.active) {
        return@composed combinedClickable(onClick = { selection.toggle(d.relPath) }, onLongClick = { selection.toggle(d.relPath) })
    }
    val drag = LocalDocDrag.current
    if (drag == null) {
        return@composed combinedClickable(onClick = { nav.open(Screen.Reader(d.relPath)) }, onLongClick = { nav.docActions(d) })
    }
    val haptics = LocalHapticFeedback.current
    val doc by rememberUpdatedState(d)
    var coords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    onGloballyPositioned { coords = it }.pointerInput(drag) {
        awaitEachGesture {
            val down = awaitFirstDown()
            var tapped = false
            val settled = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                while (true) {
                    val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    if (ch.changedToUp()) {
                        if (!ch.isConsumed) { tapped = true; ch.consume() }
                        break
                    }
                    // A scroll or a quick swipe: leave it to the list.
                    if (ch.isConsumed || (ch.position - down.position).getDistance() > viewConfiguration.touchSlop) break
                }
                true
            }
            if (settled != null) {
                if (tapped) nav.open(Screen.Reader(doc.relPath))
                return@awaitEachGesture
            }
            val c = coords ?: return@awaitEachGesture
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            drag.begin(doc, c.localToRoot(down.position), down.position, c.size)
        }
    }
}
