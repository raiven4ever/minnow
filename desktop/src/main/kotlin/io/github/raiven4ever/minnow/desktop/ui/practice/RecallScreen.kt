package io.github.raiven4ever.minnow.desktop.ui.practice

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import io.github.raiven4ever.minnow.session.Practice
import io.github.raiven4ever.minnow.session.Practice.Page
import io.github.raiven4ever.minnow.session.Recall
import io.github.raiven4ever.minnow.chess.Chess
import io.github.raiven4ever.minnow.training.Schedule
import io.github.raiven4ever.minnow.desktop.ui.board.ChessBoard
import io.github.raiven4ever.minnow.desktop.ui.board.PreviewPieces
import io.github.raiven4ever.minnow.desktop.ui.components.Command
import io.github.raiven4ever.minnow.desktop.ui.components.Copy
import io.github.raiven4ever.minnow.desktop.ui.components.MenuLine
import io.github.raiven4ever.minnow.desktop.ui.components.MoveLabel
import io.github.raiven4ever.minnow.desktop.ui.components.Notice
import io.github.raiven4ever.minnow.desktop.ui.components.Space
import io.github.raiven4ever.minnow.desktop.ui.components.Steps
import io.github.raiven4ever.minnow.desktop.ui.components.Title
import io.github.raiven4ever.minnow.desktop.ui.library.LibraryBar
import io.github.raiven4ever.minnow.desktop.ui.library.Section
import io.github.raiven4ever.minnow.desktop.ui.survival.PromotionDialog
import io.github.raiven4ever.minnow.desktop.ui.theme.green
import io.github.raiven4ever.minnow.desktop.ui.theme.ink
import io.github.raiven4ever.minnow.desktop.ui.theme.muted
import kotlinx.coroutines.delay

@Composable
internal fun ColumnScope.RecallScreen(host: Practice, state: Practice.Screen) {
    val recall = host.recall
    val deck = recall.deck
    when (state.page) {
        Page.ADD -> AddCards(host)
        Page.PREPARE -> Preparing(host, state)
        Page.REVIEW -> Review(host, recall.view(), state.busy)
        Page.HISTORY -> History(host, deck)
        Page.STATS -> Statistics(host, deck)
        else -> DeckHome(host, deck, state.busy)
    }
}

// Wake at a due boundary and recheck wall time after the device wakes or the app returns.
@Composable
internal fun recallTime(nextDue: (Long) -> Long): Long {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val time by produceState(System.currentTimeMillis(), lifecycle, nextDue) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                val now = System.currentTimeMillis()
                value = now
                val next = nextDue(now)
                if (next == 0L) break
                delay(next - now)
            }
        }
    }
    return time
}

@Composable
private fun LearningWait(due: Long) {
    val remaining by produceState(due - System.currentTimeMillis(), due) {
        while (value > 0) {
            delay(value.coerceAtMost(1_000L))
            value = due - System.currentTimeMillis()
        }
    }
    Title("Learning")
    Copy("Next puzzle in " + io.github.raiven4ever.minnow.desktop.DesktopFiles.elapsed(
        (remaining.coerceAtLeast(0) + 999) / 1_000
    ))
}

@Composable
private fun ColumnScope.DeckHome(host: Practice, deck: Recall.Deck, busy: Boolean) {
    val now = recallTime(deck::nextDue)
    val queue = remember(deck, now) { deck.queue(now) }
    LibraryBar("Recall", host.routes::back) {
        RecallSettings(host, deck, busy)
        TextButton(onClick = { host.show(Page.STATS) }) { Text("Statistics") }
    }
    Section("Your review queue")
    Row(Modifier.fillMaxWidth().padding(vertical = 20.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
        listOf("New" to queue.fresh, "Learning" to queue.learning, "Due" to queue.due).forEach { (label, value) ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(value.toString(), fontSize = 34.sp, fontWeight = FontWeight.Bold, color = green)
                Text(label, color = muted, fontSize = 14.sp)
            }
        }
    }
    if (queue.hidden > 0) Copy("${queue.hidden} held by daily limits", size = 14)
    HorizontalDivider(Modifier.padding(horizontal = 20.dp))
    Space()
    val first = queue.first.orElse(null)
    if (first != null) {
        PreviewPieces(remember(first) { Chess.parse(first.fen).board }, Modifier.size(160.dp), first.bottom)
        Title("Find one move")
        Copy("Practise both colors from your side.", size = 15)
    } else if (queue.learning > 0) {
        LearningWait(queue.nextDue)
    } else if (queue.hidden > 0) {
        Title("Daily limit reached")
        Copy("Adjust today’s limits in Settings to study more.", size = 15)
    } else {
        Title("Nothing due")
        Copy("Choose a game or position to add puzzles.", size = 15)
    }
    Space()
    MenuLine("Browse puzzles", "History, suspension and deletion") { host.show(Page.HISTORY) }
    if (deck.events.isNotEmpty()) TextButton(onClick = host.recall.actions::undo) { Text("Undo last grade") }
    if (first != null) Command("Study now", primary = true, click = host.recall::next)
    else Command("Open library", primary = true, click = host.routes::library)
}

@Composable
private fun ColumnScope.Review(host: Practice, view: Recall.View, busy: Boolean) {
    val recall = host.recall
    val actions = recall.actions
    LibraryBar("Recall", host.routes::back) {
        if (recall.deck.events.isNotEmpty() && (view.graded || view.response.isEmpty())) {
            TextButton(enabled = !busy, onClick = actions::undo) { Text("Undo") }
        }
    }
    val turn = if (view.white) "White" else "Black"
    val seat = if (view.position.white) "White" else "Black"
    val label = if (view.correct && view.response.endsWith("#")) "Checkmate" else "$turn to move"
    Copy("$label  ·  $seat at bottom", size = 16)
    StudyTimer(recall, view)
    Space()
    if (view.response.isEmpty()) {
        Title("Find one move")
        Copy("Play a ${turn.lowercase()} piece.", size = 15)
        Space()
        Command("Give up", click = actions::giveUp)
    } else if (view.best.isEmpty()) Notice(view.response, "Answer unavailable", true)
    else Feedback(view, recall, busy)
    if (view.promoting) PromotionDialog(actions::promote)
}

@Composable
private fun ColumnScope.Feedback(view: Recall.View, recall: Recall, busy: Boolean) {
    val actions = recall.actions
    Title(if (view.correct) "Correct  ·  ${view.response}" else "Again  ·  ${view.response}")
    Copy("Patricia’s top move  ·  ${view.best}", ink, 16)
    Space()
    if (view.graded) {
        Copy("Review recorded. Undo to restore the schedule.", size = 15)
        Space()
        Command("Next puzzle", primary = true, click = recall::next)
    } else if (!busy && view.correct) {
        MoveLabel("How quickly did you see it?")
        Space()
        Steps(listOf("Hard", "Good", "Easy"), List(3) { true }) { actions.grade(Schedule.Grade.entries[it + 1]) }
    } else if (!busy) Command("Record Again") { actions.grade(Schedule.Grade.AGAIN) }
}
