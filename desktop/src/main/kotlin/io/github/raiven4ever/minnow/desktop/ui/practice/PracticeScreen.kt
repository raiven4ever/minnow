package io.github.raiven4ever.minnow.desktop.ui.practice

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.raiven4ever.minnow.session.PlaySetup
import io.github.raiven4ever.minnow.session.Practice
import io.github.raiven4ever.minnow.session.Practice.Page
import io.github.raiven4ever.minnow.chess.Chess
import io.github.raiven4ever.minnow.desktop.ui.board.BoardPreview
import io.github.raiven4ever.minnow.desktop.ui.board.PieceIcon
import io.github.raiven4ever.minnow.desktop.ui.components.Command
import io.github.raiven4ever.minnow.desktop.ui.components.Copy
import io.github.raiven4ever.minnow.desktop.ui.components.MenuLine
import io.github.raiven4ever.minnow.desktop.ui.components.Notice
import io.github.raiven4ever.minnow.desktop.ui.components.RateBar
import io.github.raiven4ever.minnow.desktop.ui.components.Space
import io.github.raiven4ever.minnow.desktop.ui.components.Title
import io.github.raiven4ever.minnow.desktop.ui.library.ActionPair
import io.github.raiven4ever.minnow.desktop.ui.library.LibraryBar
import io.github.raiven4ever.minnow.desktop.ui.library.Section
import io.github.raiven4ever.minnow.desktop.ui.theme.muted
import kotlin.math.roundToInt

@Composable
internal fun ColumnScope.PracticeScreen(state: Practice.Screen, host: Practice) {
    if (state.page != Page.PREPARE) FeedbackBanner(state)
    when (state.page) {
        Page.SHORTCUTS -> Shortcuts(host)
        Page.MODES -> Modes(host, state.busy)
        Page.OPENINGS, Page.FAVORITES, Page.CUSTOM -> Sources(host, state.page)
        Page.MATERIAL -> Material(host)
        Page.LINE -> LinePreview(host, host.editor.view(), host.editor.draft.view())
        Page.EDITOR -> EditorScreen(host, host.editor.view(), host.editor.draft.view())
        Page.MATCH, Page.BOTS -> MatchPreview(host, host.setup.option, state.page == Page.BOTS)
        Page.WEAKEST -> Weakest(host, host.setup.option)
        Page.GAME -> GameScreen(host, host.game.view, state)
        else -> RecallScreen(host, state)
    }
}

@Composable
private fun ColumnScope.Modes(host: Practice, loading: Boolean) {
    LibraryBar("Play modes", host.routes::back) {
        GameSettingsButton(host.settings)
        TextButton(enabled = !loading, onClick = {
            host.setup.standard(false)
            host.show(Page.BOTS)
        }) { Text("Bots") }
    }
    if (loading) return
    if (host.routes.isPaused) Command("Resume game", primary = true, click = host.routes::resume)
    Mode('K', "Standard", "From the starting position") { host.setup.standard(false) }
    Mode('N', "Fischer Random", "A new Chess960 starting position") { host.setup.standard(true) }
    Mode('B', "Openings", "Choose a variation and side") { host.show(Page.OPENINGS) }
    Mode('R', "Custom Positions", "From your library or board editor") { host.show(Page.CUSTOM) }
    Mode('P', "Reduced Material", "Practise a combination of pieces") { host.show(Page.MATERIAL) }
    Space()
    Copy("Your rating belongs to the skill you play.", size = 15)
    Spacer(Modifier.height(16.dp))
}

@Composable
private fun Mode(piece: Char, name: String, detail: String, click: () -> Unit) {
    Spacer(Modifier.height(22.dp))
    MenuLine(name, detail, icon = {
        PieceIcon(piece, Modifier.size(54.dp).background(MaterialTheme.colorScheme.secondaryContainer,
            RoundedCornerShape(10.dp)).padding(6.dp))
    }, action = click)
}

@Composable
private fun Sources(host: Practice, page: Page) {
    val opening = page != Page.CUSTOM
    var favorites by remember { mutableStateOf(page == Page.FAVORITES) }
    LibraryBar(if (opening) "Openings" else "Custom Positions", host.routes::back) {
        if (opening) TextButton(onClick = { favorites = !favorites }) { Text(if (favorites) "All" else "Favorites") }
    }
    if (!opening) ActionPair("Library", "Set up", host.routes::library) { host.editor.fresh(Chess()) }
    if (favorites) {
        val lines = host.routes.links.filter { it.opening && it.favorite }
        if (lines.isEmpty()) Copy("Star a variation to see it here.")
        lines.forEach { link ->
            MenuLine(link.title, link.label()) { host.stars.edit(link.item, true, link.ply, link.line) }
        }
    } else {
        val sources = host.routes.items.filter { it.deleted == 0L && (it.game || !opening) }
        if (sources.isEmpty()) MenuLine("Open library", "Save a game to get started.", action = host.routes::library)
        sources.forEach { item ->
            MenuLine(item.title, if (item.game) "Game" else "Position",
                icon = { BoardPreview(item.fen, Modifier.size(62.dp)) }) { host.stars.edit(item.id, opening, -1, "") }
        }
    }
}

@Composable
private fun ColumnScope.Material(host: Practice) {
    LibraryBar("Reduced Material", host.routes::back)
    Copy("Both sides always keep kings and pawns.", size = 15)
    Command("Play weakest combination", primary = true) { host.setup.material(null) }
    Section("Added pieces") { Text("Minnow Elo  ", color = muted, fontWeight = FontWeight.Bold, fontSize = 14.sp) }
    val list = rememberLazyListState()
    val rows = remember { host.setup.rows() }
    LazyColumn(Modifier.weight(1f), state = list) {
        items(rows) { row ->
            RateBar(row.label, row.rating.points.roundToInt().toString(), row.fraction) {
                host.setup.material(row.group)
            }
        }
    }
    val range by remember {
        derivedStateOf {
            val visible = list.layoutInfo.visibleItemsInfo.filter {
                it.offset + it.size / 2 in 0 until list.layoutInfo.viewportEndOffset
            }
            "${(visible.firstOrNull()?.index ?: 0) + 1}–${(visible.lastOrNull()?.index ?: 0) + 1} of ${rows.size}"
        }
    }
    Copy(range, size = 14)
}

@Composable
private fun ColumnScope.Weakest(host: Practice, option: PlaySetup.Option) {
    LibraryBar("Weakest combination", host.routes::back)
    BoardPreview(option.start.fen(), Modifier.size(294.dp))
    Title(option.title)
    val pieces = option.start.board.count { it.isUpperCase() }
    Copy("${option.rating.points.roundToInt()} Minnow Elo  ·  $pieces pieces per side", size = 15)
    Space()
    Notice(option.reason)
    Space()
    MenuLine("Opponent", value = "Automatic") { host.show(Page.BOTS) }
    Command("Review game", primary = true) { host.show(Page.MATCH) }
}

@Composable
private fun FeedbackBanner(state: Practice.Screen) {
    if (state.busy && state.page != Page.GAME) LinearProgressIndicator(Modifier.fillMaxWidth())
    if (state.message.isNotEmpty()) Copy(state.message, MaterialTheme.colorScheme.error, 15)
}
