package io.github.raiven4ever.minnow.presentation.library

import androidx.compose.material3.*
import androidx.compose.runtime.*
import io.github.raiven4ever.minnow.desktop.LocalWindow
import java.awt.FileDialog
import java.awt.Frame
import java.io.IOException

@Composable
internal fun PgnExport(pgn: String) {
    val parent = LocalWindow.current
    var error by remember { mutableStateOf(false) }
    TextButton(onClick = {
        val picker = FileDialog(parent as Frame, "Export game", FileDialog.SAVE)
        picker.file = "Minnow.pgn"
        picker.isVisible = true
        try {
            picker.files.firstOrNull()?.writeText(pgn)
        } catch (_: IOException) {
            error = true
        } finally {
            picker.dispose()
        }
    }) { Text("Export .pgn") }
    if (error) AlertDialog(onDismissRequest = { error = false }, title = { Text("Could not save file") },
        confirmButton = { TextButton({ error = false }) { Text("Close") } })
}
