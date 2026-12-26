package io.github.raiven4ever.minnow.desktop.ui.practice

import io.github.raiven4ever.minnow.sdk.Render
import io.github.raiven4ever.minnow.desktop.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.raiven4ever.minnow.session.Bots
import io.github.raiven4ever.minnow.session.PlaySetup
import io.github.raiven4ever.minnow.training.Bot
import io.github.raiven4ever.minnow.desktop.ui.components.Command
import io.github.raiven4ever.minnow.desktop.ui.components.Copy
import io.github.raiven4ever.minnow.desktop.ui.components.MenuLine
import io.github.raiven4ever.minnow.desktop.ui.components.Notice
import io.github.raiven4ever.minnow.desktop.ui.components.Space
import io.github.raiven4ever.minnow.desktop.ui.library.LibraryBar
import io.github.raiven4ever.minnow.desktop.ui.library.NameDialog
import io.github.raiven4ever.minnow.desktop.ui.library.Section
import kotlin.math.roundToInt

@Composable
internal fun ColumnScope.BotPicker(bots: Bots, option: PlaySetup.Option, dismiss: () -> Unit, select: (Bot?) -> Unit) {
    var creating by remember { mutableStateOf(false) }
    var edit by remember { mutableStateOf<Bot?>(null) }
    var searching by remember { mutableStateOf(false) }
    val random = option.start.isRandom
    BackHandler { if (creating) creating = false else if (searching) searching = false else dismiss() }
    if (creating) {
        EditBot(bots, random, edit, { creating = false }, select)
        return
    }
    Render("bots/picker") { part ->
        when (part.id) {
            "header" -> {
                LibraryBar(part[0], dismiss) {
                    TextButton(onClick = { edit = null; creating = true }) { Text("New bot") }
                }
            }
            "rating" -> Section("${option.title}  ·  ${option.rating.points.roundToInt()} Minnow Elo")
            "automatic" -> {
                MenuLine(part[0], part[1], if (option.automatic) "Selected" else "") { select(null) }
            }
            "saved" -> {
                Section(part[0]) {
                    TextButton(onClick = { searching = !searching }) { Text(if (searching) "Hide" else "All bots") }
                }
            }
            "bots" -> {
                if (searching) BotSearch(bots, random, select)
                else {
                    bots.saved().filterNot { random && it.maia() }.forEach { bot ->
                        MenuLine(bot.name, bot.details() + " · Unrated") { select(bot) }
                        TextButton(onClick = { edit = bot; creating = true }) { Text("Edit ${bot.name}") }
                    }
                    val bot = option.opponent
                    bot.estimate?.let {
                        MenuLine(bot.name, (if (bot.maia()) "Maia 3" else "Stockfish 19") + " · Estimated strength",
                            it.roundToInt().toString()) { select(bot) }
                    }
                }
            }
            "space" -> Space()
            "hint" -> Notice(part[0])
            "gap" -> Space()
            "match" -> Command(part[0], primary = true) { select(null) }
        }
    }
}

@Composable
private fun BotSearch(bots: Bots, random: Boolean, select: (Bot) -> Unit) {
    var query by remember { mutableStateOf("") }
    val entries = remember(random, query) {
        bots.choices(random).filter {
            it.name.contains(query, true) || it.details().contains(query, true) || it.preset.toString() == query
        }
    }
    OutlinedTextField(query, { query = it }, label = { Text("Search bots") }, singleLine = true)
    LazyColumn(Modifier.heightIn(max = 320.dp)) {
        items(entries) { bot ->
            val level = if (bot.preset > 0) "Level ${bot.preset} · " else ""
            MenuLine(level + bot.name, bot.details(), bot.estimate?.roundToInt()?.toString() ?: "Unrated") {
                select(bot)
            }
        }
    }
}

@Composable
private fun ColumnScope.EditBot(
    bots: Bots, random: Boolean, initial: Bot?, cancel: () -> Unit, select: (Bot) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var maia by remember { mutableStateOf(initial?.maia() ?: !random) }
    var level by remember(maia) { mutableStateOf(if (maia) "1600" else "4") }
    var budget by remember(maia) { mutableStateOf(if (maia) "1.0" else "2500") }
    var field by remember { mutableStateOf("") }
    LaunchedEffect(initial) {
        if (initial != null) {
            level = initial.level.toString()
            budget = if (maia) initial.budget.toString() else initial.budget.toInt().toString()
        }
    }
    val profile = remember(name, maia, level, budget) {
        runCatching { Bot.custom(name, maia, level.toInt(), budget.toDouble()) }.getOrNull()
    }
    Render("bots/edit") { part ->
        when (part.id) {
            "header" -> LibraryBar(part[0], cancel) { TextButton(onClick = cancel) { Text(part[1]) } }
            "name" -> {
                Section(part[0])
                OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth().padding(horizontal = 20.dp), singleLine = true)
                Spacer(Modifier.height(14.dp))
            }
            "parameters" -> {
                BotFields(maia, level, budget, random) {
                    if (it == "engine") maia = !maia else field = it
                }
                if (field.isNotBlank()) {
                    val skill = field == "level"
                    val label = parameterLabel(skill, maia)
                    NameDialog(label, if (skill) level else budget, { field = "" }) {
                        if (skill) level = it else budget = it
                        field = ""
                    }
                }
            }
            "space" -> Space()
            "unrated" -> Notice(part[0], part[1])
            "validation" -> {
                if (profile == null && name.isNotBlank())
                    Copy("Check the name and engine settings.", MaterialTheme.colorScheme.error)
            }
            "gap" -> Space()
            "save" -> {
                Command(part[0], primary = true, enabled = profile != null) {
                    profile?.let { bots.save(it); select(it) }
                }
            }
        }
    }
}

private fun parameterLabel(skill: Boolean, maia: Boolean): String {
    if (skill) return if (maia) "Maia Elo (800–2400)" else "Skill (0–20)"
    return if (maia) "Temperature (0–2, above zero)" else "Nodes (1–40000)"
}

@Composable
private fun BotFields(maia: Boolean, level: String, budget: String, random: Boolean, edit: (String) -> Unit) {
    Column {
        MenuLine("Engine", value = if (maia) "Maia 3" else "Stockfish 19") { if (!random) edit("engine") }
        MenuLine(if (maia) "Maia Elo" else "Skill level", value = level) { edit("level") }
        MenuLine("Search limit", value = if (maia) "Temperature" else "Nodes")
        MenuLine(if (maia) "Temperature" else "Nodes", value = budget) { edit("budget") }
    }
}
