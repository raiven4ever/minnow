package io.github.raiven4ever.minnow.presentation.board

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.runtime.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.unit.dp
import io.github.raiven4ever.minnow.chess.BoardGeometry
import io.github.raiven4ever.minnow.presentation.Node
import io.github.raiven4ever.minnow.session.TrainingController.Position

internal class Gesture {
    var origin by mutableIntStateOf(-1)
    var target by mutableIntStateOf(-1)
    var point by mutableStateOf(Offset.Zero)
    var drawing by mutableStateOf(false)
    var piece by mutableStateOf('.')
}

private fun Node.movable(piece: Char) = piece != '.' && when (text("movable")) {
    "white" -> piece.isUpperCase()
    "black" -> piece.isLowerCase()
    else -> true
}

private fun Node.permitted(from: Int, to: Int): Boolean {
    if ("destinations" !in data) return true
    return field("destinations").list(from.toString()).any { (it as Number).toInt() == to }
}

internal fun Node.acceptTap(position: Position, square: Int): Boolean {
    if ("tap" !in data) return false
    if ("destinations" !in data) return true
    val selected = position.selected
    return selected == square || movable(position.pieces[square]) ||
        (selected >= 0 && permitted(selected, square))
}

internal suspend fun PointerInputScope.track(g: Gesture, position: Position, latest: () -> Node, ready: () -> Boolean) {
    awaitEachGesture {
        // awaitFirstDown can filter secondary mouse presses on desktop.
        var press = awaitPointerEvent(PointerEventPass.Initial)
        while (press.changes.none { it.changedToDownIgnoreConsumed() }) {
            press = awaitPointerEvent(PointerEventPass.Initial)
        }
        val down = press.changes.singleOrNull() ?: return@awaitEachGesture
        val width = size.width.toFloat()
        fun hit(offset: Offset) = BoardGeometry.hit(offset.x, offset.y, width, position.white)
        val from = hit(down.position)
        if (from < 0 || !ready()) return@awaitEachGesture
        val spec = latest()
        val secondary = currentEvent.buttons.isSecondaryPressed
        val keys = currentEvent.keyboardModifiers
        val annotates = "annotate" in spec.data
        var draw = annotates && (spec.flag("draw") || secondary || keys.isShiftPressed)
        val hold = annotates && down.type == PointerType.Touch
        val drop = "drop" in spec.data && spec.text("dropPiece").isNotEmpty()
        val piece = if (drop) spec.text("dropPiece").first() else position.pieces[from]
        val movable = spec.movable(piece) && ("move" in spec.data || "delete" in spec.data)
        if (!draw && !drop && !movable && !hold) return@awaitEachGesture
        val threshold = if ("dragDistance" in spec.data) spec.number("dragDistance").dp.toPx()
            else viewConfiguration.touchSlop
        var active = draw || drop
        var remaining = viewConfiguration.longPressTimeoutMillis
        if (active) down.consume()
        try {
            while (true) {
                val event = if (hold && !active) withTimeoutOrNull(remaining) {
                    awaitPointerEvent(PointerEventPass.Initial)
                } else awaitPointerEvent(PointerEventPass.Initial)
                if (event == null) {
                    draw = true
                    active = true
                    g.drawing = true
                    g.point = down.position
                    g.origin = from
                    g.target = from
                    continue
                }
                val change = event.changes.firstOrNull { it.id == down.id }
                if (change == null || event.changes.size != 1 || change.isConsumed) {
                    if (active) latest().send(key = "cancel")
                    break
                }
                val point = change.position
                if (!active && (point - down.position).getDistance() > threshold) {
                    if (!movable) break
                    active = true
                }
                if (!active) {
                    if (!change.pressed) break
                    remaining = viewConfiguration.longPressTimeoutMillis - (change.uptimeMillis - down.uptimeMillis)
                    continue
                }
                change.consume()
                val over = hit(point)
                val to = if (draw && spec.flag("snap")) BoardGeometry.snap(from, over) else over
                g.point = point
                g.origin = from
                g.target = to
                g.piece = piece
                g.drawing = draw
                if (!change.pressed) {
                    val key = when {
                        to < 0 && !drop && !draw && "delete" in spec.data -> "delete"
                        to < 0 -> "cancel"
                        draw -> "annotate"
                        !spec.permitted(from, to) -> "cancel"
                        drop -> "drop"
                        to == from || "move" !in spec.data -> "cancel"
                        else -> "move"
                    }
                    if (key == "cancel") latest().send(key = key)
                    else latest().send(mapOf("from" to from, "to" to to, "piece" to piece.toString(),
                        "captured" to (position.pieces.getOrNull(to) ?: '.').toString(),
                        "holdMs" to (change.uptimeMillis - down.uptimeMillis),
                        "control" to keys.isCtrlPressed, "shift" to keys.isShiftPressed,
                        "secondary" to secondary), key)
                    break
                }
            }
        } finally {
            g.origin = -1
            g.target = -1
        }
    }
}
