package io.github.raiven4ever.minnow.ui.practice

import io.github.raiven4ever.minnow.sdk.Render
import android.content.ClipData
import android.content.ClipboardManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.raiven4ever.minnow.session.Editor
import io.github.raiven4ever.minnow.session.PlaySetup.Side
import io.github.raiven4ever.minnow.session.Practice
import io.github.raiven4ever.minnow.session.Practice.Page
import io.github.raiven4ever.minnow.session.TrainingController.Position
import io.github.raiven4ever.minnow.chess.BoardDraft
import io.github.raiven4ever.minnow.chess.Chess
import io.github.raiven4ever.minnow.ui.board.BoardPreview
import io.github.raiven4ever.minnow.ui.board.ChessBoard
import io.github.raiven4ever.minnow.ui.board.PieceIcon
import io.github.raiven4ever.minnow.ui.components.Command
import io.github.raiven4ever.minnow.ui.components.Copy
import io.github.raiven4ever.minnow.ui.components.MenuLine
import io.github.raiven4ever.minnow.ui.components.Space
import io.github.raiven4ever.minnow.ui.components.Steps
import io.github.raiven4ever.minnow.ui.library.ActionPair
import io.github.raiven4ever.minnow.ui.library.Choices
import io.github.raiven4ever.minnow.ui.library.LibraryBar
import io.github.raiven4ever.minnow.ui.library.NameDialog
import io.github.raiven4ever.minnow.ui.library.Section
import io.github.raiven4ever.minnow.ui.theme.green

@Composable
internal fun ColumnScope.EditorScreen(host: Practice, source: Editor.View, view: BoardDraft.View) {
    var panel by remember { mutableStateOf("") }
    if (panel.isNotEmpty()) {
        BackHandler { panel = "" }
        if (panel == "Options") BoardOptions(host, view) { panel = "" }
        else Destinations(host, source) { panel = "" }
        return
    }
    val draft = host.editor.draft
    val issue = draft.problem()
    Render("editor/setup") { part ->
        when (part.id) {
            "header" -> {
                LibraryBar(part[0], host.routes::back) { TextButton(onClick = { panel = "Options" }) { Text(part[1]) } }
            }
            "board" -> {
                val position = Position(view.board, view.bottom, view.selected, 0L, null, null)
                ChessBoard(position, Modifier.widthIn(max = 520.dp)) { draft.tap(it); host.show(Page.EDITOR) }
            }
            "palette" -> Palette(host, view)
            "moves" -> {
                if (source.last > 0) PlySteps(host.editor, source)
            }
            "validation" -> {
                if (issue.isNotEmpty()) Copy(issue, MaterialTheme.colorScheme.error, 16)
                else Copy(toolHint(view.tool), size = 15)
            }
            "space" -> Space()
            "use" -> Command(part[0], primary = true, enabled = issue.isEmpty()) { panel = "Use" }
        }
    }
}

private fun toolHint(piece: Char): String {
    val index = "KQRBNP".indexOf(piece.uppercaseChar())
    if (index < 0) return if (piece == '.') "Tap a piece to remove it" else "Tap a piece to move it"
    val color = if (piece.isUpperCase()) "White" else "Black"
    val name = listOf("king", "queen", "rook", "bishop", "knight", "pawn")[index]
    return "$color $name selected · Tap a square to place"
}

@Composable
private fun Palette(host: Practice, view: BoardDraft.View) {
    val draft = host.editor.draft
    listOf("KQRBNP", "kqrbnp").forEach { row ->
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            row.forEach { piece ->
                val shape = RoundedCornerShape(8.dp)
                val outline = if (view.tool == piece) Modifier.border(1.dp, green, shape) else Modifier
                PieceIcon(piece, Modifier.weight(1f).aspectRatio(1f).then(outline)
                    .background(MaterialTheme.colorScheme.secondaryContainer, shape)
                    .clickable(onClickLabel = toolHint(piece)) {
                        draft.select(if (view.tool == piece) Char.MIN_VALUE else piece)
                        host.show(Page.EDITOR)
                    }.padding(4.dp))
            }
        }
    }
    Steps(listOf(if (view.tool == '.') "Move" else "Remove", "Flip", "Clear", "Reset"), List(4) { true }) {
        when (it) {
            0 -> draft.select(if (view.tool == '.') Char.MIN_VALUE else '.')
            1 -> draft.flip()
            2 -> draft.clear()
            else -> draft.load(Chess())
        }
        host.show(Page.EDITOR)
    }
}

@Composable
private fun BoardOptions(host: Practice, view: BoardDraft.View, close: () -> Unit) {
    val draft = host.editor.draft
    val context = LocalContext.current
    var format by remember { mutableStateOf("") }
    Render("editor/options") { part ->
        when (part.id) {
            "header" -> LibraryBar(part[0], close) { TextButton(onClick = close) { Text(part[1]) } }
            "turn" -> {
                Section(part[0])
                val color = if (view.white) "White" else "Black"
                Choices(listOf("White", "Black"), color) { if (it != color) { draft.turn(); host.show(Page.EDITOR) } }
            }
            "rights" -> {
                Section(part[0])
                Column {
                    listOf("White short", "White long", "Black short", "Black long").forEachIndexed { i, label ->
                        val flag = "KQkq"[i]
                        MenuLine(label, value = if (flag in view.rights) "On" else "Off") {
                            draft.toggle(flag)
                            host.show(Page.EDITOR)
                        }
                    }
                }
            }
            "notation" -> {
                Section(part[0])
                Column {
                    MenuLine("Load FEN") { format = "FEN" }
                    MenuLine("Choose a move from PGN") { format = "PGN" }
                    MenuLine("Copy FEN") {
                        context.getSystemService(ClipboardManager::class.java)
                            ?.setPrimaryClip(ClipData.newPlainText("FEN", view.fen))
                    }
                }
                if (format.isNotEmpty()) {
                    var text by remember { mutableStateOf("") }
                    AlertDialog(onDismissRequest = { format = "" }, title = { Text("Load $format") },
                        text = { OutlinedTextField(text, { text = it }, label = { Text(format) }, maxLines = 8) },
                        confirmButton = { TextButton(onClick = { host.editor.load(text); close() }) { Text("Load") } })
                }
            }
        }
    }
}

@Composable
private fun Destinations(host: Practice, source: Editor.View, close: () -> Unit) {
    var saving by remember { mutableStateOf(false) }
    var replace by remember { mutableStateOf(false) }
    Render("editor/use") { part ->
        when (part.id) {
            "header" -> LibraryBar(part[0], close)
            "preview" -> BoardPreview(host.editor.draft.view().fen, Modifier.size(220.dp))
            "play" -> Command(part[0], primary = true) { host.editor.play(Side.WHITE, false) }
            "tools" -> {
                ActionPair(part[0], part[1], { host.editor.use("Analyze", "") }, { host.editor.use("Survive", "") })
            }
            "save" -> Command(part[0]) { saving = true }
            "replace" -> {
                if (source.link.item > 0 && source.last == 0) MenuLine(part[0]) { replace = true }
            }
        }
    }
    if (saving) NameDialog("Save position", "", { saving = false }) {
        saving = false
        host.editor.use("Save", it)
    }
    if (replace) Confirm("Replace original?", "The original and its history move to Trash for 30 days.",
        { replace = false }) {
        replace = false
        host.editor.use("Replace", source.name)
    }
}
