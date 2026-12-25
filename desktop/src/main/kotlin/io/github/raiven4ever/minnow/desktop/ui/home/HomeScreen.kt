package io.github.raiven4ever.minnow.desktop.ui.home

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.raiven4ever.minnow.session.Practice.Page
import io.github.raiven4ever.minnow.session.TrainingController
import io.github.raiven4ever.minnow.session.TrainingController.Home
import io.github.raiven4ever.minnow.desktop.ui.board.BoardPreview
import io.github.raiven4ever.minnow.desktop.ui.components.Command
import io.github.raiven4ever.minnow.desktop.ui.components.Copy
import io.github.raiven4ever.minnow.desktop.ui.components.MenuLine
import io.github.raiven4ever.minnow.desktop.ui.components.Space
import io.github.raiven4ever.minnow.desktop.ui.library.ActionPair
import io.github.raiven4ever.minnow.desktop.ui.library.Section
import io.github.raiven4ever.minnow.desktop.ui.practice.HomeActions
import io.github.raiven4ever.minnow.desktop.ui.practice.recallTime
import io.github.raiven4ever.minnow.desktop.ui.practice.GameSettingsButton

@Composable
internal fun ColumnScope.HomeScreen(state: Home, controller: TrainingController, pick: () -> Unit) {
    val host = controller.practice
    val enabled = state.count >= 0
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("minnow", Modifier.weight(1f), fontSize = 26.sp, fontWeight = FontWeight.Black)
        SyncButton()
        GameSettingsButton(host.settings) { controller.home("") }
        TextButton(onClick = controller.navigation::library, enabled = enabled) { Text("Library") }
    }
    Spacer(Modifier.height(4.dp))
    val recent = state.recent
    val paused = state.pausedTitle
    val play = when {
        paused != null -> "Resume game · $paused"
        recent?.isStandard == true -> "Play Standard · Last played"
        else -> "Play Standard"
    }
    Command(play, primary = true, enabled = enabled) {
        when {
            paused != null -> host.routes.open(Page.GAME)
            recent?.isStandard == true -> host.routes.replay(recent)
            else -> host.routes.open(Page.MATCH)
        }
    }
    ActionPair("Play modes", "Analysis", { host.routes.open(Page.MODES) }, controller.navigation::analysis)
    if (recent != null && !recent.isStandard) {
        MenuLine(recent.title, recent.detail(), icon = { BoardPreview(recent.start, Modifier.size(56.dp)) }) {
            host.routes.replay(recent)
        }
    }
    if (state.message.isNotEmpty()) Copy(state.message, size = 15)
    Section("Your training")
    Column {
        val count = state.count.coerceAtLeast(0)
        MenuLine("Survive", if (count == 1) "1 position to train" else "$count positions to train") {
            if (count > 0) controller.start(null) else pick()
        }
        val due = state.due(recallTime(state::nextDue))
        MenuLine("Recall", if (due == 1L) "1 puzzle due" else "$due puzzles due") {
            host.routes.open(Page.DECK)
        }
    }
    if (enabled) HomeActions(host)
    Space()
    Copy("Drop a PGN here or press Ctrl+O for Survival.", size = 14)
    Command("Import game or position", enabled = enabled, click = controller.library.imports::start)
}
