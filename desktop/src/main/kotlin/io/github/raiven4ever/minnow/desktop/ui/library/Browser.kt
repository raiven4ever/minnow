package io.github.raiven4ever.minnow.desktop.ui.library

import io.github.raiven4ever.minnow.desktop.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.raiven4ever.minnow.session.Library.Item
import io.github.raiven4ever.minnow.session.LibraryController
import io.github.raiven4ever.minnow.session.LibraryController.Screen
import io.github.raiven4ever.minnow.desktop.ui.components.Copy

internal class Browser {
    var tab by mutableStateOf("Games")
    var folder by mutableStateOf("")
    var trash by mutableStateOf(false)
    var importing by mutableStateOf(false)
    var selecting by mutableStateOf(false)
    var selected by mutableStateOf(emptyList<Long>())
    var clip by mutableStateOf(emptyList<Long>())
    var source by mutableStateOf("")
    private val layouts = mutableStateMapOf<String, String>()
    private val orders = mutableStateMapOf<String, String>()
    var layout: String
        get() = layouts[folder] ?: "Details"
        set(value) { layouts[folder] = value }
    var order: String
        get() = orders[folder] ?: "Added"
        set(value) { orders[folder] = value }
    var replay by mutableStateOf("All visible")
    var preview by mutableLongStateOf(0L)
    val root get() = folder.isBlank() && !trash
    val foldersOnly get() = root && tab == "Collections"

    fun clearSelection() {
        selecting = false
        selected = emptyList()
    }

    fun toggle(id: Long) {
        selecting = true
        selected = if (id in selected) selected - id else selected + id
    }

    fun copy(cut: Boolean) {
        clip = selected
        source = if (cut) folder else ""
        clearSelection()
        folder = ""
        tab = "Collections"
    }

    fun leave() {
        if (selecting) clearSelection()
        else {
            folder = ""
            trash = false
        }
    }

    companion object {
        val saver = listSaver<Browser, Any>(
            save = { browser ->
                buildList {
                    addAll(listOf(browser.tab, browser.folder, browser.trash, browser.importing, browser.replay))
                    for (name in browser.layouts.keys) {
                        add(name)
                        add(browser.layouts.getValue(name))
                        add(browser.orders[name] ?: "Added")
                    }
                }
            },
            restore = { saved ->
                val fields = saved.iterator()
                Browser().apply {
                    tab = fields.next() as String
                    folder = fields.next() as String
                    trash = fields.next() as Boolean
                    importing = fields.next() as Boolean
                    replay = fields.next() as String
                    while (fields.hasNext()) {
                        val name = fields.next() as String
                        layouts[name] = fields.next() as String
                        orders[name] = fields.next() as String
                    }
                }
            }
        )
    }
}

@Composable
internal fun LibraryScreen(state: Screen, controller: LibraryController, pick: () -> Unit) {
    val browser = rememberSaveable(saver = Browser.saver) { Browser() }
    LaunchedEffect(controller) { if (controller.imports.consume()) browser.importing = true }
    val item = state.data.items.firstOrNull { it.id == state.opened }
    LaunchedEffect(item?.id) {
        if (item != null && browser.importing) {
            browser.importing = false
            browser.tab = if (item.game) "Games" else "Positions"
        }
    }
    Column(Modifier.widthIn(max = 1180.dp).fillMaxSize().imePadding().padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (!browser.importing && state.message.isNotBlank()) Copy(state.message, MaterialTheme.colorScheme.error, 15)
        Content(browser, state, controller, pick, item)
    }
}

@Composable
private fun ColumnScope.Content(
    browser: Browser, state: Screen, controller: LibraryController, pick: () -> Unit, item: Item?
) {
    when {
        item != null -> ScrollPage { ItemPage(item, browser, controller) }
        browser.importing -> ScrollPage { LibraryImport(browser, state, controller, pick) }
        else -> {
            val nested = browser.selecting || browser.trash || browser.folder.isNotEmpty()
            val back = { if (nested) browser.leave() else controller.home() }
            BackHandler(nested) { browser.leave() }
            LibraryBrowser(browser, state, controller, back)
        }
    }
}

@Composable
internal fun ScrollPage(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content)
}
