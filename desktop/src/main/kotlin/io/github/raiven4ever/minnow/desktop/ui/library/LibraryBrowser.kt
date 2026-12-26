package io.github.raiven4ever.minnow.desktop.ui.library

import io.github.raiven4ever.minnow.sdk.Render
import io.github.raiven4ever.minnow.desktop.ui.components.Notice
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.raiven4ever.minnow.session.Library
import io.github.raiven4ever.minnow.session.Library.Item
import io.github.raiven4ever.minnow.session.LibraryController
import io.github.raiven4ever.minnow.session.LibraryController.Screen
import io.github.raiven4ever.minnow.chess.Chess
import io.github.raiven4ever.minnow.desktop.ui.board.BoardPreview
import io.github.raiven4ever.minnow.desktop.ui.components.Command
import io.github.raiven4ever.minnow.desktop.ui.components.Copy
import io.github.raiven4ever.minnow.desktop.ui.components.Title

private fun Browser.visible(items: List<Item>): List<Item> {
    if (trash) return items.filter { it.deleted > 0 }
    val active = items.filter { it.deleted == 0L }
    val shown = when {
        folder.isNotBlank() -> active.filter { folder in it.collections }
        tab == "Games" -> active.filter { it.game }
        tab == "Positions" -> active.filterNot { it.game }
        else -> emptyList()
    }
    return if (order == "Name") shown.sortedBy { it.title.lowercase() } else shown.sortedByDescending { it.id }
}

@Composable
internal fun androidx.compose.foundation.layout.ColumnScope.LibraryBrowser(
    browser: Browser, screen: Screen, controller: LibraryController, back: () -> Unit) {
    var sort by remember { mutableStateOf(false) }
    val data = screen.data
    val entries = remember(data, browser.folder, browser.trash, browser.tab, browser.order) {
        browser.visible(data.items)
    }
    if (sort) {
        SortPage(browser, entries) { sort = false }
        return
    }
    val title = if (browser.trash) "Trash" else browser.folder.ifBlank { "Library" }
    Render("library/browser") { part ->
        when (part.id) {
            "header" -> {
                LibraryBar(title, back) {
                    if (browser.selecting) TextButton(onClick = browser::clearSelection) { Text("Done") }
                    else if (!browser.trash) {
                        TextButton(onClick = { browser.importing = true }) { Text("Import") }
                    }
                }
            }
            "tabs" -> {
                if (browser.root && !browser.selecting) {
                    Choices(listOf("Games", "Positions", "Collections"), browser.tab) { browser.tab = it }
                }
            }
            "paste" -> {
                if (browser.clip.isNotEmpty()) Paste(browser, controller)
            }
            "contents" -> {
                if (browser.emptyTab(entries, screen)) {
                    Spacer(Modifier.weight(1f))
                    EmptyLibrary(browser, true)
                    Spacer(Modifier.weight(1f))
                    val format = if (browser.tab == "Positions") "FEN" else "PGN"
                    Command("Import $format", primary = true) { browser.importing = true }
                } else {
                    BrowserTools(browser, entries) { sort = true }
                    Column(Modifier.weight(1f)) {
                        Entries(browser, screen, controller, entries)
                    }
                }
            }
            "restore" -> {
                if (browser.trash && entries.isNotEmpty()) {
                    Command("Restore all (${entries.size})", primary = true) { controller.items.restore(entries.map { it.id }) }
                }
            }
        }
    }
}

private fun Browser.emptyTab(entries: List<Item>, screen: Screen) =
    root && !foldersOnly && entries.isEmpty() && !screen.busy && !selecting && clip.isEmpty()

@Composable
private fun BrowserTools(browser: Browser, entries: List<Item>, sort: () -> Unit) {
    if (browser.trash) {
        Notice("Items and training history are permanently deleted 30 days after you move them here.")
    } else if (entries.isNotEmpty() && !browser.selecting) {
        Section(if (browser.order == "Name") "By name" else "Recently added") {
            TextButton(onClick = { browser.selecting = true }) { Text("Select") }
            TextButton(onClick = sort) { Text("Sort & view") }
        }
    }
}

private const val SMALL_GRID_COLUMNS = 3

private fun Browser.columns() = when (if (trash || selecting) "Details" else layout) {
    "Large" -> GridCells.Fixed(2)
    "Small" -> GridCells.Fixed(SMALL_GRID_COLUMNS)
    else -> GridCells.Fixed(1)
}

@Composable
private fun Entries(
    browser: Browser, screen: Screen, controller: LibraryController, entries: List<Item>
) {
    val columns = browser.columns()
    val grid = rememberLazyGridState()
    val playing = previewsActive() && !grid.isScrollInProgress && !browser.selecting
    LazyVerticalGrid(columns, Modifier.padding(horizontal = if (browser.selecting) 0.dp else 20.dp), state = grid,
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (entries.isEmpty() && !screen.busy && !browser.foldersOnly) {
            item(span = { GridItemSpan(maxLineSpan) }) { EmptyLibrary(browser) }
        }
        items(entries, key = { it.id }) { entry ->
            val visible by remember(grid, entry.id) {
                derivedStateOf { grid.layoutInfo.visibleItemsInfo.any { it.key == entry.id } }
            }
            Column(Modifier.padding(horizontal = if (browser.selecting) 20.dp else 0.dp)) {
                LibraryEntry(entry, browser, playing && visible) { controller.show(entry.id) }
            }
        }
        if (browser.selecting) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) { Selection(browser, entries, controller) }
            }
        } else if (browser.root) folders(browser, screen.data, controller)
    }
}

private fun LazyGridScope.folders(browser: Browser, data: Library.Data, controller: LibraryController) {
    item(span = { GridItemSpan(maxLineSpan) }) {
        var create by remember { mutableStateOf(false) }
        Section("My collections") {
            TextButton(onClick = { create = true }) { Text("New") }
        }
        if (create) NameDialog("New collection", "", { create = false }) {
            create = false
            controller.items.create(it)
        }
    }
    items(data.collections, span = { GridItemSpan(maxLineSpan) }) { name ->
        val count = data.items.count { it.deleted == 0L && name in it.collections }
        Folder(name, count) { browser.folder = name }
    }
    item(span = { GridItemSpan(maxLineSpan) }) {
        Folder("Trash", data.items.count { it.deleted > 0 }) { browser.trash = true }
    }
}

@Composable
private fun EmptyLibrary(browser: Browser, centered: Boolean = false) {
    Column(Modifier.fillMaxWidth().padding(vertical = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        val label = when {
            browser.trash -> "Trash is empty"
            browser.folder.isNotEmpty() -> "Empty collection"
            browser.tab == "Positions" -> "No saved positions"
            else -> "No saved games"
        }
        if (!browser.trash) {
            BoardPreview(remember { Chess().fen() }, Modifier.size(if (centered) 144.dp else 214.dp))
            Spacer(Modifier.height(24.dp))
        }
        Title(label)
        Spacer(Modifier.height(12.dp))
        if (!browser.trash) {
            val format = if (browser.tab == "Positions") "FEN" else "PGN"
            Copy("Import a $format to start your library.", size = 16)
            if (centered) return@Column
            Spacer(Modifier.height(12.dp))
            Command("Import $format", primary = true) { browser.importing = true }
        }
    }
}
