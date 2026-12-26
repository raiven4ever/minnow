package io.github.raiven4ever.minnow.ui.importing

import io.github.raiven4ever.minnow.sdk.Render
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.raiven4ever.minnow.R
import io.github.raiven4ever.minnow.session.TrainingController
import io.github.raiven4ever.minnow.session.TrainingController.Choose
import io.github.raiven4ever.minnow.session.TrainingController.Importing
import io.github.raiven4ever.minnow.ui.components.Command
import io.github.raiven4ever.minnow.ui.components.Copy
import io.github.raiven4ever.minnow.ui.components.Heading
import io.github.raiven4ever.minnow.ui.components.Space
import io.github.raiven4ever.minnow.ui.components.Title
import io.github.raiven4ever.minnow.ui.theme.green

@Composable
internal fun ColumnScope.ChoosePlayer(state: Choose, controller: TrainingController) {
    val first = state.saved == null
    var save by rememberSaveable(state.game) { mutableStateOf(first) }
    Render("survival/player") { part ->
        when (part.id) {
            "header" -> Heading(part[0])
            "prompt" -> Title(part[0])
            "remember" -> {
                if (first) Copy("We’ll remember your choice for future imports.")
                else {
                    Copy("Neither player matches ${state.saved}. Choose your side for this game.")
                    Row(Modifier.toggleable(save, role = Role.Checkbox) { save = it }.heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(save, null)
                        Text(stringResource(R.string.remember), Modifier.padding(start = 10.dp))
                    }
                }
            }
            "space" -> Space()
            "white" -> {
                Command("White   ·   ${state.game.white}") { controller.imports.analyze(state.game, true, save) }
            }
            "black" -> {
                Command("Black   ·   ${state.game.black}") { controller.imports.analyze(state.game, false, save) }
            }
            "gap" -> Space()
            "cancel" -> Command(part[0]) { controller.home("") }
        }
    }
}


@Composable
internal fun ColumnScope.ImportProgress(state: Importing, controller: TrainingController) {
    Render("survival/progress") { part ->
        when (part.id) {
            "header" -> Heading(part[0])
            "space" -> Space()
            "title" -> Title(part[0])
            "hint" -> Copy(part[0])
            "player" -> Copy(state.player, green, 14)
            "progress" -> {
                Title(if (state.total == 0) "…" else stringResource(R.string.progress, state.done, state.total))
                val bar = Modifier.fillMaxWidth().padding(horizontal = 20.dp)
                if (state.total == 0) LinearProgressIndicator(bar)
                else LinearProgressIndicator({ state.done.toFloat() / state.total }, bar)
            }
            "caption" -> Copy(part[0], size = 14)
            "gap" -> Space()
            "localHint" -> Copy(part[0], size = 14)
            "cancel" -> Command(part[0]) { controller.home("") }
        }
    }
}
