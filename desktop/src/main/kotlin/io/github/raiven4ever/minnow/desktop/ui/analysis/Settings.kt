package io.github.raiven4ever.minnow.desktop.ui.analysis

import io.github.raiven4ever.minnow.sdk.Render
import io.github.raiven4ever.minnow.desktop.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.raiven4ever.minnow.session.StudyController.Study
import io.github.raiven4ever.minnow.session.StudyOptions
import io.github.raiven4ever.minnow.session.StudyOptions.Role
import io.github.raiven4ever.minnow.session.TrainingController
import io.github.raiven4ever.minnow.desktop.ui.components.Command
import io.github.raiven4ever.minnow.desktop.ui.components.Copy
import io.github.raiven4ever.minnow.desktop.ui.components.MenuLine
import io.github.raiven4ever.minnow.desktop.ui.components.Notice
import io.github.raiven4ever.minnow.desktop.ui.components.Space
import io.github.raiven4ever.minnow.desktop.ui.library.Choices
import io.github.raiven4ever.minnow.desktop.ui.library.LibraryBar
import io.github.raiven4ever.minnow.desktop.ui.library.Section
import kotlin.math.roundToInt

@Composable
internal fun ColumnScope.Settings(state: Study, host: TrainingController, close: () -> Unit) {
    var options by remember { mutableStateOf(state.options) }
    var editing by remember { mutableStateOf("") }
    val opponent = !state.position.white
    val player = if (opponent) options.white else options.black
    val linked = if (opponent) options.linkWhite else options.linkBlack
    if (editing.isNotBlank()) {
        val analyst = editing == "Analyst"
        val white = editing == "White"
        val role = if (analyst) options.analyst else if (white) options.white else options.black
        RolePage(editing, role, host, { editing = "" }) {
            options = if (analyst) options.changeAnalyst(it) else options.change(white, it, false)
            editing = ""
        }
        return
    }
    Render("analysis/settings") { part ->
        when (part.id) {
            "header" -> {
                LibraryBar(part[0], close) {
                    TextButton(onClick = { host.study.configure(options); close() }) { Text("Done") }
                }
            }
            "analyst" -> {
                Section(part[0])
                Column {
                    MenuLine("Engine", value = options.analyst.name) { editing = part[0] }
                    DepthRows(options.analyst, "Depth") { options = options.changeAnalyst(it) }
                }
            }
            "players" -> {
                Section(part[0])
                Column {
                    listOf(true, false).forEach { white ->
                        val role = if (white) options.white else options.black
                        val side = if (white) "White" else "Black"
                        MenuLine(side, if (white == opponent) "Opponent" else "Your side", role.name) { editing = side }
                    }
                    if (!linked && player.depth > 0) DepthRows(player, "Opponent depth") {
                        options = options.change(opponent, it, false)
                    }
                }
            }
            "link" -> {
                Section(part[0])
                Choices(listOf("Independent", "Linked"), if (linked) "Linked" else "Independent") {
                    options = options.change(opponent, player, it == "Linked")
                }
            }
            "hint" -> Copy(part[0], size = 15)
        }
    }
}

@Composable
private fun DepthRows(role: Role, title: String, change: (Role) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    if (role.depth > 0) {
        if (title == "Depth") MenuLine("Search limit", value = "Depth")
        MenuLine(title, value = role.depth.toString()) { expanded = !expanded }
        if (expanded) Slider(role.depth.toFloat(), { change(Role.stockfish(it.roundToInt())) },
            Modifier.padding(horizontal = 20.dp), valueRange = 1f..20f, steps = 18)
    } else role.bot?.let { Copy(it.details(), size = 15) }
}

@Composable
internal fun ColumnScope.Replies(state: Study, host: TrainingController, close: () -> Unit) {
    val white = !state.position.white
    val role = if (white) state.options.white else state.options.black
    RolePage(if (white) "White" else "Black", role, host, close) {
        host.study.configure(state.options.change(white, it, false))
        close()
    }
}

@Composable
private fun ColumnScope.RolePage(
    name: String, initial: Role, host: TrainingController, close: () -> Unit, apply: (Role) -> Unit
) {
    BackHandler(onBack = close)
    val analyst = name == "Analyst"
    var current by remember { mutableStateOf(initial) }
    var saved by remember { mutableStateOf(false) }
    Render("analysis/role") { part ->
        when (part.id) {
            "header" -> LibraryBar(if (analyst) name else "$name replies", close)
            "engines" -> {
                Section(if (analyst) "Engine" else if ((name == "White") == host.study.whiteAtBottom) "Your side" else "Opponent")
                val entries = buildList {
                    if (!analyst) add(StudyOptions.MANUAL)
                    add(Role.stockfish(current.depth.takeIf { it > 0 } ?: 16))
                    add(StudyOptions.MINNOW)
                }
                Column {
                    entries.forEach { role ->
                        MenuLine(role.name, value = if (current == role) "Selected" else "") { current = role }
                    }
                    MenuLine("Saved bot") { saved = !saved }
                    if (saved) {
                        val bots = host.practice.bots.saved()
                        if (bots.isEmpty()) Copy("Save a bot in Play modes first.", size = 15)
                        bots.forEach { bot -> MenuLine(bot.name, bot.details()) { current = Role.profile(bot) } }
                    }
                    DepthRows(current, "Depth") { current = it }
                }
            }
            "hint" -> {
                if (!analyst) Notice(if (current.manual()) "Play both sides yourself."
                    else "${current.name} will move when it is $name’s turn. Choose Manual to stop replies.")
            }
            "space" -> Space()
            "apply" -> Command(if (analyst) part[0] else part[1], primary = true) { apply(current) }
        }
    }
}
