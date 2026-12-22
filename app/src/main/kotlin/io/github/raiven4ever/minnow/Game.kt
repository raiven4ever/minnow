package io.github.raiven4ever.minnow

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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.raiven4ever.minnow.TrainingController.Action
import io.github.raiven4ever.minnow.TrainingController.Playing

@Composable
internal fun ColumnScope.Game(state: Playing, controller: TrainingController, modifier: Modifier) {
    val session = state.session
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { controller.home("") }) { Symbol("arrow_back", ink, "Home") }
        Text("Maia · 2000", Modifier.weight(1f), fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Text(stringResource(R.string.progress, session.streak, session.target),
            color = green, fontSize = 18.sp, fontWeight = FontWeight.Bold)
    }
    Text(state.status, Modifier.padding(horizontal = 16.dp).semantics { liveRegion = LiveRegionMode.Polite },
        color = muted, textAlign = TextAlign.Center)
    ChessBoard(state.position, modifier, { controller.game()?.tap(it) })
    val grade = session.grade
    if (!state.grading && grade != null) {
        val feedback = "%.1f%%".format(session.accuracy)
        val label = "${session.attempted}   ·   $grade   ·   $feedback"
        Row(Modifier.padding(horizontal = 12.dp).clearAndSetSemantics {
            contentDescription = "$label accuracy"
            liveRegion = LiveRegionMode.Polite
        }, verticalAlignment = Alignment.CenterVertically) {
            Symbol(grade.symbol, Color(grade.color))
            Text(label, Modifier.padding(start = 8.dp), color = Color(grade.color),
                fontWeight = FontWeight.Black, fontSize = 18.sp)
        }
    }
    session.recommendation?.let { Copy(stringResource(R.string.recommendation, session.board.san(it)), ink) }
    session.outcome?.let {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Symbol("task_alt", green)
            Copy(it, ink)
        }
    }
    Space()
    state.action?.let { action ->
        val title = when (action) {
            Action.RESTART -> "Restart"
            Action.NEXT -> "Next position"
            Action.HOME -> "Home"
            Action.RETRY_ANALYSIS -> "Retry analysis"
            Action.RETRY_MAIA -> "Retry Maia"
        }
        Command(title, if (action == Action.RESTART) "restart_alt" else null, true) {
            controller.game()?.perform(action)
        }
    }
    if (state.promoting) {
        AlertDialog(onDismissRequest = { controller.game()?.promote(-1) }, title = { Text("Promote pawn") },
            text = {
                Column {
                    listOf("Queen", "Rook", "Bishop", "Knight").forEachIndexed { index, piece ->
                        TextButton(onClick = { controller.game()?.promote(index) }, Modifier.fillMaxWidth()) {
                            Text(piece)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { controller.game()?.promote(-1) }) { Text("Cancel") } })
    }
}
