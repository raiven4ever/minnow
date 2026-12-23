package io.github.raiven4ever.minnow.ui.practice

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.unit.dp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.github.raiven4ever.minnow.android.GameSettings
import io.github.raiven4ever.minnow.ui.library.Choices

@Composable
internal fun GameSettingsButton(settings: GameSettings) {
    var open by remember { mutableStateOf(false) }
    TextButton(onClick = { open = true }) { Text("Settings") }
    if (!open) return
    var automatic by remember { mutableStateOf(settings.isAutoSave) }
    val choices = listOf("Automatic", "Manual")
    AlertDialog(
        onDismissRequest = { open = false },
        title = { Text("Bot game settings") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("Save completed games to Library")
                Choices(choices, if (automatic) choices.first() else choices.last()) {
                    automatic = it == choices.first()
                }
                Text(if (automatic) "Every finished game appears in Games."
                    else "Tap Save to Library on the result screen to keep a game.")
                Text("You can always share a PGN. Recall stays opt-in.")
            }
        },
        confirmButton = {
            TextButton(onClick = { settings.isAutoSave = automatic; open = false }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = { open = false }) { Text("Cancel") } }
    )
}
