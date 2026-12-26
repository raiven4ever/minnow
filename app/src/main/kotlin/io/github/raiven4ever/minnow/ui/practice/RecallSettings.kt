package io.github.raiven4ever.minnow.ui.practice

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import io.github.raiven4ever.minnow.session.Practice
import io.github.raiven4ever.minnow.LocalFeatures
import io.github.raiven4ever.minnow.session.Recall
import io.github.raiven4ever.minnow.session.RecallLab
import io.github.raiven4ever.minnow.training.Fsrs
import io.github.raiven4ever.minnow.training.RecallOptions.Key
import io.github.raiven4ever.minnow.training.RecallOptions.Section
import kotlinx.coroutines.delay

@Composable
internal fun StudyTimer(recall: Recall, view: Recall.View) {
    val options = recall.deck.options
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    if (options.enabled(Key.TIMER)) {
        val seconds by produceState(recall.timerSeconds(), view.card, lifecycle) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    value = recall.timerSeconds()
                    delay(250L)
                }
            }
        }
        Text(android.text.format.DateUtils.formatElapsedTime(seconds))
    }
    val advance = options.number(Key.AUTO)
    if (view.graded && advance > 0) LaunchedEffect(view.card, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            delay(advance * 1000L)
            recall.next()
        }
    }
}

@Composable
internal fun RecallSettings(host: Practice, deck: Recall.Deck, busy: Boolean) {
    var open by remember(deck) { mutableStateOf(false) }
    TextButton(enabled = !busy, onClick = { open = true }) { Text("Settings") }
    if (open) SettingsDialog(host, deck, busy) { open = false }
}

@Composable
private fun SettingsDialog(host: Practice, deck: Recall.Deck, busy: Boolean, close: () -> Unit) {
    val draft = remember { deck.options.edit(System.currentTimeMillis()).toList().toMutableStateMap() }
    var current by remember { mutableStateOf<Section?>(null) }
    val section = current
    val valid = draft.all { (key, value) -> key.error(value).isEmpty() }
    val before = remember(section) { draft.toMap() }
    val back = {
        if (section == null) close()
        else {
            draft.putAll(before)
            current = null
        }
    }
    AlertDialog(
        onDismissRequest = { if (!busy) back() },
        title = { Text(section?.title ?: "Recall settings") },
        text = {
            key(section) {
                Column(Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (section == null) {
                        Section.entries.forEach { item ->
                            TextButton(onClick = { current = item }, modifier = Modifier.fillMaxWidth()) {
                                Text(item.title, Modifier.weight(1f))
                                Text("›")
                            }
                            HorizontalDivider()
                        }
                    } else SectionFields(section, draft, host.recall)
                }
            }
        },
        dismissButton = {
            TextButton(enabled = !busy, onClick = back) { Text(if (section == null) "Cancel" else "Back") }
        },
        confirmButton = {
            TextButton(enabled = valid && !busy, onClick = {
                if (section == null) {
                    host.recall.save(draft.toMap())
                    close()
                } else current = null
            }) { Text(if (section == null) "Save" else "Done") }
        }
    )
}

@Composable
private fun SectionFields(section: Section, draft: MutableMap<Key, String>, recall: Recall) {
    val description = LocalFeatures.current?.fields(section)
    val keys = description?.keys() ?: Key.entries.filter { it.section == section }
    val hint = description?.hint() ?: when (section) {
        Section.LIMITS -> "New puzzles count toward reviews by default. Leave today’s fields blank to use daily limits."
        Section.LEARNING -> "Separate steps with spaces, e.g. 1m 10m. Use s, m, h or d. Leave blank for FSRS timing."
        Section.SCHEDULE -> "Choose lighter days for future reviews. Some puzzles may still fall on those days."
        Section.ORDER -> "Due learning steps come first. These options apply to the rest of your queue."
        Section.STUDY -> "The time limit caps statistics. You can always take longer to solve."
        Section.ADVANCED -> "FSRS-6 uses 21 weights. Leave blank for defaults. " +
            "Rescheduling changes saved review dates when you change the model."
    }
    Text(hint, style = MaterialTheme.typography.bodyMedium)
    keys.forEach { field ->
        key(field) { OptionField(field, draft.getValue(field)) { draft[field] = it } }
    }
    if (section == Section.ADVANCED) LabControls(recall, draft)
    TextButton(onClick = { keys.forEach { draft[it] = it.initial } }) { Text("Reset section") }
}

@Composable
private fun OptionField(field: Key, value: String, change: (String) -> Unit) {
    if (field.choices.isEmpty()) {
        val error = field.error(value)
        OutlinedTextField(value, change, label = { Text(field.label) }, modifier = Modifier.fillMaxWidth(),
            singleLine = field != Key.PARAMS, isError = error.isNotEmpty())
        if (error.isNotEmpty()) Text(error, color = MaterialTheme.colorScheme.error)
    } else {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(field.label, Modifier.weight(1f))
            Box {
                var expanded by remember { mutableStateOf(false) }
                TextButton(onClick = { expanded = true }) { Text(value) }
                DropdownMenu(expanded, { expanded = false }) {
                    field.choices.forEach { option ->
                        DropdownMenuItem(text = { Text(option) }, onClick = {
                            change(option)
                            expanded = false
                        })
                    }
                }
            }
        }
    }
}

@Composable
private fun LabControls(recall: Recall, draft: MutableMap<Key, String>) {
    var report by remember { mutableStateOf("") }
    var working by remember { mutableStateOf(false) }
    TextButton(onClick = { draft[Key.PARAMS] = Fsrs.DEFAULTS }) { Text("Show default weights") }
    RecallLab.Task.entries.forEach { task ->
        TextButton(enabled = !working && draft.all { (key, value) -> key.error(value).isEmpty() }, onClick = {
            working = true
            report = "Computing…"
            val inputs = draft.toMap()
            recall.analyze(task, inputs) { result ->
                working = false
                if (inputs == draft) {
                    report = result.report
                    if (result.parameters.isNotEmpty()) draft[Key.PARAMS] = result.parameters
                } else report = "Settings changed. Run again for updated results."
            }
        }) { Text(task.label) }
    }
    if (report.isNotEmpty()) Text(report)
}
