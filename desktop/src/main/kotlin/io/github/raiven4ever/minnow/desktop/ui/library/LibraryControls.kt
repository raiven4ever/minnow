package io.github.raiven4ever.minnow.desktop.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.raiven4ever.minnow.desktop.ui.components.Symbol
import io.github.raiven4ever.minnow.desktop.ui.theme.green
import io.github.raiven4ever.minnow.desktop.ui.theme.ink
import io.github.raiven4ever.minnow.desktop.ui.theme.muted

@Composable
internal fun LibraryBar(title: String, back: () -> Unit, action: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = back) { Symbol("arrow_back", ink, "Back") }
        Text(title, Modifier.weight(1f), fontWeight = FontWeight.ExtraBold,
            fontSize = 23.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        action()
    }
}

@Composable
internal fun Choices(options: List<String>, active: String, select: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp)
        .background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(10.dp)).selectableGroup()) {
        options.forEach { option ->
            val selected = active == option
            Text(
                option,
                Modifier.weight(1f).selectable(selected, role = Role.RadioButton) { select(option) }
                    .padding(3.dp)
                    .background(if (selected) Color.White else Color.Transparent, RoundedCornerShape(8.dp))
                    .padding(vertical = 12.dp),
                fontSize = 14.sp, lineHeight = 18.sp, textAlign = TextAlign.Center,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) green else muted
            )
        }
    }
}

@Composable
internal fun Section(label: String, action: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 10.dp).heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(label.uppercase(), Modifier.weight(1f), fontSize = 12.sp, color = muted,
            fontWeight = FontWeight.Bold)
        action()
    }
}

@Composable
internal fun ActionPair(first: String, second: String, left: () -> Unit, right: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        val face = Modifier.weight(1f).heightIn(min = 46.dp)
        val shape = RoundedCornerShape(10.dp)
        val inset = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp)
        FilledTonalButton(onClick = left, modifier = face, shape = shape, contentPadding = inset) {
            Text(first, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }
        FilledTonalButton(onClick = right, modifier = face, shape = shape, contentPadding = inset) {
            Text(second, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }
    }
}

@Composable
internal fun NameDialog(title: String, initial: String, dismiss: () -> Unit, commit: (String) -> Unit) {
    var name by remember(initial) { mutableStateOf(initial) }
    AlertDialog(onDismissRequest = dismiss, title = { Text(title) },
        text = {
            OutlinedTextField(name, { name = it }, singleLine = true, label = { Text("Name") })
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = { commit(name.trim()) }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text("Cancel") } })
}

@Composable
internal fun Description(title: String, subtitle: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(title, fontWeight = FontWeight.Bold, fontSize = 17.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (subtitle.isNotBlank()) {
            Text(subtitle, color = muted, fontSize = 14.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
    }
}
