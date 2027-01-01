package io.github.raiven4ever.minnow.presentation

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.raiven4ever.minnow.presentation.components.*
import io.github.raiven4ever.minnow.presentation.library.*
import io.github.raiven4ever.minnow.presentation.board.*
import io.github.raiven4ever.minnow.presentation.theme.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.*

@Composable
internal fun Node.Content() {
    val lists = remember { mutableMapOf<String, LazyListState>() }
    children().forEach { node ->
        when (node.kind) {
            "list", "range" -> node.ListPart(lists.getOrPut(node.text("key")) { LazyListState() })
            else -> node.Draw()
        }
    }
}

@Composable
private fun Node.ListPart(state: LazyListState) {
    if (kind == "range") {
        val range by remember(state) {
            derivedStateOf {
                val visible = state.layoutInfo.visibleItemsInfo.filter {
                    it.offset + it.size / 2 in 0 until state.layoutInfo.viewportEndOffset
                }
                "${(visible.firstOrNull()?.index ?: 0) + 1}–${(visible.lastOrNull()?.index ?: 0) + 1}"
            }
        }
        Copy("$range of ${number("count")}", size = 14)
    } else {
        val rows = children()
        val modifier = if ("maxHeight" in data) Modifier.heightIn(max = number("maxHeight").dp)
            else with(checkNotNull(LocalColumn.current)) { Modifier.weight(1f) }
        LazyColumn(modifier, state) { items(rows.size) { rows[it].Draw() } }
    }
}

internal val LocalColumn = staticCompositionLocalOf<ColumnScope?> { null }

@Composable
internal fun ColumnScope.Stack(node: Node) {
    CompositionLocalProvider(LocalColumn provides this) { node.Content() }
}

@Composable
private fun RowScope.Inline(node: Node) {
    node.children().forEach {
        val weight = if (it.kind == "flex" || it.kind == "piece") 1f else it.style.fraction("weight")
        if (it.kind == "flex") Spacer(Modifier.weight(1f))
        else it.Draw(if (weight > 0) Modifier.weight(weight) else Modifier)
    }
}

@Composable
private fun Node.Grid() {
    val state = key(text("page")) { rememberLazyGridState() }
    val entries = children()
    val identities = text("keys")
    val keys = remember(identities) { if (identities.isEmpty()) emptyList() else identities.split(',') }
    val start = number("start")
    val limit = number("limit")
    val loaded = limit - start
    val request by remember(state, start, limit, keys.size) {
        derivedStateOf {
            val first = state.firstVisibleItemIndex
            val last = state.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: first
            val nearEdge = (start > 0 && first < start + 6) || (limit < keys.size && last >= limit - 4)
            if (nearEdge) listOf(first, last - first + 1) else null
        }
    }
    LaunchedEffect(request) { request?.let { send(it) } }
    val cells = when (number("columns")) {
        3 -> GridCells.Adaptive(108.dp)
        2 -> GridCells.Adaptive(164.dp)
        else -> GridCells.Fixed(1)
    }
    LazyVerticalGrid(cells, Modifier.padding(horizontal = number("inset").dp),
        state = state, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(keys.size, key = { checkNotNull(keys[it]) }) { index ->
            if (index in start until limit) {
                CompositionLocalProvider(LocalBoardScroll provides state.isScrollInProgress) { entries[index - start].Draw() }
            }
            else Spacer(Modifier.height(88.dp))
        }
        items(entries.size - loaded, span = { GridItemSpan(maxLineSpan) }) { entries[loaded + it].Draw() }
    }
}

@Composable
private fun Node.Destination() {
    val request = remember { BringIntoViewRequester() }
    val reveal = flag("reveal")
    var highlighted by remember(text("key"), reveal) { mutableStateOf(reveal) }
    LaunchedEffect(text("key"), reveal) {
        if (reveal) {
            withFrameNanos { }
            request.bringIntoView()
            kotlinx.coroutines.delay(1400)
            highlighted = false
        }
    }
    val tint = if (highlighted) MaterialTheme.colorScheme.primary.copy(alpha = .14f) else Color.Transparent
    Column(Modifier.fillMaxWidth().bringIntoViewRequester(request).background(tint, RoundedCornerShape(12.dp)),
        verticalArrangement = Arrangement.spacedBy(8.dp)) { Stack(this@Destination) }
}

@Composable
internal fun Node.Draw(modifier: Modifier = Modifier) {
    when (kind) {
        "row" -> Row(Modifier.fillMaxWidth().padding(style.number("inset").dp, style.number("vertical").dp),
            horizontalArrangement = if (style.flag("evenly")) Arrangement.SpaceEvenly else Arrangement.spacedBy(style.number("spacing").dp),
            verticalAlignment = Alignment.CenterVertically) { Inline(this@Draw) }
        "column", "span" -> Column(modifier.then(if (style.flag("fill")) Modifier.fillMaxWidth() else Modifier)
            .padding(number("inset").dp, style.number("vertical").dp),
            horizontalAlignment = if (style.flag("center")) Alignment.CenterHorizontally else Alignment.Start,
            verticalArrangement = Arrangement.spacedBy(number("spacing").dp)) { Stack(this@Draw) }
        "destination" -> Destination()
        "grid" -> Grid()
        "selectable" -> SelectionContainer { Content() }
        "scroll" -> Column(Modifier.widthIn(max = 640.dp).fillMaxWidth().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(9.dp)) { Stack(this@Draw) }
        "brand" -> Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(text(), Modifier.weight(1f), fontSize = if (DESKTOP) 26.sp else 32.sp, fontWeight = FontWeight.Black)
            Inline(this@Draw)
        }
        "bar" -> LibraryBar(text(), click) { Inline(this@Draw) }
        "section" -> Section(text()) { Inline(this@Draw) }
        "space", "flex" -> Spacer(if ("height" in data) Modifier.height(number("height").dp)
            else with(checkNotNull(LocalColumn.current)) { Modifier.weight(1f) })
        "board" -> if (!flag("primary")) {
            field("board").Board(if ("size" in data) Modifier.size(number("size").dp) else modifier.fillMaxWidth())
        } else if (!DESKTOP) {
            val room = (LocalHeight.current - number("reserve").dp).coerceIn(248.dp, 520.dp)
            Node(frame, runtime).field("board").Board(Modifier.sizeIn(maxWidth = room).fillMaxWidth())
        }
        else -> Widget(modifier)
    }
}

@Composable
internal fun Node.tint(default: Color = LocalContentColor.current) = when (text("color")) {
    "muted" -> muted
    "ink" -> ink
    "green" -> green
    "error" -> MaterialTheme.colorScheme.error
    else -> default
}

@Composable
internal fun Node.Label(modifier: Modifier) {
    val s = style
    val face = when (s.text("style")) {
        "titleMedium" -> MaterialTheme.typography.titleMedium
        "bodyMedium" -> MaterialTheme.typography.bodyMedium
        else -> LocalTextStyle.current
    }
    val weight = when {
        s.flag("black") -> FontWeight.Black
        s.flag("bold") -> FontWeight.Bold
        else -> face.fontWeight
    }
    val align = when (s.text("align")) {
        "center" -> TextAlign.Center
        "end" -> TextAlign.End
        else -> face.textAlign
    }
    val box = modifier.padding(horizontal = s.number("inset").dp).padding(top = s.number("top").dp)
    Text(text(), if (s.flag("live")) box.semantics { liveRegion = LiveRegionMode.Polite } else box,
        color = s.tint(), style = face, fontWeight = weight, textAlign = align,
        fontSize = if ("size" in s.data) s.number("size").sp else face.fontSize,
        lineHeight = if ("lineHeight" in s.data) s.number("lineHeight").sp else face.lineHeight)
}
