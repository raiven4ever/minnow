package io.github.raiven4ever.minnow

import android.content.res.AssetManager
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.core.graphics.createBitmap
import com.caverock.androidsvg.SVG
import io.github.raiven4ever.minnow.TrainingController.Position
import kotlin.math.*

private val names = mapOf('K' to "king", 'Q' to "queen", 'R' to "rook",
    'B' to "bishop", 'N' to "knight", 'P' to "pawn")

internal fun artwork(assets: AssetManager, name: String, pixels: Int, scale: Float = 1f): ImageBitmap {
    val svg = SVG.getFromAsset(assets, "symbols/$name.svg")
    svg.setDocumentWidth(pixels.toFloat())
    svg.setDocumentHeight(pixels.toFloat())
    val bitmap = createBitmap(pixels, pixels)
    val canvas = android.graphics.Canvas(bitmap)
    canvas.scale(scale, scale, pixels / 2f, pixels / 2f)
    svg.renderToCanvas(canvas)
    return bitmap.asImageBitmap()
}

private fun pieces(assets: AssetManager, side: Int) = buildMap {
    val dark = 0xff142827.toInt()
    for ((piece, name) in names) {
        val mask = artwork(assets, "chess_$name", side, .86f).asAndroidBitmap()
        fun outlined(fill: Int, edge: Int): ImageBitmap {
            val image = createBitmap(side, side)
            val canvas = android.graphics.Canvas(image)
            val paint = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
            paint.colorFilter = PorterDuffColorFilter(edge, PorterDuff.Mode.SRC_IN)
            repeat(16) {
                val angle = it * PI.toFloat() / 8
                canvas.drawBitmap(mask, cos(angle) * side * .022f, sin(angle) * side * .022f, paint)
            }
            paint.colorFilter = PorterDuffColorFilter(fill, PorterDuff.Mode.SRC_IN)
            canvas.drawBitmap(mask, 0f, 0f, paint)
            return image.asImageBitmap()
        }
        put(piece, outlined(0xfffffff7.toInt(), dark))
        put(piece.lowercaseChar(), outlined(dark, 0xfff4f5de.toInt()))
    }
}

private fun Position.legal(i: Int) = targets and (1L shl i) != 0L
private fun Position.display(i: Int) = if (white) i else 63 - i

@Composable
internal fun ChessBoard(position: Position, modifier: Modifier, tap: (Int) -> Unit) {
    val assets = LocalContext.current.assets
    // Only a new position starts a slide. Selection and evaluation updates keep the current frame.
    var previous by remember { mutableStateOf(position.pieces) }
    val old = remember(position.pieces) { previous }
    SideEffect { previous = position.pieces }
    val move = position.last
    val slide = remember(position.pieces) {
        val animate = old != position.pieces && move != null && old[move.from] != '.' && position.arrow == null
        Animatable(if (animate) 0f else 1f)
    }
    LaunchedEffect(slide) {
        if (slide.value < 1f) slide.animateTo(1f, tween(TrainingController.SLIDE_MS))
    }
    BoxWithConstraints(modifier.fillMaxWidth().aspectRatio(1f)) {
        val pixels = (constraints.maxWidth / 8).coerceAtLeast(1)
        val icons = remember(pixels) { pieces(assets, pixels) }
        Canvas(Modifier.matchParentSize()) { drawPosition(position, icons, old, slide.value) }
        // Stable hit regions and screen reader targets, independent of piece translations.
        Column(Modifier.fillMaxSize()) {
            repeat(8) { row ->
                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.Absolute.Left) {
                    repeat(8) { column ->
                        val i = position.display(row * 8 + column)
                        val piece = position.pieces[i]
                        val color = if (piece.isUpperCase()) "white" else "black"
                        val label = if (piece == '.') "empty" else "$color ${names[piece.uppercaseChar()]}"
                        val hint = if (position.legal(i)) " legal move" else ""
                        Box(Modifier.weight(1f).fillMaxHeight()
                            .clickable { if (slide.value == 1f) tap(i) }
                            .semantics {
                                selected = position.selected == i
                                contentDescription = "${Chess.square(i)} $label$hint"
                            })
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawPosition(p: Position, icons: Map<Char, ImageBitmap>, old: String, t: Float) {
    val side = size.width / 8
    fun origin(i: Int): Offset {
        val j = p.display(i)
        return Offset(j % 8 * side, j / 8 * side)
    }
    fun draw(piece: Char, offset: Offset, opacity: Float = 1f) {
        val icon = icons[piece] ?: return
        val px = side.roundToInt()
        drawImage(icon, dstOffset = IntOffset(offset.x.roundToInt(), offset.y.roundToInt()),
            dstSize = IntSize(px, px), alpha = opacity)
    }
    val from = p.last?.from ?: -1
    val to = p.last?.to ?: -1
    val moving = t < 1f && from >= 0
    val castle = moving && old[from].uppercaseChar() == 'K' && abs(to - from) == 2
    val rook = if (castle) (from + to) / 2 else -1
    for (i in 0..63) {
        val at = origin(i)
        val square = Size(side, side)
        drawRect(if ((i + i / 8) % 2 == 0) Color(0xffedf0d8) else Color(0xff83a66b), at, square)
        if (p.legal(i)) drawRect(Color(0xafefc97a), at, square)
        else if (i == from || i == to) drawRect(Color(0x80e2e941), at, square)
        if (i == p.selected) {
            val edge = side / 20
            drawRect(Color(0xff142827), at + Offset(edge, edge),
                Size(side - 2 * edge, side - 2 * edge), style = Stroke(edge))
        }
        if (!moving || (i != to && i != rook)) draw(p.pieces[i], at)
    }
    if (moving) {
        val enPassant = old[from].uppercaseChar() == 'P' && from % 8 != to % 8 && old[to] == '.'
        val victim = if (enPassant) from / 8 * 8 + to % 8 else to
        draw(old[victim], origin(victim), ((.8f - t) / .45f).coerceIn(0f, 1f))
        fun slide(a: Int, b: Int) = draw(p.pieces[b], origin(a) * (1 - t) + origin(b) * t)
        if (castle) slide(if (to > from) from + 3 else from - 4, rook)
        slide(from, to)
    }
    p.arrow?.let { arrow ->
        val start = origin(arrow.from) + Offset(side / 2, side / 2)
        val delta = origin(arrow.to) - origin(arrow.from)
        val end = delta.getDistance()
        val neck = end - .44f * side
        val path = Path().apply {
            moveTo(0f, -.09f * side)
            lineTo(neck, -.09f * side)
            lineTo(neck, -.26f * side)
            lineTo(end, 0f)
            lineTo(neck, .26f * side)
            lineTo(neck, .09f * side)
            lineTo(0f, .09f * side)
            close()
        }
        translate(start.x, start.y) {
            rotate(atan2(delta.y, delta.x) * 180 / PI.toFloat(), Offset.Zero) {
                drawPath(path, Color(0xef007458))
                drawPath(path, Color.White, style = Stroke(side * .035f))
            }
        }
    }
}
