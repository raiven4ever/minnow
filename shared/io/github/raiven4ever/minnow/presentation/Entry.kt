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
import io.github.raiven4ever.minnow.training.Preview
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
internal fun Node.Entry() {
    val box = Modifier.fillMaxWidth().combinedClickable(onClick = click,
        onLongClick = if ("longPress" in data) ({ send(key = "longPress") }) else null).padding(vertical = 8.dp)
    if (flag("tile")) {
        Column(box, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Thumbnail(Modifier.fillMaxWidth().aspectRatio(1f))
            Description(text(), text("detail"))
        }
    } else {
        Row(box.heightIn(min = 48.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            if ("selected" in data) Checkbox(flag("selected"), null)
            if ("fen" in data) Thumbnail(Modifier.size(62.dp))
            Description(text(), text("detail"), Modifier.weight(1f))
            Text("›", style = MaterialTheme.typography.headlineMedium)
        }
    }
}

@Composable
private fun Node.Thumbnail(modifier: Modifier) {
    val target = if ("preview" in data) modifier.clickable(onClickLabel = "Preview game") { send(key = "preview") } else modifier
    val raw = text("pgn")
    val frame by produceState<String?>(null, raw) {
        value = null
        if (raw.isNotEmpty()) {
            val frames = withContext(Dispatchers.Default) { Preview.frames(raw) }
            while (frames.isNotEmpty()) for (board in frames) {
                value = board
                delay(900)
            }
        }
    }
    frame?.let { PreviewPieces(it, target) } ?: BoardPreview(text("fen"), target)
}
