package io.github.raiven4ever.minnow.desktop.ui.practice

import io.github.raiven4ever.minnow.sdk.LocalFeatures
import io.github.raiven4ever.minnow.sdk.Overview
import io.github.raiven4ever.minnow.session.RecallQueue
import io.github.raiven4ever.minnow.sdk.Render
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
private fun LearningWait(due: Long, message: Overview.Message) {
    val remaining by produceState(due - System.currentTimeMillis(), due) {
        while (value > 0) {
            delay(value.coerceAtMost(1_000L))
            value = due - System.currentTimeMillis()
        }
    }
    Title(message.title())
    Copy(message.detail() + " " + io.github.raiven4ever.minnow.desktop.DesktopFiles.elapsed(
        (remaining.coerceAtLeast(0) + 999) / 1_000
    ))
}

@Composable
private fun ColumnScope.DeckHome(host: Practice, deck: Recall.Deck, busy: Boolean) {
    val now = recallTime(deck::nextDue)
    val queue = remember(deck, now) { deck.queue(now) }
    val layout = LocalFeatures.current.overview()
    LibraryBar(layout.title, host.routes::back) {
        RecallSettings(host, deck, busy)
        TextButton(onClick = { host.show(Page.STATS) }) { Text(layout.statistics) }
    }
    Section(layout.heading)
    Row(Modifier.fillMaxWidth().padding(vertical = 20.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
        layout.counts.forEach { count ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(count.value(queue).toString(), fontSize = 34.sp, fontWeight = FontWeight.Bold, color = green)
                Text(count.label, color = muted, fontSize = 14.sp)
            }
        }
    }
    if (queue.hidden > 0) Copy("${queue.hidden} ${layout.held}", size = 14)
    HorizontalDivider(Modifier.padding(horizontal = 20.dp))
    Space()
    QueueStatus(queue, layout)
    Space()
    layout.actions.forEach { action ->
        when (action) {
            Overview.Action.BROWSE -> MenuLine(layout.browse.title(), layout.browse.detail()) {
                host.show(Page.HISTORY)
            }
            Overview.Action.UNDO -> if (deck.events.isNotEmpty()) {
                TextButton(onClick = host.recall.actions::undo) { Text(layout.undo) }
            }
            Overview.Action.PRIMARY -> if (queue.first.isPresent) {
                Command(layout.study, primary = true, click = host.recall::next)
            } else Command(layout.library, primary = true, click = host.routes::library)
        }
    }
}

@Composable
private fun ColumnScope.QueueStatus(queue: RecallQueue, layout: Overview) {
    val message = when (Overview.state(queue)) {
        Overview.State.READY -> {
            val first = queue.first.get()
            PreviewPieces(remember(first) { Chess.parse(first.fen).board }, Modifier.size(160.dp), first.bottom)
            layout.ready
        }
        Overview.State.WAITING -> return LearningWait(queue.nextDue, layout.waiting)
        Overview.State.LIMITED -> layout.limited
        Overview.State.EMPTY -> layout.empty
    }
    Title(message.title())
    Copy(message.detail(), size = 15)
}
@Composable
private fun ColumnScope.Review(host: Practice, view: Recall.View, busy: Boolean) {
    val recall = host.recall
    val actions = recall.actions
    Render("recall/review") { part ->
        when (part.id) {
            "header" -> {
                LibraryBar(part[0], host.routes::back) {
                    if (recall.deck.events.isNotEmpty() && (view.graded || view.response.isEmpty())) {
                        TextButton(enabled = !busy, onClick = actions::undo) { Text(part[1]) }
                    }
                }
            }
            "turn" -> {
                val turn = if (view.white) "White" else "Black"
                val seat = if (view.position.white) "White" else "Black"
                val label = if (view.correct && view.response.endsWith("#")) "Checkmate" else "$turn to move"
                Copy("$label  ·  $seat at bottom", size = 16)
            }
            "timer" -> StudyTimer(recall, view)
            "space" -> Space()
            "answer" -> {
                if (view.response.isEmpty()) {
                    Title("Find one move")
                    Copy("Play a ${turn.lowercase()} piece.", size = 15)
                    Space()
                    Command("Give up", click = actions::giveUp)
                } else if (view.best.isEmpty()) Notice(view.response, "Answer unavailable", true)
                else Feedback(view, recall, busy)
            }
            "promotion" -> {
                if (view.promoting) PromotionDialog(actions::promote)
            }
        }
    }
}

@Composable
private fun ColumnScope.Feedback(view: Recall.View, recall: Recall, busy: Boolean) {
    val actions = recall.actions
    Render("recall/feedback") { part ->
        when (part.id) {
            "result" -> {
                Title(if (view.correct) "Correct  ·  ${view.response}" else "Again  ·  ${view.response}")
            }
            "best" -> Copy("Patricia’s top move  ·  ${view.best}", ink, 16)
            "space" -> Space()
            "grade" -> {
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
        }
    }
}
