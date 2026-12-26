package io.github.raiven4ever.minnow.ui.analysis

import io.github.raiven4ever.minnow.sdk.Render
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.raiven4ever.minnow.session.StudyController
import io.github.raiven4ever.minnow.session.StudyController.Study
import io.github.raiven4ever.minnow.session.TrainingController
import io.github.raiven4ever.minnow.ui.board.ChessBoard
import io.github.raiven4ever.minnow.ui.components.Command
import io.github.raiven4ever.minnow.ui.components.Copy
import io.github.raiven4ever.minnow.ui.components.MenuLine
import io.github.raiven4ever.minnow.ui.components.MoveLabel
import io.github.raiven4ever.minnow.ui.components.Notice
import io.github.raiven4ever.minnow.ui.components.Space
import io.github.raiven4ever.minnow.ui.components.Steps
import io.github.raiven4ever.minnow.ui.library.ActionPair
import io.github.raiven4ever.minnow.ui.library.Choices
import io.github.raiven4ever.minnow.ui.library.LibraryBar
import io.github.raiven4ever.minnow.ui.library.Section
import io.github.raiven4ever.minnow.ui.survival.PromotionDialog
import io.github.raiven4ever.minnow.ui.theme.green

@Composable
internal fun ColumnScope.StudyScreen(state: Study, host: TrainingController) {
    val study = host.study
    var page by remember { mutableStateOf("") }
    val close = { page = "" }
    BackHandler(page.isNotEmpty(), onBack = close)
    when {
        state.error.isNotBlank() && study.position.check(state.whiteToMove) &&
            state.error == "The side in check must move." -> Blocked(state, study) { close(); study.retry() }
        page == "Tools" -> Tools(state, host, close)
        page == "Settings" -> Settings(state, host, close)
        page == "Replies" -> Replies(state, host, close)
        else -> AnalysisBoard(state, host) { page = it }
    }
}

@Composable
private fun ColumnScope.AnalysisBoard(state: Study, host: TrainingController, open: (String) -> Unit) {
    val study = host.study
    val nav = state.navigation
    val manual = state.options.white.manual() && state.options.black.manual()
    val tools = { open("Tools") }
    Render("analysis/board") { part ->
        when (part.id) {
            "header" -> {
                LibraryBar(part[0], study::back) { TextButton(onClick = { open("Settings") }) { Text(part[1]) } }
            }
            "evaluation" -> {
                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(state.options.analyst.name, color = green, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text(state.evaluation, Modifier.weight(1f), textAlign = TextAlign.End,
                        fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold)
                }
            }
            "board" -> ChessBoard(state.position, Modifier.widthIn(max = 520.dp), study::tap)
            "notation" -> MoveLabel(state.notation.ifEmpty { part[0] })
            "moves" -> {
                Steps(listOf("First", "Prev", "Next", "Last"),
                    listOf(nav.canPrevious, nav.canPrevious, nav.canNext, nav.canNext)) {
                    listOf(study::first, study::previous, study::next, study::last)[it]()
                }
            }
            "retry" -> {
                if (state.error.isNotEmpty()) MenuLine(part[0], state.error, action = study::retry)
            }
            "turn" -> {
                when {
                    !manual -> MenuLine(turn(state), value = "Stop replies", action = study::stopReplies)
                    nav.returnLabel.isNotEmpty() -> MenuLine("Alternative line", value = nav.returnLabel, action = study::restore)
                    else -> Turn(state, study)
                }
            }
            "actions" -> {
                if (manual) ActionPair(part[0], part[1], { open("Replies") }, tools)
                else ActionPair(part[2], part[1], {
                    host.practice.recall.actions.position(study.position, state.position.white)
                }, tools)
            }
            "returnHint" -> {
                if (host.game() != null) Copy(part[0], size = 14)
            }
            "promotion" -> {
                if (state.promoting) PromotionDialog(study::promote)
            }
        }
    }
}

private fun turn(state: Study) = if (state.whiteToMove) "White to move" else "Black to move"

@Composable
private fun Turn(state: Study, study: StudyController) {
    Choices(listOf("White to move", "Black to move"), turn(state)) { if (it != turn(state)) study.switchTurn() }
}

@Composable
private fun Tools(state: Study, host: TrainingController, close: () -> Unit) {
    val study = host.study
    Render("analysis/tools") { part ->
        when (part.id) {
            "header" -> LibraryBar(part[0], close) { TextButton(onClick = close) { Text(part[1]) } }
            "position" -> Section(part[0])
            "turn" -> Turn(state, study)
            "hint" -> Notice(part[0])
            "tools" -> {
                Column {
                    MenuLine("Restore original line") { study.restore(); close() }
                    MenuLine("Set up position") { host.practice.routes.edit(study.position) }
                    MenuLine("Add position to Recall") {
                        host.practice.recall.actions.position(study.position, state.position.white)
                    }
                }
            }
            "open" -> Section(part[0])
            "sources" -> {
                Column {
                    MenuLine("Starting position", action = host.navigation::analysis)
                    MenuLine("From library", "Choose a game or position", action = host.navigation::library)
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.Blocked(state: Study, study: StudyController, close: () -> Unit) {
    BackHandler(onBack = close)
    Render("analysis/blocked") { part ->
        when (part.id) {
            "header" -> LibraryBar(part[0], close)
            "board" -> ChessBoard(state.position, Modifier.widthIn(max = 520.dp)) {}
            "turn" -> Turn(state, study)
            "warning" -> {
                val side = if (state.whiteToMove) "White" else "Black"
                val other = if (state.whiteToMove) "Black" else "White"
                Notice("$side is in check. The turn cannot pass to $other until $side gets out of check.", "Turn unchanged", true)
            }
            "space" -> Space()
            "back" -> Command(part[0], primary = true, click = close)
        }
    }
}
