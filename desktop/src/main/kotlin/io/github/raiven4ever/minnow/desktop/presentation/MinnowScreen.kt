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

internal const val DESKTOP = true

@Composable
internal fun Page(root: Node) {
    Surface(Modifier.fillMaxSize(), color = Color(0xffe9eee6)) {
        BoxWithConstraints(Modifier.fillMaxSize().padding(22.dp), contentAlignment = Alignment.Center) {
            val shape = RoundedCornerShape(14.dp)
            if (root.text("layout") == "full") {
                Surface(shape = shape) { root.Panel(Modifier) }
                return@BoxWithConstraints
            }
            val split = root.frame.position != null
            val width = if (split) (maxWidth * .36f).coerceIn(380.dp, 452.dp) else minOf(680.dp, maxWidth)
            val board = minOf(maxWidth - width - 24.dp, maxHeight, 960.dp)
            val height = if (split) minOf(maxHeight, maxOf(board, 630.dp)) else maxHeight
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.CenterVertically) {
                if (split) Box(Modifier.size(board)) { root.field("board").Board(Modifier.fillMaxSize()) }
                Surface(Modifier.width(width).height(height), shape = shape) {
                    CompositionLocalProvider(LocalScrollbar provides { Scrollbar(it) }) { root.Panel(Modifier.fillMaxSize()) }
                }
            }
        }
    }
}

@Composable
internal fun BoxScope.Scrollbar(state: ScrollState) {
    VerticalScrollbar(rememberScrollbarAdapter(state), Modifier.align(Alignment.CenterEnd).fillMaxHeight())
}
