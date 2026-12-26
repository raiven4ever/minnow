package io.github.raiven4ever.minnow.ui.library

import io.github.raiven4ever.minnow.sdk.Render
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.findViewTreeLifecycleOwner
import io.github.raiven4ever.minnow.session.Library.Item
import io.github.raiven4ever.minnow.training.Preview
import io.github.raiven4ever.minnow.ui.board.BoardPreview
import io.github.raiven4ever.minnow.ui.board.PreviewPieces
import io.github.raiven4ever.minnow.ui.components.Command
import io.github.raiven4ever.minnow.ui.components.Copy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
internal fun Folder(name: String, count: Int, click: () -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth().clickable(onClick = click).padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Description(name, if (count == 1) "1 item" else "$count items", Modifier.weight(1f))
            Text("›", style = MaterialTheme.typography.headlineMedium)
        }
        HorizontalDivider()
    }
}

@Composable
internal fun LibraryEntry(entry: Item, browser: Browser, playing: Boolean, open: () -> Unit) {
    val selected = entry.id in browser.selected
    val background = if (selected) Modifier.background(MaterialTheme.colorScheme.secondaryContainer) else Modifier
    val modifier = background.fillMaxWidth().combinedClickable(
        onLongClick = if (browser.trash) null else ({ browser.toggle(entry.id) }),
        onClick = { if (browser.selecting) browser.toggle(entry.id) else open() }
    ).padding(vertical = 8.dp)
    val details = itemDescription(entry)
    if (browser.trash || browser.selecting || browser.layout in listOf("List", "Details")) {
        Row(modifier.heightIn(min = 48.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            if (browser.selecting) Checkbox(selected, null)
            if (browser.trash || browser.selecting || browser.layout == "Details")
                Thumbnail(entry, browser, playing, Modifier.size(62.dp))
            val kind = if (entry.game) "PGN" else "Position"
            Description(entry.title, "$kind  ·  " + if (selected) "Selected" else details, Modifier.weight(1f))
            Text("›", style = MaterialTheme.typography.headlineMedium)
        }
    } else {
        Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Thumbnail(entry, browser, playing, Modifier.fillMaxWidth().aspectRatio(1f))
            if (browser.selecting) Checkbox(selected, null)
            Description(entry.title, details)
        }
    }
}

@Composable
private fun Thumbnail(item: Item, browser: Browser, playing: Boolean, modifier: Modifier) {
    if (!item.game || browser.trash) {
        BoardPreview(item.fen, modifier)
        return
    }
    val single = browser.replay == "Selected only"
    val target = if (single && !browser.selecting) {
        modifier.clickable(onClickLabel = "Preview game") { browser.preview = item.id }
    } else modifier
    val active = !single || item.id == browser.preview
    val frames by produceState(emptyList<String>(), item.raw, active) {
        value = if (active) withContext(Dispatchers.Default) { Preview.frames(item.raw) } else emptyList()
    }
    var index by rememberSaveable(item.raw, active) { mutableIntStateOf(0) }
    val sequence = frames
    LaunchedEffect(playing, sequence) {
        while (playing && sequence.isNotEmpty()) {
            delay(900)
            index = (index + 1) % sequence.size
        }
    }
    val frame = frames.getOrNull(index)
    if (frame == null) BoardPreview(item.fen, target) else PreviewPieces(frame, target)
}

@Composable
internal fun previewsActive(): Boolean {
    val lifecycle = LocalView.current.findViewTreeLifecycleOwner()?.lifecycle
    var visible by remember(lifecycle) { mutableStateOf(false) }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, _ ->
            visible = lifecycle?.currentState?.isAtLeast(Lifecycle.State.RESUMED) == true
        }
        lifecycle?.addObserver(observer)
        onDispose { lifecycle?.removeObserver(observer) }
    }
    return visible
}

@Composable
internal fun SortPage(browser: Browser, entries: List<Item>, close: () -> Unit) {
    var order by remember { mutableStateOf(browser.order) }
    var layout by remember { mutableStateOf(browser.layout) }
    var replay by remember { mutableStateOf(browser.replay) }
    BackHandler(onBack = close)
    ScrollPage {
        Render("library/view") { part ->
            when (part.id) {
                "header" -> LibraryBar(part[0], close)
                "order" -> {
                    Section(part[0])
                    Choices(listOf("Name", "Added"), order) { order = it }
                }
                "layout" -> {
                    Section(part[0])
                    Choices(listOf("List", "Details", "Small", "Large"), layout) { layout = it }
                }
                "replay" -> {
                    Section(part[0])
                    Choices(listOf("All visible", "Selected only"), replay) { replay = it }
                }
                "sample" -> {
                    val sample = remember(entries, order) {
                        if (order == "Name") entries.sortedBy { it.title.lowercase() } else entries.sortedByDescending { it.id }
                    }
                    Sample(layout, sample)
                    Spacer(Modifier.weight(1f))
                    Copy(if (replay == "Selected only") "Tap a board to preview the game. Tap its title to open."
                        else "Only games replay. Positions stay still.", size = 14)
                }
                "apply" -> {
                    Command(part[0], primary = true) {
                        browser.order = order
                        browser.layout = layout
                        browser.replay = replay
                        close()
                    }
                }
            }
        }
    }
}

@Composable
private fun Sample(layout: String, sample: List<Item>) {
    val area = Modifier.fillMaxWidth().padding(horizontal = 20.dp)
    val gap = Arrangement.spacedBy(12.dp)
    if (layout == "List" || layout == "Details") {
        sample.take(2).forEach { item ->
            Row(area, horizontalArrangement = gap, verticalAlignment = Alignment.CenterVertically) {
                if (layout == "Details") BoardPreview(item.fen, Modifier.size(62.dp))
                Description(item.title, itemDescription(item))
            }
        }
    } else {
        Row(area, horizontalArrangement = gap) {
            repeat(if (layout == "Small") 3 else 2) { index ->
                Column(Modifier.weight(1f)) {
                    sample.getOrNull(index)?.let { item ->
                        BoardPreview(item.fen, Modifier.fillMaxWidth())
                        Description(item.title, itemDescription(item))
                    }
                }
            }
        }
    }
}
