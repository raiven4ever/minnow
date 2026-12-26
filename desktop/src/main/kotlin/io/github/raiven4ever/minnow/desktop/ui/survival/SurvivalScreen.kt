package io.github.raiven4ever.minnow.desktop.ui.survival

import io.github.raiven4ever.minnow.sdk.Render
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.raiven4ever.minnow.training.Survival
import io.github.raiven4ever.minnow.session.TrainingController
import io.github.raiven4ever.minnow.session.TrainingController.Action
import io.github.raiven4ever.minnow.session.TrainingController.Playing
import io.github.raiven4ever.minnow.engine.Evaluation.Grade
import io.github.raiven4ever.minnow.desktop.ui.board.ChessBoard
import io.github.raiven4ever.minnow.desktop.ui.components.Command
import io.github.raiven4ever.minnow.desktop.ui.components.Copy
import io.github.raiven4ever.minnow.desktop.ui.components.Space
import io.github.raiven4ever.minnow.desktop.ui.components.Symbol
import io.github.raiven4ever.minnow.desktop.ui.theme.green
import io.github.raiven4ever.minnow.desktop.ui.theme.ink
import io.github.raiven4ever.minnow.desktop.ui.theme.muted

@Composable
internal fun ColumnScope.SurvivalScreen(state: Playing, controller: TrainingController) {
    val session = state.session
    Render("survival/session") { part ->
        when (part.id) {
            "header" -> {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { controller.navigation.back(state) }) { Symbol("arrow_back", ink, "Back") }
                    Text("Maia · 2000", Modifier.weight(1f), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text("${session.streak} / ${session.target}",
                        color = green, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
            }
            "status" -> {
                Text(state.status, Modifier.padding(horizontal = 16.dp).semantics { liveRegion = LiveRegionMode.Polite },
                    color = muted, textAlign = TextAlign.Center)
            }
            "grade" -> {
                val grade = session.grade
                if (!state.grading && grade != null) {
                    val style = grade.style()
                    val feedback = "%.1f%%".format(session.accuracy)
                    val label = "${session.attempted}   ·   $grade   ·   $feedback"
                    Row(Modifier.padding(horizontal = 12.dp).clearAndSetSemantics {
                        contentDescription = "$label accuracy"
                        liveRegion = LiveRegionMode.Polite
                    }, verticalAlignment = Alignment.CenterVertically) {
                        Symbol(style.symbol, style.color)
                        Text(label, Modifier.padding(start = 8.dp), color = style.color,
                            fontWeight = FontWeight.Black, fontSize = 18.sp)
                    }
                }
                session.recommendation?.let { Copy("Best move  \u00b7  ${session.board.san(it)}", ink) }
                session.outcome?.let {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Symbol("task_alt", green)
                        Copy(it, ink)
                    }
                }
            }
            "history" -> {
                val history = io.github.raiven4ever.minnow.training.AnalysisSession(session.board).notation()
                io.github.raiven4ever.minnow.desktop.ui.library.Section("Move history")
                Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                    Text(history.ifEmpty { "Starting position" }, lineHeight = 25.sp, color = ink)
                }
                io.github.raiven4ever.minnow.desktop.ui.library.Section("Survival target")
                Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                    androidx.compose.material3.LinearProgressIndicator(
                        progress = { session.streak.toFloat() / session.target.coerceAtLeast(1) },
                        modifier = Modifier.fillMaxWidth(), color = green
                    )
                    val remaining = (session.target - session.streak).coerceAtLeast(0)
                    val label = when (remaining) {
                        0L -> "Target reached"
                        1L -> "Survive one more move"
                        else -> "Survive $remaining more moves"
                    }
                    Text(label, modifier = Modifier.padding(top = 10.dp), color = muted)
                    val limit = controller.practice.settings.survivalLimit
                    Text("Stockfish 19   /   " + limit.command(), color = muted, fontSize = 14.sp)
                }
            }
            "space" -> Space()
            "navigation" -> {
                if (!state.grading && session.phase() != Survival.Phase.OPPONENT) {
                    TextButton(onClick = { controller.practice.recall.actions.position(session.board, state.position.white) }) {
                        Text("Add shown position to Recall")
                    }
                }
            }
            "inspect" -> {
                if (state.action == Action.RESTART) {
                    Command(part[0], click = controller.navigation::inspect)
                }
            }
            "options" -> {
                if (!state.grading && session.phase() == Survival.Phase.PLAYER) {
                    TextButton(onClick = controller.navigation::library) { Text("From library") }
                }
                state.action?.let { action ->
                    Command(actionTitle(action), primary = true) {
                        controller.game()?.perform(action)
                    }
                }
            }
            "promotion" -> {
                if (state.promoting) PromotionDialog { controller.game()?.promote(it) }
            }
        }
    }
}

private fun actionTitle(action: Action) = when (action) {
    Action.RESTART -> "Restart"
    Action.NEXT -> "Next position"
    Action.LIBRARY -> "Return to library"
    Action.HOME -> "Home"
    Action.RETRY_ANALYSIS -> "Retry analysis"
    Action.RETRY_MAIA -> "Retry Maia"
}

@Composable
internal fun PromotionDialog(promote: (Int) -> Unit) {
        AlertDialog(onDismissRequest = { promote(-1) }, title = { Text("Promote pawn") },
            text = {
                Column {
                    listOf("Queen", "Rook", "Bishop", "Knight").forEachIndexed { index, piece ->
                        TextButton(onClick = { promote(index) }, Modifier.fillMaxWidth()) {
                            Text(piece)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { promote(-1) }) { Text("Cancel") } })
}

private const val TOP_MOVE_ARGB = 0xff236343
private const val GOOD_ARGB = 0xff446251
private const val INACCURACY_ARGB = 0xff866000
private const val MISTAKE_ARGB = 0xffb3480a
private const val BLUNDER_ARGB = 0xffb12630

private data class GradeStyle(val symbol: String, val color: Color)

private fun Grade.style() = when (this) {
    Grade.Best -> GradeStyle("star", Color(TOP_MOVE_ARGB))
    Grade.Excellent -> GradeStyle("check_circle", Color(TOP_MOVE_ARGB))
    Grade.Good -> GradeStyle("check", Color(GOOD_ARGB))
    Grade.Inaccuracy -> GradeStyle("warning", Color(INACCURACY_ARGB))
    Grade.Mistake -> GradeStyle("error", Color(MISTAKE_ARGB))
    Grade.Blunder -> GradeStyle("cancel", Color(BLUNDER_ARGB))
}
