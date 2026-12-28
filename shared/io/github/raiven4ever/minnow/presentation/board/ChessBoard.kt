package io.github.raiven4ever.minnow.presentation.board

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.unit.dp
import io.github.raiven4ever.minnow.presentation.Node
import io.github.raiven4ever.minnow.chess.BoardGeometry
import io.github.raiven4ever.minnow.chess.BoardMotion
import io.github.raiven4ever.minnow.training.Preview
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.sp
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import io.github.raiven4ever.minnow.session.TrainingController
import io.github.raiven4ever.minnow.session.TrainingController.Position
import io.github.raiven4ever.minnow.chess.Chess
import io.github.raiven4ever.minnow.presentation.components.artwork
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
private const val HEAD_LENGTH = .56f
private const val HEAD_RADIUS = .34f
private const val SHAFT_RADIUS = .12f
private const val ARROW_FILL = 0xffe5a000
private const val MARK_FILL = 0xef007458

private val names = mapOf('K' to "king", 'Q' to "queen", 'R' to "rook",
    'B' to "bishop", 'N' to "knight", 'P' to "pawn")

private data class Art(val side: Int, val dark: Int, val light: Int, val rim: Int, val scale: Float)
private val atlas = LinkedHashMap<Art, Map<Char, ImageBitmap>>(8, .75f, true)

@Composable
private fun pieces(side: Int, theme: Node? = null): Map<Char, ImageBitmap> {
    val draw = artwork()
    val art = Art(side, theme?.argb("blackPiece", DARK.toInt()) ?: DARK.toInt(),
        theme?.argb("whitePiece", LIGHT.toInt()) ?: LIGHT.toInt(), theme?.argb("rim", RIM.toInt()) ?: RIM.toInt(),
        theme?.fraction("pieceScale", PIECE_SCALE)?.coerceIn(.1f, 1f) ?: PIECE_SCALE)
    return remember(art) {
        synchronized(atlas) {
            atlas.getOrPut(art) { raster(art, draw) }.also {
                while (atlas.size > 8) atlas.remove(atlas.keys.first())
            }
        }
    }
}

private fun raster(art: Art, draw: (String, Int, Float) -> ImageBitmap) = buildMap {
    val side = art.side
    val dark = art.dark
    for ((piece, name) in names) {
        val mask = draw("chess_$name", side, art.scale)
        fun outlined(fill: Int, edge: Int): ImageBitmap {
            val image = ImageBitmap(side, side)
            val canvas = androidx.compose.ui.graphics.Canvas(image)
            val paint = Paint()
            paint.colorFilter = ColorFilter.tint(Color(edge))
            repeat(OUTLINE_SAMPLES) {
                val angle = it * 2 * PI.toFloat() / OUTLINE_SAMPLES
                canvas.drawImage(mask, Offset(cos(angle), sin(angle)) * (side * OUTLINE_RADIUS), paint)
            }
            paint.colorFilter = ColorFilter.tint(Color(fill))
            canvas.drawImage(mask, Offset.Zero, paint)
            return image
        }
        put(piece, outlined(art.light, dark))
        put(piece.lowercaseChar(), outlined(dark, art.rim))
    }
}

private fun Position.legal(i: Int) = targets and (1L shl i) != 0L
private fun Position.display(i: Int) = BoardGeometry.display(i, white)

internal val LocalBoardScroll = compositionLocalOf { false }
internal fun Node.argb(key: String, default: Int) = (data[key] as? Number)?.toLong()?.toInt() ?: default

private fun Node.move(key: String): Chess.Move? {
    if (key !in data) return null
    val path = field(key)
    val from = path.number("from", -1)
    val to = path.number("to", -1)
    return if (from in 0..LAST_SQUARE && to in 0..LAST_SQUARE) Chess.Move(from, to, '.') else null
}

private fun Node.position(replay: String?): Position {
    val board = replay ?: if ("pieces" in data) text("pieces") else BoardGeometry.placement(text("fen"))
    require(board.length == 64)
    var targets = 0L
    for (value in list("targets")) {
        val i = (value as Number).toInt()
        if (i in 0..LAST_SQUARE) targets = targets or (1L shl i)
    }
    return Position(board, flag("bottom", true), number("selected", -1), targets, move("last"), move("arrow"))
}

@Composable
private fun Node.playback(): String? {
    val raw = text("replay")
    if (raw.isEmpty()) return null
    val active = LocalWindowInfo.current.isWindowFocused && !LocalBoardScroll.current && !flag("paused")
    val frames by produceState(emptyList<String>(), raw) {
        value = withContext(Dispatchers.Default) { Preview.frames(raw) }
    }
    var index by remember(raw) { mutableIntStateOf(0) }
    val interval = number("interval", 900).coerceAtLeast(16)
    LaunchedEffect(frames, active, interval) {
        while (active && frames.size > 1) {
            delay(interval.toLong())
            index = (index + 1) % frames.size
        }
    }
    return frames.getOrNull(index)
}

@Composable
internal fun Node.Board(modifier: Modifier) = key(text("id")) {
    val source = field("position")
    val replay = playback()
    val position = remember(source.data, replay) { source.position(replay) }
    val interactive = "tap" in data || "move" in data || "annotate" in data || "drop" in data || "delete" in data
    val duration = number("slideMs", if (interactive) TrainingController.SLIDE_MS else 0).coerceIn(0, 10000)
    val slide = if (duration > 0) motion(position, duration) else null
    val theme = field("theme")
    val layers = children("layers")
    val text = if (layers.isNotEmpty() || theme.text("coordinates") == "all" || theme.text("coordinates") == "edges") rememberTextMeasurer() else null
    val gesture = if (interactive) remember(position.pieces, position.white) { Gesture() } else null
    val burst = explosion(layers)
    BoxWithConstraints(modifier.aspectRatio(1f)) {
        val pixels = (constraints.maxWidth / FILES).coerceAtLeast(1)
        val icons = pieces(pixels, theme)
        Canvas(Modifier.matchParentSize()) {
            BoardFrame(this, position, icons, this@Board, theme, layers, text, gesture, burst?.value)
                .drawPosition(slide)
        }
        if (gesture != null) {
            Hits(position, gesture) { slide == null || slide.progress.value == 1f }
        }
    }
}

private class Slide(val old: String, val path: BoardMotion?, val progress: Animatable<Float, *>)

@Composable
private fun motion(position: Position, duration: Int): Slide {
    var previous by remember { mutableStateOf(position.pieces) }
    val slide = remember(position.pieces) {
        val path = if (position.arrow == null) BoardMotion.plan(previous, position.pieces, position.last) else null
        Slide(previous, path, Animatable(if (path == null) 1f else 0f))
    }
    SideEffect { previous = position.pieces }
    LaunchedEffect(slide) {
        if (slide.progress.value < 1f) slide.progress.animateTo(1f, tween(duration))
    }
    return slide
}

@Composable
private fun Node.Hits(position: Position, gesture: Gesture, ready: () -> Boolean) {
        val latest by rememberUpdatedState(this)
        val canInput by rememberUpdatedState(ready)
        // Stable hit regions and screen reader targets, independent of piece translations.
        Column(Modifier.fillMaxSize().pointerInput(gesture) {
            track(gesture, position, { latest }, { canInput() })
        }) {
            repeat(FILES) { row ->
                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.Absolute.Left) {
                    repeat(FILES) { column ->
                        val i = position.display(row * FILES + column)
                        val piece = position.pieces[i]
                        val color = if (piece.isUpperCase()) "white" else "black"
                        val label = if (piece == '.') "empty" else "$color ${names[piece.uppercaseChar()]}"
                        val hint = if (position.legal(i)) " legal move" else ""
                        Box(Modifier.weight(1f).fillMaxHeight()
                            .clickable { if (ready() && acceptTap(position, i)) send(i, "tap") }
                            .semantics {
                                selected = position.selected == i
                                contentDescription = "${Chess.square(i)} $label$hint"
                            })
                    }
                }
            }
        }
}

@Composable
internal fun PieceIcon(piece: Char, modifier: Modifier) {
    BoxWithConstraints(modifier) {
        val side = constraints.maxWidth
        val icons = pieces(side)
        androidx.compose.foundation.Image(icons.getValue(piece), null, Modifier.matchParentSize())
    }
}

private class BoardFrame(
    private val canvas: DrawScope,
    private val p: Position,
    private val icons: Map<Char, ImageBitmap>,
    private val spec: Node,
    private val theme: Node,
    private val layers: List<Node>,
    private val measurer: TextMeasurer?,
    private val gesture: Gesture?,
    private val burst: Float?
) {
    private val checked = spec.field("position").number("check", -1)
    private fun tone(field: String, fallback: Long) = Color(theme.argb(field, fallback.toInt()))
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

    fun drawPosition(slide: Slide?) {
        val t = slide?.progress?.value ?: 1f
        val path = if (t < 1f) slide?.path else null
        for (i in p.pieces.indices) {
            val at = origin(i)
            tile(i, at)
        }
        marks("under")
        for (i in p.pieces.indices) {
            val dragging = gesture != null && gesture.origin == i && !gesture.drawing && "dropPiece" !in spec.data
            if (dragging && !spec.flag("ghost", true)) continue
            if (path == null || (i != path.to && i != path.rookTo)) draw(p.pieces[i], origin(i), if (dragging) .35f else 1f)
        }
        if (path != null) animate(requireNotNull(slide).old, t, path)
        p.arrow?.let { arrow(it) }
        marks("over")
        coordinates()
        if (gesture != null && gesture.origin >= 0) {
            val target = gesture.target
            if (target >= 0) canvas.drawCircle(Color(if (gesture.drawing) ARROW_FILL else MARK_FILL).copy(alpha = .3f), side / 2, center(target))
            if (!gesture.drawing) draw(gesture.piece, gesture.point - Offset(side / 2, side / 2))
            else if (target >= 0 && target != gesture.origin) arrow(Chess.Move(gesture.origin, target, '.'))
        }
    }

    private fun tile(i: Int, at: Offset) = with(canvas) {
        val square = Size(side, side)
        drawRect(if ((i + i / FILES) % 2 == 0) tone("light", PALE_TILE) else tone("dark", GREEN_TILE), at, square)
        if (p.legal(i) && spec.flag("showTargets", true)) drawRect(tone("legal", LEGAL), at, square)
        else if ((i == from || i == to) && spec.flag("showLast", true)) drawRect(tone("last", LAST_MOVE), at, square)
        if (i == checked) drawRect(tone("check", 0x99df3535), at, square)
        if (i == p.selected) {
            val edge = side * SELECTION_WIDTH
            drawRect(tone("selected", DARK), at + Offset(edge, edge),
                Size(side - 2 * edge, side - 2 * edge), style = Stroke(edge))
        }
    }

    private fun animate(old: String, t: Float, path: BoardMotion) {
        val victim = path.victim
        if (victim >= 0) draw(old[victim], origin(victim), ((CAPTURE_END - t) / FADE_DURATION).coerceIn(0f, 1f))
        fun slide(a: Int, b: Int) = draw(p.pieces[b], origin(a) * (1 - t) + origin(b) * t)
        if (path.rookTo >= 0) slide(path.rookFrom, path.rookTo)
        slide(path.from, path.to)
    }

    private fun arrow(arrow: Chess.Move, color: Color = Color(ARROW_FILL), width: Float = SHAFT_RADIUS) = with(canvas) {
        val start = origin(arrow.from) + Offset(side / 2, side / 2)
        val delta = origin(arrow.to) - origin(arrow.from)
        val end = delta.getDistance()
        val neck = end - HEAD_LENGTH * side
        val path = Path().apply {
            moveTo(0f, -width * side)
            lineTo(neck, -width * side)
            lineTo(neck, -HEAD_RADIUS * side)
            lineTo(end, 0f)
            lineTo(neck, HEAD_RADIUS * side)
            lineTo(neck, width * side)
            lineTo(0f, width * side)
            close()
        }
        translate(start.x, start.y) {
            rotate(Math.toDegrees(atan2(delta.y, delta.x).toDouble()).toFloat(), Offset.Zero) {
                drawPath(path, color)
            }
        }
    }

    private fun center(i: Int) = origin(i) + Offset(side / 2, side / 2)

    private fun caption(text: String, at: Offset, color: Color, fraction: Float) = with(canvas) {
        val font = measurer ?: return@with
        val layout = font.measure(text, TextStyle(color = color, fontSize = (side * fraction / density / fontScale).sp))
        drawText(layout, topLeft = at - Offset(layout.size.width / 2f, layout.size.height / 2f))
    }

    private fun coordinates() {
        val mode = theme.text("coordinates")
        if (mode != "all" && mode != "edges") return
        for (i in 0..LAST_SQUARE) {
            val display = p.display(i)
            val name = Chess.square(i)
            val ink = if ((i + i / FILES) % 2 == 0) tone("dark", GREEN_TILE) else tone("light", PALE_TILE)
            val at = origin(i)
            if (mode == "all") caption(name, at + Offset(side * .16f, side * .12f), ink, .18f)
            else {
                val right = theme.flag("ranksRight")
                if (display % FILES == (if (right) 7 else 0))
                    caption(name.last().toString(), at + Offset(side * (if (right) .89f else .11f), side * .12f), ink, .18f)
                if (display / FILES == 7) caption(name.first().toString(), at + Offset(side * .89f, side * .87f), ink, .18f)
            }
        }
    }

    private fun marks(plane: String) {
        for (layer in layers) if (layer.text("plane") == plane) {
            for (shape in layer.children("marks")) mark(shape)
        }
    }

    private fun mark(m: Node) = with(canvas) {
        val start = m.number("from", -1)
        if (start !in 0..LAST_SQUARE) return@with
        val dest = m.number("to", start)
        if (dest !in 0..LAST_SQUARE) return@with
        val brush = m.field("brush")
        val fallback = if (m.text("kind") == "arrow") ARROW_FILL else MARK_FILL
        val base = Color(brush.argb("color", fallback.toInt()))
        val color = base.copy(alpha = base.alpha * brush.fraction("opacity", 1f).coerceIn(0f, 1f))
        val defaultWidth = if (m.text("kind") == "arrow") SHAFT_RADIUS else .08f
        val thickness = brush.fraction("width", defaultWidth).coerceIn(.01f, .4f)
        val factor = m.fraction("scale", 1f).coerceIn(.05f, 3f)
        val at = center(start)
        when (m.text("kind")) {
            "square" -> drawRect(color, origin(start), Size(side, side))
            "dot" -> drawCircle(color, side * .16f * factor, at)
            "ring" -> drawCircle(color, side * .42f * factor, at, style = Stroke(side * thickness))
            "line" -> drawLine(color, at, center(dest), side * thickness)
            "arrow" -> if (start != dest) arrow(Chess.Move(start, dest, '.'), color, thickness)
            "label" -> caption(m.text("text"), at, color, .38f * factor)
            "piece" -> scale(factor, factor, at) { draw(m.text("text").firstOrNull() ?: '.', origin(start), color.alpha) }
            "explode" -> if (burst != null) drawCircle(color.copy(alpha = color.alpha * (1f - burst)),
                side * (.1f + burst) * factor, at)
        }
    }
}

@Composable
private fun explosion(layers: List<Node>): Animatable<Float, *>? {
    val keys = layers.flatMap { it.children("marks") }.filter { it.text("kind") == "explode" }
        .map { it.text("token") to it.number("from") }
    if (keys.isEmpty()) return null
    val progress = remember(keys) { Animatable(0f) }
    LaunchedEffect(progress) { progress.animateTo(1f, tween(450)) }
    return progress
}
