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
import androidx.compose.ui.semantics.*
import io.github.raiven4ever.minnow.engine.Evaluation.Grade

@Composable
internal fun Node.Modal() {
    if (kind == "promote") return PromotionDialog { send(it) }
    val prompt = kind == "prompt"
    var input by remember(text(), text("value")) { mutableStateOf(text("value")) }
    val cancel = if (kind == "dialog") text("cancel") else "Cancel"
    val submit = if (prompt) style.text("confirm").ifEmpty { "Save" } else text("confirm")
    val enabled = if (prompt) input.isNotBlank() else flag("enabled", true)
    AlertDialog(containerColor = MaterialTheme.colorScheme.surface, tonalElevation = 0.dp,
        onDismissRequest = { if (flag("dismissible", true)) dismiss() }, title = { Text(text()) },
        text = {
            when (kind) {
                "prompt" -> OutlinedTextField(input, { input = it }, singleLine = style.number("lines", 1) == 1,
                    minLines = style.number("lines", 1), label = { Text(style.text("label").ifEmpty { "Name" }) })
                "confirm" -> Text(text("detail"))
                else -> key(text()) {
                    val body = Modifier.fillMaxWidth()
                    Column(if (flag("scroll", true)) body.verticalScroll(rememberScrollState()) else body,
                        verticalArrangement = Arrangement.spacedBy(number("spacing", 12).dp)) { Stack(this@Modal) }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { if (prompt) send(input.trim()) else send() }, enabled = enabled) {
                Text(submit, color = if (flag("error")) MaterialTheme.colorScheme.error else LocalContentColor.current)
            }
        },
        dismissButton = if (cancel.isEmpty()) null else ({ TextButton(dismiss) { Text(cancel) } }))
}

@Composable
internal fun GradeLabel(label: String, value: String) {
    val style = Grade.valueOf(value).style()
    Row(Modifier.padding(horizontal = 12.dp).clearAndSetSemantics {
        contentDescription = "$label accuracy"
        liveRegion = LiveRegionMode.Polite
    }, verticalAlignment = Alignment.CenterVertically) {
        Symbol(style.symbol, style.color)
        Text(label, Modifier.padding(start = 8.dp), color = style.color, fontWeight = FontWeight.Black, fontSize = 18.sp)
    }
}

@Composable
internal fun PromotionDialog(promote: (Int) -> Unit) {
        AlertDialog(containerColor = MaterialTheme.colorScheme.surface, tonalElevation = 0.dp,
            onDismissRequest = { promote(-1) }, title = { Text("Promote pawn") },
            text = {
                Column {
                    listOf("Queen", "Rook", "Bishop", "Knight").forEachIndexed { index, piece ->
                        TextButton(onClick = { promote(index) }, Modifier.fillMaxWidth()) {
                            Text(piece)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { promote(-1) }) { Text("Cancel") } })
}

private const val TOP_MOVE_ARGB = 0xff236343
private const val GOOD_ARGB = 0xff446251
private const val INACCURACY_ARGB = 0xff866000
private const val MISTAKE_ARGB = 0xffb3480a
private const val BLUNDER_ARGB = 0xffb12630

private data class GradeStyle(val symbol: String, val color: Color)

private fun Grade.style() = when (this) {
    Grade.Best -> GradeStyle("star", Color(TOP_MOVE_ARGB))
    Grade.Excellent -> GradeStyle("check_circle", Color(TOP_MOVE_ARGB))
    Grade.Good -> GradeStyle("check", Color(GOOD_ARGB))
    Grade.Inaccuracy -> GradeStyle("warning", Color(INACCURACY_ARGB))
    Grade.Mistake -> GradeStyle("error", Color(MISTAKE_ARGB))
    Grade.Blunder -> GradeStyle("cancel", Color(BLUNDER_ARGB))
}
