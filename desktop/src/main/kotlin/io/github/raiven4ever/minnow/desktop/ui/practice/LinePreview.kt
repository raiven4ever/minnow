package io.github.raiven4ever.minnow.desktop.ui.practice

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.raiven4ever.minnow.session.Editor
import io.github.raiven4ever.minnow.session.PlaySetup.Side
import io.github.raiven4ever.minnow.session.Practice
import io.github.raiven4ever.minnow.session.Practice.Page
import io.github.raiven4ever.minnow.chess.BoardDraft
import io.github.raiven4ever.minnow.desktop.ui.board.PreviewPieces
import io.github.raiven4ever.minnow.desktop.ui.components.Command
import io.github.raiven4ever.minnow.desktop.ui.components.Copy
import io.github.raiven4ever.minnow.desktop.ui.components.MenuLine
import io.github.raiven4ever.minnow.desktop.ui.components.Space
import io.github.raiven4ever.minnow.desktop.ui.components.Steps
import io.github.raiven4ever.minnow.desktop.ui.components.Title
import io.github.raiven4ever.minnow.desktop.ui.library.ActionPair
import io.github.raiven4ever.minnow.desktop.ui.library.LibraryBar
import io.github.raiven4ever.minnow.desktop.ui.theme.ink
import kotlin.math.roundToInt

@Composable
internal fun ColumnScope.LinePreview(host: Practice, source: Editor.View, view: BoardDraft.View) {
    var side by remember { mutableStateOf(Side.WHITE) }
    val opening = source.opening
    val turn = if (view.white) "White" else "Black"
    LibraryBar(if (opening) "Openings" else "Custom Positions", host.routes::back) {
        if (opening) TextButton(onClick = {
            host.show(Page.FAVORITES)
        }) { Text("Favorites") }
    }
    if (opening) VariationPicker(host, source)
    else ActionPair("Library", "Set up", { host.show(Page.CUSTOM) }, { host.editor.use("Edit", "") })
    Space()
    PreviewPieces(view.board, Modifier.size(if (opening) 246.dp else 256.dp), side != Side.BLACK)
    if (!opening) Title(source.name)
    Copy("${source.move}  ·  $turn to move", ink, 16)
    if (source.last > 0 && !opening) PlySteps(host.editor, source)
    Space()
    Seat(side) { side = it }
    if (opening) MenuLine("Opponent", value = "Automatic") {
        host.editor.play(side, true)
    }
    else Copy("$turn will play first.", size = 15)
    Space()
    Command("Review game", primary = true) { host.editor.play(side, false) }
}

@Composable
private fun VariationPicker(host: Practice, source: Editor.View) {
    var expanded by remember { mutableStateOf(false) }
    val active = source.choices.first { it.key == source.link.line }
    val link = source.link
    MenuLine(source.name, source.moves.ifBlank { source.move }, if (link.favorite) "★" else "☆") {
        host.stars.change(link, !link.favorite, link.pinned)
    }
    MenuLine("Variation", value = active.name) { expanded = !expanded }
    if (expanded) {
        source.choices.forEach { line ->
            MenuLine(line.name) { expanded = false; host.editor.select(line) }
        }
    }
    if (expanded && source.last > 0) {
        Slider(source.ply.toFloat(), { host.editor.jump(it.roundToInt()) },
            Modifier.padding(horizontal = 20.dp), valueRange = 0f..source.last.toFloat())
    }
}

@Composable
internal fun PlySteps(editor: Editor, source: Editor.View) {
    val prev = source.ply > 0
    val next = source.ply < source.last
    Steps(listOf("First", "Prev", "Next", "Last"), listOf(prev, prev, next, next)) {
        editor.jump(listOf(0, source.ply - 1, source.ply + 1, source.last)[it])
    }
}
