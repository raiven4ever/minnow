package io.github.raiven4ever.minnow.desktop.ui.practice

import io.github.raiven4ever.minnow.sdk.Render
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.raiven4ever.minnow.session.Practice
import io.github.raiven4ever.minnow.session.Practice.Page
import io.github.raiven4ever.minnow.desktop.ui.board.BoardPreview
import io.github.raiven4ever.minnow.desktop.ui.components.Command
import io.github.raiven4ever.minnow.desktop.ui.components.Copy
import io.github.raiven4ever.minnow.desktop.ui.components.MenuLine
import io.github.raiven4ever.minnow.desktop.ui.components.MoveLabel
import io.github.raiven4ever.minnow.desktop.ui.components.Notice
import io.github.raiven4ever.minnow.desktop.ui.components.Space
import io.github.raiven4ever.minnow.desktop.ui.components.Title
import io.github.raiven4ever.minnow.desktop.ui.library.ActionPair
import io.github.raiven4ever.minnow.desktop.ui.library.Choices
import io.github.raiven4ever.minnow.desktop.ui.library.LibraryBar
import io.github.raiven4ever.minnow.desktop.ui.library.Section

@Composable
internal fun ColumnScope.AddCards(host: Practice) {
    val actions = host.recall.actions
    var white by remember { mutableStateOf(actions.bottom) }
    val items = actions.selection
    Render("recall/add") { part ->
        when (part.id) {
            "header" -> {
                LibraryBar(part[0], host.routes::back) {
                    TextButton(onClick = host.routes::back) { Text("Cancel") }
                }
            }
            "selected" -> {
                Section(part[0])
                Column {
                    items.forEach { item ->
                        MenuLine(item.title, if (item.game) "Turns from both sides" else "One saved position",
                            icon = { BoardPreview(item.fen, Modifier.size(62.dp)) })
                    }
                }
            }
            "orientation" -> {
                if (items.any { it.id != 0L }) {
                    val options = listOf("White at bottom", "Black at bottom")
                    Choices(options, if (white) options.first() else options.last()) { white = it == options.first() }
                }
            }
            "space" -> Space()
            "notice" -> Notice(part[0], part[1])
            "gap" -> Space()
            "hint" -> Copy(part[0], size = 15)
            "create" -> Command(part[0], primary = true) { actions.bottom = white; actions.retry() }
        }
    }
}

@Composable
internal fun ColumnScope.Preparing(host: Practice, state: Practice.Screen) {
    val actions = host.recall.actions
    val status = actions.status
    Render("recall/prepare") { part ->
        when (part.id) {
            "header" -> LibraryBar(part[0], host.routes::back)
            "space" -> Space()
            "preview" -> BoardPreview(status.fen, Modifier.size(190.dp))
            "gap" -> Space()
            "progress" -> {
                when {
                    state.busy -> {
                        Title("Creating cards")
                        Copy("Patricia is checking the legal moves.", size = 15)
                        Space()
                        val fraction = status.done.toFloat() / status.total.coerceAtLeast(1)
                        LinearProgressIndicator(progress = { fraction },
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp))
                        MoveLabel("${status.done} of ${status.total} positions ready")
                        Space()
                        Notice("Each card saves the best move and other accepted moves. Reviews use these saved answers " +
                            "without running Patricia.")
                        TextButton(onClick = host.recall::leave) { Text("Stop after current card") }
                    }
                    state.message.isNotEmpty() -> {
                        Title(status.title)
                        Copy(if (status.fen.contains(" w ")) "White to move" else "Black to move", size = 15)
                        Notice("${state.message} No card was added for this position. Existing review dates are unchanged.",
                            "Card creation failed", true)
                        Space()
                        ActionPair("Back to selection", "Retry creation", { host.show(Page.ADD) }, actions::retry)
                    }
                    else -> {
                        Title("Cards ready")
                        Copy(actions.progress, size = 16)
                        Space()
                        Command("Open Recall", primary = true) { host.routes.open(Page.DECK) }
                    }
                }
            }
        }
    }
}
