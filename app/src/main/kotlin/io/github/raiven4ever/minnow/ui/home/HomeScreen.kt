package io.github.raiven4ever.minnow.ui.home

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
import io.github.raiven4ever.minnow.android.Practice.Page
import io.github.raiven4ever.minnow.android.TrainingController
import io.github.raiven4ever.minnow.android.TrainingController.Home
import io.github.raiven4ever.minnow.ui.components.Command
import io.github.raiven4ever.minnow.ui.components.Copy
import io.github.raiven4ever.minnow.ui.components.MenuLine
import io.github.raiven4ever.minnow.ui.components.Space
import io.github.raiven4ever.minnow.ui.library.ActionPair
import io.github.raiven4ever.minnow.ui.library.Section
import io.github.raiven4ever.minnow.ui.practice.HomeActions
import io.github.raiven4ever.minnow.ui.practice.recallTime
import io.github.raiven4ever.minnow.ui.practice.GameSettingsButton

@Composable
internal fun ColumnScope.HomeScreen(state: Home, controller: TrainingController, pick: () -> Unit) {
    val host = controller.practice
    val enabled = state.count >= 0
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("minnow", Modifier.weight(1f), fontSize = 32.sp, fontWeight = FontWeight.Black)
        GameSettingsButton(host.settings) { controller.home("") }
        TextButton(onClick = controller.navigation::library, enabled = enabled) { Text("Library") }
    }
    Spacer(Modifier.height(4.dp))
    Command(if (controller.navigation.isPaused) "Resume game" else "Play Standard",
        primary = true, enabled = enabled) {
        host.routes.open(if (controller.navigation.isPaused) Page.GAME else Page.MATCH)
    }
    ActionPair("Play modes", "Analysis", { host.routes.open(Page.MODES) }, controller.navigation::analysis)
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
    Copy("You can also share a PGN from Chess.com.", size = 14)
    Command("Import game or position", enabled = enabled, click = controller.library.imports::start)
}
