package io.github.raiven4ever.minnow.desktop.ui.library

import io.github.raiven4ever.minnow.sdk.Render
import io.github.raiven4ever.minnow.desktop.ui.components.MenuLine
import io.github.raiven4ever.minnow.desktop.ui.components.Title
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.raiven4ever.minnow.session.Library.Item
import io.github.raiven4ever.minnow.session.LibraryController
import io.github.raiven4ever.minnow.desktop.ui.board.BoardPreview
import io.github.raiven4ever.minnow.desktop.ui.components.Command
import io.github.raiven4ever.minnow.desktop.ui.components.Copy
import io.github.raiven4ever.minnow.desktop.ui.components.Space
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal fun share(list: List<Item>) {
    io.github.raiven4ever.minnow.desktop.DesktopFiles.copy(list.joinToString("\n\n") { it.raw })
}

@Composable
internal fun itemDescription(item: Item): String {
    val description by produceState("", item) {
        value = withContext(Dispatchers.Default) { LibraryController.Screen.describe(item) }
    }
    return description
}

@Composable
internal fun ColumnScope.ItemPage(item: Item, browser: Browser, controller: LibraryController) {

    var edit by remember { mutableStateOf(false) }
    var rename by remember { mutableStateOf(false) }
    var white by remember { mutableStateOf("White") }
    val host = controller.practice
    Render("library/item") { part ->
        when (part.id) {
            "header" -> {
                LibraryBar(item.title, { controller.show(0) }) {
                    if (item.game) PgnExport(item.raw)
                    if (item.deleted == 0L) TextButton(onClick = { edit = !edit }) { Text(if (edit) "Done" else "Edit") }
                }
            }
            "edit" -> {
                if (edit) {
                    MenuLine("Rename") { rename = true }
                    MenuLine(if (item.game) "Practise an opening" else "Set up position") {
                        host.routes.source(item.id, item.game, -1, "")
                    }
                    MenuLine("Select") { browser.toggle(item.id); controller.show(0) }
                    SelectionContainer { Copy(item.raw, size = 14) }
                }
            }
            "preview" -> BoardPreview(item.fen, Modifier.size(if (item.game) 220.dp else 266.dp))
            "details" -> {
                val detail = itemDescription(item)
                if (item.deleted != 0L) {
                    Copy(detail)
                    Command("Restore", primary = true) { controller.items.restore(listOf(item.id)) }
                } else {
                    if (item.game) {
                        Copy("$detail  ·  Game", size = 16)
                        Section("My side in Survival")
                        Choices(listOf("White", "Black"), white) { white = it }
                    } else {
                        Title(detail)
                        Copy((listOf("Saved position") + item.collections).joinToString("  ·  "), size = 15)
                    }
                    Spacer(Modifier.height(14.dp))
                    ActionPair("Analyze", "Survive", { controller.analyze(item) }) {
                        controller.survive(item, white == "White")
                    }
                    Command(if (item.game) "Play from a move" else "Play from here") {
                        host.routes.source(item.id, false, -1, "")
                    }
                    Command("Add to Recall") { host.recall.actions.prepare(listOf(item), white == "White") }
                    Space()
                    MenuLine(if (item.game) "Copy PGN" else "Copy FEN") { share(listOf(item)) }
                }
            }
            "rename" -> {
                if (rename) NameDialog("Rename", item.title, { rename = false }) {
                    rename = false
                    controller.items.rename(item.id, it)
                }
            }
        }
    }
}

@Composable
internal fun Selection(browser: Browser, entries: List<Item>, controller: LibraryController) {

    val ids = browser.selected
    var trash by remember { mutableStateOf(false) }
    Render("library/selection") { part ->
        when (part.id) {
            "count" -> Section("${ids.size} selected")
            "actions" -> {
                if (ids.isNotEmpty()) {
                    if (browser.folder.isNotEmpty()) {
                        ActionPair("Cut", "Copy", { browser.copy(true) }) { browser.copy(false) }
                    } else Command("Copy to collection") { browser.copy(false) }
                    val selection = entries.filter { it.id in ids }
                    MenuLine("Copy text") { share(selection) }
                    MenuLine("Add to Recall") { controller.practice.recall.actions.prepare(selection, true) }
                    if (browser.folder.isNotEmpty()) {
                        MenuLine("Remove from ${browser.folder}", "Keep items in your library") {
                            controller.items.remove(ids, browser.folder)
                            browser.clearSelection()
                        }
                    }
                    androidx.compose.runtime.CompositionLocalProvider(
                        androidx.compose.material3.LocalContentColor provides MaterialTheme.colorScheme.error
                    ) {
                        MenuLine("Move to Trash", "Remove from every collection") { trash = true }
                    }
                    Spacer(Modifier.height(42.dp))
                    Copy("Deleted items can be restored for 30 days.", size = 14)
                }
            }
            "trash" -> {
                if (trash) {
                    AlertDialog(onDismissRequest = { trash = false },
                        title = { Text("Move to Trash?") },
                        text = { Text("Remove from every collection. Restore items and their training history for 30 days.") },
                        dismissButton = { TextButton(onClick = { trash = false }) { Text("Cancel") } },
                        confirmButton = {
                            TextButton(onClick = {
                                controller.items.trash(ids)
                                browser.clearSelection()
                                trash = false
                            }) { Text("Move to Trash", color = MaterialTheme.colorScheme.error) }
                        })
                }
            }
        }
    }
}

@Composable
internal fun Paste(browser: Browser, controller: LibraryController) {
    val target = browser.folder
    if (target.isNotEmpty()) {
        Command("Paste ${browser.clip.size} into $target", primary = true, enabled = target != browser.source) {
            if (browser.source.isBlank()) controller.items.copy(browser.clip, target)
            else controller.items.move(browser.clip, browser.source, target)
            browser.clip = emptyList()
        }
    } else {
        Copy("Choose a collection to paste ${browser.clip.size} items.", size = 16)
    }
    TextButton(onClick = { browser.clip = emptyList() }) { Text("Cancel paste") }
}
