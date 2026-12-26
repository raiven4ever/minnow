package io.github.raiven4ever.minnow.desktop.ui.library

import io.github.raiven4ever.minnow.sdk.Render
import io.github.raiven4ever.minnow.desktop.BackHandler
import io.github.raiven4ever.minnow.desktop.ui.components.Notice
import io.github.raiven4ever.minnow.desktop.ui.components.MenuLine
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.raiven4ever.minnow.session.Library.Item
import io.github.raiven4ever.minnow.session.LibraryController
import io.github.raiven4ever.minnow.session.LibraryController.Screen
import io.github.raiven4ever.minnow.desktop.ui.board.BoardPreview
import io.github.raiven4ever.minnow.desktop.ui.components.Command
import io.github.raiven4ever.minnow.desktop.ui.components.Copy
import io.github.raiven4ever.minnow.desktop.ui.components.Title
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private class Draft(browser: Browser) {
    var game by mutableStateOf(browser.tab != "Positions")
    var raw by mutableStateOf("")
    var title by mutableStateOf("")
    var folder by mutableStateOf(browser.folder)
}

@Composable
internal fun androidx.compose.foundation.layout.ColumnScope.LibraryImport(
    browser: Browser, state: Screen, controller: LibraryController, pick: () -> Unit) {
    val draft = remember { Draft(browser) }
    LaunchedEffect(state.input) {
        if (state.input.isNotEmpty()) {
            draft.raw = state.input
            controller.imports.clearInput()
        }
    }
    LaunchedEffect(draft.game, draft.raw) {
        if (state.message.isNotEmpty()) controller.imports.clearInput()
    }
    val cancel = {
        browser.importing = false
        controller.imports.skip()
    }
    BackHandler { if (!state.busy) cancel() }
    val match = state.data.items.firstOrNull { it.id == state.match }
    if (match != null) {
        Duplicate(match, cancel, state.busy, { controller.imports.reuse(draft.title, draft.folder) }) {
            controller.imports.save(draft.game, draft.raw, draft.title, draft.folder, true)
        }
    } else {
        ImportForm(draft, state, controller, pick, cancel)
    }
}

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.ImportForm(
    draft: Draft, state: Screen, controller: LibraryController, pick: () -> Unit, cancel: () -> Unit
) {
    val incomplete = !draft.game && draft.raw.isNotBlank() && draft.raw.trim().split(Regex("\\s+")).size < 6
    Render("library/import") { part ->
        when (part.id) {
            "header" -> {
                LibraryBar(if (incomplete) part[0] else part[1], cancel) {
                    TextButton(enabled = !state.busy, onClick = cancel) { Text("Cancel") }
                }
            }
            "format" -> {
                val formats = listOf("Game · PGN", "Position · FEN")
                Choices(formats, if (draft.game) formats.first() else formats.last()) {
                    draft.game = it == formats.first()
                }
            }
            "input" -> FileInput(draft, incomplete, pick)
            "metadata" -> {
                if (incomplete) {
                    Notice("Include the side to move, castling rights, en passant target and both counters.",
                        "Incomplete FEN", true)
                } else {
                    if (state.message.isNotBlank()) Notice(state.message, error = true)
                    Collections(state, draft, controller)
                }
                androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
            }
            "hint" -> {
                if (!incomplete) Copy(part[0], size = 14)
            }
            "save" -> {
                Command(if (draft.game) part[0] else part[1], primary = true,
                    enabled = !incomplete && !state.busy && draft.raw.isNotBlank()) {
                    controller.imports.save(draft.game, draft.raw, draft.title, draft.folder, false)
                }
            }
        }
    }
}

@Composable
private fun FileInput(draft: Draft, incomplete: Boolean, pick: () -> Unit) {
    val game = draft.game
    val raw = draft.raw
    val format = if (game) "PGN" else "FEN"
    Section("Paste $format") { TextButton(onClick = pick) { Text("Choose file") } }
    OutlinedTextField(raw, { draft.raw = it }, Modifier.fillMaxWidth().padding(horizontal = 20.dp),
        isError = incomplete, minLines = 3, maxLines = 6, label = { Text(format) })
    val fen by produceState("", game, raw) {
        value = ""
        if (raw.isNotBlank()) {
            delay(220)
            value = withContext(Dispatchers.Default) { LibraryController.Screen.preview(game, raw) }
        }
    }
    if (fen.isNotBlank()) {
        BoardPreview(fen, Modifier.size(192.dp))
        Copy(if (fen.contains(" w ")) "White to move" else "Black to move", size = 15)
    }
}

@Composable
private fun Collections(state: Screen, draft: Draft, controller: LibraryController) {
    var choose by remember { mutableStateOf(false) }
    var create by remember { mutableStateOf(false) }
    MenuLine("Save in", "Collection", draft.folder.ifBlank { "Library" }) { choose = !choose }
    if (choose) {
        OutlinedTextField(draft.title, { draft.title = it }, singleLine = true, label = { Text("Name (optional)") })
        (listOf("") + state.data.collections).forEach { name ->
            TextButton(onClick = {
                draft.folder = name
                choose = false
            }) { Text(name.ifBlank { "Library only" }) }
        }
        TextButton(onClick = { create = true }) { Text("New collection") }
    }
    if (create) NameDialog("New collection", "", { create = false }) {
        controller.items.create(it)
        draft.folder = it
        create = false
        choose = false
    }
}

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.Duplicate(
    item: Item, cancel: () -> Unit, busy: Boolean, reuse: () -> Unit, keep: () -> Unit
) {
    val kind = if (item.game) "game" else "position"
    Render("library/duplicate") { part ->
        when (part.id) {
            "header" -> LibraryBar("Duplicate $kind", cancel)
            "preview" -> BoardPreview(item.fen, Modifier.size(190.dp))
            "title" -> Title(part[0])
            "detail" -> {
                Copy(item.title + "  ·  " + itemDescription(item), size = 15)
                androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
            }
            "warning" -> {
                Notice(if (item.game) "Both games start alike and have the same moves. Notes and variations may differ."
                    else "Both positions match, even if the move number differs.")
                androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
            }
            "hint" -> {
                Copy(part[0], size = 16)
                androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
            }
            "reuse" -> Command("Reuse existing $kind", primary = true, enabled = !busy, click = reuse)
            "keep" -> Command(part[0], enabled = !busy, click = keep)
            "skip" -> TextButton(enabled = !busy, onClick = cancel) { Text(part[0]) }
        }
    }
}
