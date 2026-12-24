package io.github.raiven4ever.minnow.ui.practice

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.raiven4ever.minnow.android.GameSettings
import io.github.raiven4ever.minnow.engine.Evaluation.Grade
import io.github.raiven4ever.minnow.training.Exercises
import io.github.raiven4ever.minnow.ui.library.Choices

@Composable
internal fun GameSettingsButton(settings: GameSettings, onSaved: () -> Unit = {}) {
    var open by remember { mutableStateOf(false) }
    TextButton(onClick = { open = true }) { Text("Settings") }
    if (!open) return
    var automatic by remember { mutableStateOf(settings.isAutoSave) }
    var grades by remember { mutableStateOf(settings.survivalGrades.toSet()) }
    val choices = listOf("Automatic", "Manual")
    AlertDialog(
        onDismissRequest = { open = false },
        title = { Text("Game settings") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SurvivalFilter(grades) { grades = it }
                HorizontalDivider()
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
            TextButton(enabled = grades.isNotEmpty(), onClick = {
                settings.save(automatic, grades)
                open = false
                onSaved()
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = { open = false }) { Text("Cancel") } }
    )
}

@Composable
private fun SurvivalFilter(grades: Set<Grade>, change: (Set<Grade>) -> Unit) {
    Column {
        Text("Survival moves", style = MaterialTheme.typography.titleMedium)
        Text("Train from positions before these moves. Hiding a position keeps your progress.")
        Grade.entries.forEach { grade ->
            val checked = grade in grades
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(checked, role = Role.Checkbox) {
                    change(if (it) grades + grade else grades - grade)
                },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Checkbox(checked, onCheckedChange = null)
                Text(grade.name)
            }
        }
        if (grades.isEmpty()) Text("Choose at least one classification.", color = MaterialTheme.colorScheme.error)
        TextButton(onClick = { change(Exercises.DEFAULT_GRADES) }) { Text("Reset Survival defaults") }
    }
}
