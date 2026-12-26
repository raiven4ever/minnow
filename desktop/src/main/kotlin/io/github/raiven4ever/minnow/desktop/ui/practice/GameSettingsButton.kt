package io.github.raiven4ever.minnow.desktop.ui.practice

import io.github.raiven4ever.minnow.sdk.Render
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.raiven4ever.minnow.session.GameSettings
import io.github.raiven4ever.minnow.engine.Evaluation.Grade
import io.github.raiven4ever.minnow.engine.SearchLimit.Kind
import io.github.raiven4ever.minnow.training.Exercises
import io.github.raiven4ever.minnow.desktop.ui.library.Choices

@Composable
internal fun GameSettingsButton(settings: GameSettings, onSaved: () -> Unit = {}) {
    var open by remember { mutableStateOf(false) }
    TextButton(onClick = { open = true }) { Text("Settings") }
    if (!open) return
    var automatic by remember { mutableStateOf(settings.isAutoSave) }
    var grades by remember { mutableStateOf(settings.survivalGrades.toSet()) }
    var active by remember { mutableStateOf(settings.survivalLimit.kind()) }
    val amounts = remember { Kind.entries.map { it to settings.amount(it).toString() }.toMutableStateMap() }
    val canSave = grades.isNotEmpty() && amounts.all { (kind, value) -> kind.valid(value) }
    val choices = listOf("Automatic", "Manual")
    AlertDialog(
        onDismissRequest = { open = false },
        title = { Text("Game settings") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Render("play/settings") { part ->
                    when (part.id) {
                        "limits" -> {
                            SurvivalLimits(active, amounts) { active = it }
                            HorizontalDivider()
                        }
                        "filter" -> {
                            SurvivalFilter(grades) { grades = it }
                            HorizontalDivider()
                        }
                        "saving" -> {
                            Text(part[0])
                            Choices(choices, if (automatic) choices.first() else choices.last()) {
                                automatic = it == choices.first()
                            }
                            Text(if (automatic) "Every finished game appears in Games."
                                else "Tap Save to Library on the result screen to keep a game.")
                            Text("You can always share a PGN. Recall stays opt-in.")
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = canSave, onClick = {
                settings.save(automatic, grades, active, amounts)
                open = false
                onSaved()
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = { open = false }) { Text("Cancel") } }
    )
}

@Composable
private fun SurvivalLimits(active: Kind, amounts: MutableMap<Kind, String>, select: (Kind) -> Unit) {
    Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Survival analysis", style = MaterialTheme.typography.titleMedium)
        Text("Stockfish checks moves while you think. Choose one limit per search. Save keeps all three values.")
        Kind.entries.forEach { kind ->
            val label = when (kind) {
                Kind.TIME -> "Time (ms)"
                Kind.DEPTH -> "Depth"
                Kind.NODES -> "Nodes"
            }
            val value = amounts.getValue(kind)
            val invalid = !kind.valid(value)
            Row(verticalAlignment = Alignment.CenterVertically) {
                RadioButton(
                    selected = active == kind,
                    onClick = { select(kind) },
                    modifier = Modifier.semantics { contentDescription = "Use $label" }
                )
                OutlinedTextField(
                    value = value,
                    onValueChange = { amounts[kind] = it },
                    label = { Text(label) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    isError = invalid,
                    supportingText = if (invalid) {
                        { Text("Enter a whole number from 1 to ${kind.maximum}.") }
                    } else null
                )
            }
        }
    }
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
        TextButton(onClick = { change(Exercises.DEFAULT_GRADES) }) { Text("Reset move filter") }
    }
}
