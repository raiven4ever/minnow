package io.github.raiven4ever.minnow.desktop.ui.practice

import io.github.raiven4ever.minnow.sdk.Render
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.raiven4ever.minnow.session.Practice
import io.github.raiven4ever.minnow.session.Practice.Page
import io.github.raiven4ever.minnow.desktop.ui.board.BoardPreview
import io.github.raiven4ever.minnow.desktop.ui.components.Copy
import io.github.raiven4ever.minnow.desktop.ui.components.Command
import io.github.raiven4ever.minnow.desktop.ui.components.MenuLine
import io.github.raiven4ever.minnow.desktop.ui.components.Notice
import io.github.raiven4ever.minnow.desktop.ui.components.Space
import io.github.raiven4ever.minnow.desktop.ui.library.Choices
import io.github.raiven4ever.minnow.desktop.ui.library.LibraryBar
import io.github.raiven4ever.minnow.desktop.ui.library.Section

@Composable
internal fun HomeActions(host: Practice) {
    val manual = host.stars.isManual
    Section(if (manual) "Pinned" else "Favorites") {
        TextButton(onClick = { host.routes.open(Page.SHORTCUTS) }) { Text("Edit shortcuts") }
    }
    Column {
        val links = host.routes.links.filter { if (manual) it.pinned else it.favorite }
        if (links.isEmpty()) Copy(if (manual) "Pin a position for quick access." else "Star games in your Library to see them here.", size = 14)
        links.forEach { link ->
            MenuLine(link.title, link.label(), icon = { BoardPreview(link.fen, Modifier.size(62.dp)) }) {
                if (link.opening) host.routes.source(link.item, true, link.ply, link.line) else host.item(link.item)
            }
        }
    }
}

@Composable
internal fun ColumnScope.Shortcuts(host: Practice) {
    val options = listOf("Favorites", "Manual pins")
    var manual by remember { mutableStateOf(host.stars.isManual) }
    var recent by remember { mutableStateOf(host.stars.isShowLastPlayed) }
    var links by remember { mutableStateOf(host.stars.available().toList()) }
    Render("home/shortcuts") { part ->
        when (part.id) {
            "header" -> LibraryBar(part[0], host.routes::back)
            "lastPlayed" -> {
                Row(
                    Modifier.fillMaxWidth().toggleable(recent, role = Role.Switch) { recent = it }.padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Show last played mode", Modifier.weight(1f))
                    Switch(checked = recent, onCheckedChange = null)
                }
            }
            "display" -> {
                Choices(options, options[if (manual) 1 else 0]) { manual = it == options.last() }
                Notice(if (manual) "Only pinned library items appear on Home. Your favorites stay in the library."
                    else "Favorite games, positions and opening lines appear on Home automatically.")
            }
            "pins" -> {
                listOf(true, false).forEach { active ->
                    val entries = links.filter { (if (manual) it.pinned else it.favorite) == active }
                    if (entries.isNotEmpty()) {
                        Section(if (!active) "Available" else if (manual) "Pinned" else "Favorites")
                        Column {
                            entries.forEach { link ->
                                val hint = if (manual) {
                                    if (active) "Unpin" else "Pin"
                                } else if (active) "Remove favorite" else "Favorite"
                                MenuLine(link.title, "${link.label().substringBefore('·').trim()}  ·  $hint",
                                    icon = { BoardPreview(link.fen, Modifier.size(62.dp)) }) {
                                    links = links.map { if (it == link) it.toggle(manual) else it }
                                }
                            }
                        }
                    }
                }
                if (links.isEmpty()) MenuLine("Open library", "Save a game or position to get started.",
                    action = host.routes::library)
            }
            "space" -> Space()
            "save" -> Command(part[0], primary = true) { host.stars.save(manual, recent, links) }
        }
    }
}
