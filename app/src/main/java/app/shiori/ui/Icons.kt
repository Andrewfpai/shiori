package app.shiori.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Thin line icons drawn on a 24-unit grid, to match the mockup. */
enum class Ic { Search, Sliders, Gear, Palette, Select, Grid, Shelves, Plus, Back, Bookmark, Dots, Check, Close, Share, Folder, NewFolder, Laptop, File, Trash, Chevron, Pin, Wifi }

@Composable
fun Icon(ic: Ic, tint: Color, modifier: Modifier = Modifier, size: Dp = 22.dp, stroke: Float = 1.6f, filled: Boolean = false) {
    Canvas(modifier.size(size)) {
        val u = this.size.minDimension / 24f
        val st = Stroke(width = stroke * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun pt(x: Float, y: Float) = Offset(x * u, y * u)
        fun line(x1: Float, y1: Float, x2: Float, y2: Float) =
            drawLine(tint, pt(x1, y1), pt(x2, y2), stroke * u, StrokeCap.Round)
        fun path(fill: Boolean = false, block: Path.() -> Unit) {
            val p = Path().apply(block)
            drawPath(p, tint, style = if (fill) Fill else st)
        }
        fun Path.m(x: Float, y: Float) = moveTo(x * u, y * u)
        fun Path.l(x: Float, y: Float) = lineTo(x * u, y * u)
        when (ic) {
            Ic.Search -> {
                drawCircle(tint, 7 * u, pt(11f, 11f), style = st); line(20f, 20f, 16.5f, 16.5f)
            }
            Ic.Sliders -> {
                line(4f, 7f, 14f, 7f); line(18f, 7f, 20f, 7f); line(4f, 17f, 8f, 17f); line(12f, 17f, 20f, 17f)
                drawCircle(tint, 2 * u, pt(16f, 7f), style = st); drawCircle(tint, 2 * u, pt(10f, 17f), style = st)
            }
            Ic.Gear -> {
                drawCircle(tint, 3f * u, pt(12f, 12f), style = st)
                drawCircle(tint, 6.6f * u, pt(12f, 12f), style = st)
                for (k in 0 until 8) {
                    val a = Math.toRadians(k * 45.0)
                    val cx = 12f + kotlin.math.cos(a).toFloat(); val cy = 12f + kotlin.math.sin(a).toFloat()
                    drawLine(
                        tint, pt(12f + 6.6f * (cx - 12f), 12f + 6.6f * (cy - 12f)), pt(12f + 9.4f * (cx - 12f), 12f + 9.4f * (cy - 12f)),
                        strokeWidth = 2.6f * u, cap = StrokeCap.Round,
                    )
                }
            }
            Ic.Palette -> {
                drawCircle(tint, 8.5f * u, pt(12f, 12f), style = st)
                drawCircle(tint, 1.4f * u, pt(8.5f, 9.5f)); drawCircle(tint, 1.4f * u, pt(12f, 7.8f))
                drawCircle(tint, 1.4f * u, pt(15.5f, 9.5f)); drawCircle(tint, 1.4f * u, pt(15.2f, 13.8f))
            }
            Ic.Select -> {
                drawCircle(tint, 8.5f * u, pt(12f, 12f), style = st)
                path { m(8f, 12.2f); l(10.8f, 15f); l(16f, 9.5f) }
            }
            Ic.Grid -> listOf(4f to 4f, 13.5f to 4f, 4f to 13.5f, 13.5f to 13.5f).forEach { (x, y) ->
                path { m(x, y); l(x + 6.5f, y); l(x + 6.5f, y + 6.5f); l(x, y + 6.5f); close() }
            }
            Ic.Shelves -> {
                line(3.5f, 11f, 20.5f, 11f); line(3.5f, 20f, 20.5f, 20f)
                line(7f, 4.5f, 7f, 11f); line(10.5f, 5.5f, 10.5f, 11f); line(15f, 4.5f, 17f, 11f)
                line(7f, 14f, 7f, 20f); line(11f, 13.5f, 11f, 20f)
            }
            Ic.Plus -> { line(12f, 5f, 12f, 19f); line(5f, 12f, 19f, 12f) }
            Ic.Back -> { line(19f, 12f, 5f, 12f); path { m(11f, 6f); l(5f, 12f); l(11f, 18f) } }
            Ic.Chevron -> path { m(9f, 5f); l(16f, 12f); l(9f, 19f) }
            Ic.Bookmark -> path(fill = filled) { m(6f, 3.5f); l(18f, 3.5f); l(18f, 20.5f); l(12f, 16f); l(6f, 20.5f); close() }
            Ic.Dots -> listOf(5f, 12f, 19f).forEach { drawCircle(tint, 1.7f * u, pt(it, 12f)) }
            Ic.Check -> path { m(5f, 12f); l(10f, 17f); l(19f, 7f) }
            Ic.Close -> { line(6f, 6f, 18f, 18f); line(18f, 6f, 6f, 18f) }
            Ic.Share -> { line(12f, 15f, 12f, 4f); path { m(7f, 9f); l(12f, 4f); l(17f, 9f) }; path { m(5f, 14f); l(5f, 19f); l(19f, 19f); l(19f, 14f) } }
            Ic.Folder, Ic.NewFolder -> {
                path { m(3f, 7f); l(3f, 18f); l(21f, 18f); l(21f, 8.5f); l(11.5f, 8.5f); l(9.5f, 6f); l(3f, 6f); close() }
                if (ic == Ic.NewFolder) { line(12f, 11f, 12f, 16f); line(9.5f, 13.5f, 14.5f, 13.5f) }
            }
            Ic.Laptop -> {
                drawRoundRect(tint, pt(4f, 5f), Size(16 * u, 11 * u), androidx.compose.ui.geometry.CornerRadius(1.5f * u), style = st)
                line(2f, 19f, 22f, 19f)
            }
            Ic.File -> {
                path { m(14f, 3f); l(7f, 3f); l(5f, 5f); l(5f, 21f); l(19f, 21f); l(19f, 8f); close() }
                path { m(14f, 3f); l(14f, 8f); l(19f, 8f) }
                line(12f, 12f, 12f, 18f); line(9f, 15f, 15f, 15f)
            }
            Ic.Trash -> {
                line(4f, 7f, 20f, 7f); path { m(6f, 7f); l(7f, 20f); l(17f, 20f); l(18f, 7f) }
                path { m(9f, 7f); l(9f, 4f); l(15f, 4f); l(15f, 7f) }
            }
            Ic.Pin -> path(fill = filled) { m(9f, 3f); l(15f, 3f); l(14f, 9f); l(17f, 12f); l(7f, 12f); l(10f, 9f); close() }.also { line(12f, 12f, 12f, 21f) }
            Ic.Wifi -> {
                drawArcLine(tint, u, 9f, st); drawArcLine(tint, u, 5.5f, st)
                drawCircle(tint, 1.4f * u, pt(12f, 18f))
            }
        }
    }
}

private fun DrawScope.drawArcLine(tint: Color, u: Float, r: Float, st: Stroke) {
    drawArc(
        tint, startAngle = 225f, sweepAngle = 90f, useCenter = false,
        topLeft = Offset((12 - r) * u, (18 - r) * u), size = Size(2 * r * u, 2 * r * u), style = st,
    )
}
