package io.github.raiven4ever.minnow.presentation

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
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
import io.github.raiven4ever.minnow.session.Workspace
import kotlinx.coroutines.delay

internal typealias Data = Map<*, *>
internal class Node(val frame: Workspace.Frame, val runtime: Workspace, val data: Data = frame.data) {
    fun text(key: String = "text") = data[key] as? String ?: ""
    fun flag(key: String, fallback: Boolean = false) = data[key] as? Boolean ?: fallback
    fun number(key: String, fallback: Int = 0) = (data[key] as? Number)?.toInt() ?: fallback
    fun fraction(key: String) = (data[key] as? Number)?.toFloat() ?: 0f
    fun list(key: String) = data[key] as? List<*> ?: emptyList<Any>()
    fun field(key: String) = Node(frame, runtime, data[key] as? Data ?: emptyMap<String, Any>())
    fun children(key: String = "children") = list(key).map { Node(frame, runtime, it as Data) }
    fun send(value: Any? = null, key: String = "event") {
        if (key in data) runtime.send(number(key), value)
    }
    val kind get() = text("kind")
    val style get() = field("style")
    val click: () -> Unit get() = { send() }
    val dismiss: () -> Unit get() = { send(key = "other") }
}

@Composable
internal fun Display(frame: Workspace.Frame?, runtime: Workspace, problem: String?) {
    MaterialTheme(colorScheme = palette) {
        if (frame == null) {
            if (problem != null) Surface { Text(problem) }
            return@MaterialTheme
        }
        val root = Node(frame, runtime)
        key(root.text("page")) {
            Page(root)
            root.children("overlay").forEach { it.Draw() }
            Timers(root)
        }
    }
}

@Composable
private fun Timers(root: Node) {
    val after = root.field("after")
    val current by rememberUpdatedState(after)
    LaunchedEffect(after.text("key"), after.number("delay")) {
        if ("event" in after.data) {
            delay(after.number("delay").toLong())
            current.send()
        }
    }
    val wake = root.frame.wake
    LaunchedEffect(wake) {
        if (wake > 0 && wake < Long.MAX_VALUE) {
            delay((wake - System.currentTimeMillis()).coerceAtLeast(100))
            root.runtime.send(0, null)
        }
    }
    val tick = root.number("tick")
    LaunchedEffect(tick) {
        while (tick > 0) {
            delay(tick.toLong())
            root.runtime.send(0, null)
        }
    }
}

@Composable
internal fun Node.Panel(modifier: Modifier) {
    if (text("layout") == "full") {
        Column(modifier.widthIn(max = if (DESKTOP) 1180.dp else 560.dp).fillMaxSize().imePadding().padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally) { Stack(this@Panel) }
        return
    }
    val scroll = rememberScrollState()
    val fixed = text("layout") == "fixed"
    Box(modifier) {
        val body = if (fixed) Modifier.fillMaxSize() else Modifier.verticalScroll(scroll)
        val area = if (DESKTOP) Modifier.fillMaxSize().then(body).padding(10.dp)
            else Modifier.widthIn(max = 560.dp).fillMaxWidth().then(body)
                .heightIn(min = LocalHeight.current).padding(top = 4.dp, bottom = 16.dp)
        Column(area, horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (DESKTOP) 6.dp else 9.dp)) { Stack(this@Panel) }
        if (!fixed) LocalScrollbar.current?.invoke(this, scroll)
    }
}

internal val LocalScrollbar = staticCompositionLocalOf<(@Composable BoxScope.(ScrollState) -> Unit)?> { null }
internal val LocalHeight = staticCompositionLocalOf { 520.dp }

@Composable
internal fun Node.Board(modifier: Modifier) {
    frame.position?.let { ChessBoard(it, modifier) { square -> send(square) } }
}
