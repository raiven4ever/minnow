package io.github.raiven4ever.minnow.desktop.ui.practice

import io.github.raiven4ever.minnow.sdk.Render
import io.github.raiven4ever.minnow.desktop.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.raiven4ever.minnow.session.Practice
import io.github.raiven4ever.minnow.session.Practice.Page
import io.github.raiven4ever.minnow.session.Recall
import io.github.raiven4ever.minnow.chess.Chess
import io.github.raiven4ever.minnow.desktop.ui.board.BoardPreview
import io.github.raiven4ever.minnow.desktop.ui.board.PreviewPieces
import io.github.raiven4ever.minnow.desktop.ui.components.Copy
import io.github.raiven4ever.minnow.desktop.ui.components.MenuLine
import io.github.raiven4ever.minnow.desktop.ui.components.Notice
import io.github.raiven4ever.minnow.desktop.ui.components.RateBar
import io.github.raiven4ever.minnow.desktop.ui.components.Space
import io.github.raiven4ever.minnow.desktop.ui.components.Title
import io.github.raiven4ever.minnow.desktop.ui.library.ActionPair
import io.github.raiven4ever.minnow.desktop.ui.library.LibraryBar
import io.github.raiven4ever.minnow.desktop.ui.library.Section
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun ColumnScope.Statistics(host: Practice, deck: Recall.Deck) {
    val sessions = remember(deck) { deck.sessions().take(2).reversed() }
    val maxTime = sessions.maxOfOrNull { it.millis }?.coerceAtLeast(1) ?: 1L
    Render("recall/stats") { part ->
        when (part.id) {
            "header" -> LibraryBar(part[0], host.routes::back)
            "retention" -> {
                Section(part[0])
                if (sessions.isEmpty()) Copy("Study a puzzle to start seeing your statistics.", size = 15)
                sessions.forEach { row ->
                    val ratio = row.correct.toFloat() / row.reviews.coerceAtLeast(1)
                    val value = if (row.reviews == 0L) "—" else "${(100 * ratio).roundToInt()}%"
                    val label = if (row == sessions.last()) "This session" else "Last session"
                    val count = if (row.attempts == 1) "1 attempt" else "${row.attempts} attempts"
                    RateBar("$label  ·  $count", value, ratio)
                }
            }
            "time" -> {
                Section(part[0])
                sessions.forEach { row ->
                    RateBar(if (row == sessions.last()) "This session" else "Last session",
                        "%.1f s".format(row.millis / 1000.0), row.millis.toFloat() / maxTime)
                }
            }
            "space" -> Space()
            "hint" -> {
                Notice("Retention counts correct reviews, excluding learning. Time runs from seeing the position to playing " +
                    "a move, excluding pauses.", "About these numbers")
            }
            "gap" -> Space()
            "history" -> MenuLine(part[0]) { host.show(Page.HISTORY) }
        }
    }
}

@Composable
internal fun ColumnScope.History(host: Practice, deck: Recall.Deck) {
    var selected by remember { mutableLongStateOf(0L) }
    val card = deck.cards.find { it.id == selected }
    if (card == null) {
        LibraryBar("Browse puzzles", host.routes::back)
        if (deck.cards.isEmpty()) Copy("No puzzles yet.")
        deck.cards.forEach { entry ->
            val name = deck.sources[entry.id]?.title ?: "Puzzle ${entry.id}"
            val detail = if (entry.suspended) "Suspended" else if (entry.version == 0L) "New" else "History"
            MenuLine(name, if (deck.leech(entry.id)) "$detail · Leech" else detail,
                icon = { BoardPreview(entry.fen, Modifier.size(62.dp)) }) { selected = entry.id }
        }
        return
    }
    BackHandler { selected = 0 }
    Render("recall/history") { part ->
        when (part.id) {
            "header" -> LibraryBar(part[0], { selected = 0 })
            "preview" -> {
                val board = remember(card) { Chess.parse(card.fen) }
                PreviewPieces(board.board, Modifier.size(214.dp), card.bottom)
            }
            "title" -> {
                Title(if (board.isWhiteToMove) "White to move" else "Black to move")
                SourceCaption(host, card, deck.sources[card.id])
            }
            "events" -> {
                Section("Past reviews")
                val reviews = deck.events.filter { it.card == card.id }
                if (reviews.isEmpty()) Copy("New")
                Column {
                    reviews.forEach { event ->
                        val date = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(event.time))
                        MenuLine(date, "%.1f seconds".format(event.elapsed / 1000.0),
                            event.grade.lowercase().replaceFirstChar { it.uppercase() })
                    }
                }
            }
            "space" -> Space()
            "actions" -> {
                var delete by remember { mutableStateOf(false) }
                ActionPair(if (card.suspended) "Resume" else "Suspend", "Delete",
                    { host.recall.actions.change(card.id, false) }, { delete = true })
                if (delete) Confirm("Delete card?", "This also removes the review history.", { delete = false }) {
                    delete = false
                    host.recall.actions.change(card.id, true)
                }
            }
        }
    }
}

@Composable
private fun SourceCaption(host: Practice, card: Recall.Card, source: Recall.Source?) {
    val library = host.routes.items
    val caption by produceState(source?.title ?: "Puzzle ${card.id}", card, source) {
        if (source != null) value = withContext(Dispatchers.Default) { source.caption(card, library) }
    }
    Copy(caption, size = 15)
}
