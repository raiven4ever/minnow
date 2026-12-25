package io.github.raiven4ever.minnow.ui.board

import android.content.res.AssetManager
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.core.graphics.createBitmap
import io.github.raiven4ever.minnow.session.TrainingController
import io.github.raiven4ever.minnow.session.TrainingController.Position
import io.github.raiven4ever.minnow.chess.Chess
import io.github.raiven4ever.minnow.ui.components.artwork
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private const val FILES = 8
private const val LAST_SQUARE = FILES * FILES - 1
private const val PIECE_SCALE = .86f
private const val OUTLINE_SAMPLES = 16
private const val OUTLINE_RADIUS = .022f
private const val DARK = 0xff142827
private const val LIGHT = 0xfffffff7
private const val RIM = 0xfff4f5de
private const val PALE_TILE = 0xffedf0d8
private const val GREEN_TILE = 0xff83a66b
private const val LEGAL = 0xafefc97a
private const val LAST_MOVE = 0x80e2e941
private const val SELECTION_WIDTH = .05f
private const val CAPTURE_END = .8f
private const val FADE_DURATION = .45f
private const val HEAD_LENGTH = .44f
private const val HEAD_RADIUS = .26f
private const val SHAFT_RADIUS = .09f
private const val ARROW_FILL = 0xef007458
private const val ARROW_BORDER = .035f

private val names = mapOf('K' to "king", 'Q' to "queen", 'R' to "rook",
    'B' to "bishop", 'N' to "knight", 'P' to "pawn")

private fun pieces(assets: AssetManager, side: Int) = buildMap {
    val dark = DARK.toInt()
    for ((piece, name) in names) {
        val mask = artwork(assets, "chess_$name", side, PIECE_SCALE).asAndroidBitmap()
        fun outlined(fill: Int, edge: Int): ImageBitmap {
            val image = createBitmap(side, side)
            val canvas = android.graphics.Canvas(image)
            val paint = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
            paint.colorFilter = PorterDuffColorFilter(edge, PorterDuff.Mode.SRC_IN)
            repeat(OUTLINE_SAMPLES) {
                val angle = it * 2 * PI.toFloat() / OUTLINE_SAMPLES
                canvas.drawBitmap(mask, cos(angle) * side * OUTLINE_RADIUS, sin(angle) * side * OUTLINE_RADIUS, paint)
            }
            paint.colorFilter = PorterDuffColorFilter(fill, PorterDuff.Mode.SRC_IN)
            canvas.drawBitmap(mask, 0f, 0f, paint)
            return image.asImageBitmap()
        }
        put(piece, outlined(LIGHT.toInt(), dark))
        put(piece.lowercaseChar(), outlined(dark, RIM.toInt()))
    }
}

private fun Position.legal(i: Int) = targets and (1L shl i) != 0L
private fun Position.display(i: Int) = if (white) i else LAST_SQUARE - i

private fun canSlide(old: String, move: Chess.Move, position: Position): Boolean {
    val source = old[move.from]
    val target = old[move.to]
    val ownRook = target.uppercaseChar() == 'R' && source.isUpperCase() == target.isUpperCase()
    return source != '.' && !ownRook && position.arrow == null
}

@Composable
internal fun ChessBoard(position: Position, modifier: Modifier, tap: (Int) -> Unit) {
    val assets = LocalContext.current.assets
    // Only a new position starts a slide. Selection and evaluation updates keep the current frame.
    var previous by remember { mutableStateOf(position.pieces) }
    val old = remember(position.pieces) { previous }
    SideEffect { previous = position.pieces }
    val move = position.last
    val slide = remember(position.pieces) {
        val animate = old != position.pieces && move != null && canSlide(old, move, position)
        Animatable(if (animate) 0f else 1f)
    }
    LaunchedEffect(slide) {
        if (slide.value < 1f) slide.animateTo(1f, tween(TrainingController.SLIDE_MS))
    }
    BoxWithConstraints(modifier.fillMaxWidth().aspectRatio(1f)) {
        val pixels = (constraints.maxWidth / FILES).coerceAtLeast(1)
        val icons = remember(pixels) { pieces(assets, pixels) }
        Canvas(Modifier.matchParentSize()) { BoardFrame(this, position, icons).drawPosition(old, slide.value) }
        // Stable hit regions and screen reader targets, independent of piece translations.
        Column(Modifier.fillMaxSize()) {
            repeat(FILES) { row ->
                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.Absolute.Left) {
                    repeat(FILES) { column ->
                        val i = position.display(row * FILES + column)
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

@Composable
internal fun BoardPreview(fen: String, modifier: Modifier) {
    PreviewPieces(remember(fen) { Chess.parse(fen).board }, modifier)
}

@Composable
internal fun PreviewPieces(board: String, modifier: Modifier, white: Boolean = true) {
    val assets = LocalContext.current.assets
    val position = remember(board, white) { Position(board, white, -1, 0L, null, null) }
    BoxWithConstraints(modifier.aspectRatio(1f)) {
        val pixels = (constraints.maxWidth / FILES).coerceAtLeast(1)
        val icons = remember(pixels) { pieces(assets, pixels) }
        Canvas(Modifier.matchParentSize()) {
            BoardFrame(this, position, icons).drawPosition(position.pieces, 1f)
        }
    }
}

@Composable
internal fun PieceIcon(piece: Char, modifier: Modifier) {
    val assets = LocalContext.current.assets
    BoxWithConstraints(modifier) {
        val side = constraints.maxWidth
        val icons = remember(side) { pieces(assets, side) }
        androidx.compose.foundation.Image(icons.getValue(piece), null, Modifier.matchParentSize())
    }
}

private class BoardFrame(
    private val canvas: DrawScope,
    private val p: Position,
    private val icons: Map<Char, ImageBitmap>
) {
    private val side = canvas.size.width / FILES
    private val from = p.last?.from ?: -1
    private val to = p.last?.to ?: -1

    private fun origin(i: Int): Offset {
        val j = p.display(i)
        return Offset(j % FILES * side, j / FILES * side)
    }

    private fun draw(piece: Char, offset: Offset, opacity: Float = 1f) {
        val icon = icons[piece] ?: return
        val px = side.roundToInt()
        canvas.drawImage(icon, dstOffset = IntOffset(offset.x.roundToInt(), offset.y.roundToInt()),
            dstSize = IntSize(px, px), alpha = opacity)
    }

    fun drawPosition(old: String, t: Float) {
        val moving = t < 1f && from >= 0
        val castle = moving && old[from].uppercaseChar() == 'K' && abs(to - from) == Chess.CASTLE_DISTANCE
        val rook = if (castle) (from + to) / 2 else -1
        for (i in p.pieces.indices) {
            val at = origin(i)
            tile(i, at)
            if (!moving || (i != to && i != rook)) draw(p.pieces[i], at)
        }
        if (moving) animate(old, t, rook)
        p.arrow?.let { arrow(it) }
    }

    private fun tile(i: Int, at: Offset) = with(canvas) {
        val square = Size(side, side)
        drawRect(if ((i + i / FILES) % 2 == 0) Color(PALE_TILE) else Color(GREEN_TILE), at, square)
        if (p.legal(i)) drawRect(Color(LEGAL), at, square)
        else if (i == from || i == to) drawRect(Color(LAST_MOVE), at, square)
        if (i == p.selected) {
            val edge = side * SELECTION_WIDTH
            drawRect(Color(DARK), at + Offset(edge, edge),
                Size(side - 2 * edge, side - 2 * edge), style = Stroke(edge))
        }
    }

    private fun animate(old: String, t: Float, rook: Int) {
        val enPassant = old[from].uppercaseChar() == 'P' && from % FILES != to % FILES && old[to] == '.'
        val victim = if (enPassant) from / FILES * FILES + to % FILES else to
        draw(old[victim], origin(victim), ((CAPTURE_END - t) / FADE_DURATION).coerceIn(0f, 1f))
        fun slide(a: Int, b: Int) = draw(p.pieces[b], origin(a) * (1 - t) + origin(b) * t)
        if (rook >= 0) slide(from / FILES * FILES + if (to > from) FILES - 1 else 0, rook)
        slide(from, to)
    }

    private fun arrow(arrow: Chess.Move) = with(canvas) {
        val start = origin(arrow.from) + Offset(side / 2, side / 2)
        val delta = origin(arrow.to) - origin(arrow.from)
        val end = delta.getDistance()
        val neck = end - HEAD_LENGTH * side
        val path = Path().apply {
            moveTo(0f, -SHAFT_RADIUS * side)
            lineTo(neck, -SHAFT_RADIUS * side)
            lineTo(neck, -HEAD_RADIUS * side)
            lineTo(end, 0f)
            lineTo(neck, HEAD_RADIUS * side)
            lineTo(neck, SHAFT_RADIUS * side)
            lineTo(0f, SHAFT_RADIUS * side)
            close()
        }
        translate(start.x, start.y) {
            rotate(Math.toDegrees(atan2(delta.y, delta.x).toDouble()).toFloat(), Offset.Zero) {
                drawPath(path, Color(ARROW_FILL))
                drawPath(path, Color.White, style = Stroke(side * ARROW_BORDER))
            }
        }
    }
}
