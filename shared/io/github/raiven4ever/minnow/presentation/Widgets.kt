package io.github.raiven4ever.minnow.presentation

import androidx.compose.foundation.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.text.style.TextOverflow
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.KeyboardType
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

@Composable
internal fun Node.Widget(modifier: Modifier) {
    val label = text()
    val value = text("value")
    val options = list("options").map { it.toString() }
    val enabled = flag("enabled", true)
    when (kind) {
        "timeline" -> Timeline()
        "heading" -> Heading(label)
        "title" -> Title(label)
        "text" -> Label(modifier)
        "copy" -> Copy(label, tint(muted), number("size", 18))
        "description" -> Description(label, text("detail"), modifier)
        "notice" -> Notice(label, text("title"), flag("error"))
        "move" -> MoveLabel(label)
        "divider" -> HorizontalDivider(Modifier.padding(horizontal = number("inset").dp))
        "command" -> Command(label, style.data["icon"] as? String, style.flag("primary"), style.flag("enabled", true), click)
        "link" -> TextButton(click, enabled = enabled) { Text(label) }
        "icon" -> if ("event" in data) IconButton(click) { Symbol(value, tint(), label) } else Symbol(value, tint())
        "pair" -> ActionPair(label, text("second"), click, dismiss)
        "menu" -> Menu()
        "rate" -> RateBar(label, value, fraction("fraction"), click.takeIf { "event" in data })
        "card" -> Entry()
        "choices" -> Choices(options, options[number("active") - 1]) { send(options.indexOf(it) + 1) }
        "steps" -> Steps(options, list("enabled").map { it == true }) { send(it + 1) }
        "spinner" -> CircularProgressIndicator()
        "progress" -> {
            val box = Modifier.fillMaxWidth().padding(horizontal = number("inset").dp)
            if ("fraction" in data) LinearProgressIndicator({ fraction("fraction") }, box, tint(green))
            else LinearProgressIndicator(box)
        }
        "slider" -> Slider(fraction("value"), { send(it.roundToInt()) },
            valueRange = fraction("min")..fraction("max"), steps = number("steps"))
        "piece" -> PieceIcon(value.first(), modifier.aspectRatio(1f)
            .then(if (flag("selected")) Modifier.border(2.dp, green) else Modifier)
            .semantics { contentDescription = label }.clickable(onClick = click).padding(4.dp))
        "qr" -> Qr(value, number("size"))
        "export" -> PgnExport(label)
        "grade" -> GradeLabel(label, value)
        "countdown" -> Countdown(label, (data["due"] as Number).toLong())
        "dialog", "prompt", "confirm", "promote" -> Modal()
        else -> Input(label, value, options)
    }
}

@Composable
private fun Node.Menu() {
    val s = style
    val icon: (@Composable () -> Unit)? = when {
        "board" in s.data -> ({ s.field("board").Board(Modifier.size(s.number("size", 62).dp)) })
        "piece" in s.data -> ({ PieceIcon(s.text("piece").first(), Modifier.size(54.dp)
            .background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(10.dp)).padding(6.dp)) })
        else -> null
    }
    val button = children().firstOrNull()
    val accessory: (@Composable () -> Unit)? = if (button == null) null else ({
        TextButton(button.click, Modifier.semantics { contentDescription = button.text() }) {
            Text(button.text("short"), fontWeight = FontWeight.Bold)
        }
    })
    val tint = if (s.flag("error")) MaterialTheme.colorScheme.error else LocalContentColor.current
    CompositionLocalProvider(LocalContentColor provides tint) {
        MenuLine(text(), s.text("detail"), s.text("value"), icon, click.takeIf { "event" in data }, accessory)
    }
}

@Composable
private fun Node.Input(label: String, value: String, options: List<String>) {
    val checked = flag("checked")
    val s = style
    when (kind) {
        "field" -> OutlinedTextField(value, { send(it) }, label = { Text(label) },
            modifier = Modifier.padding(horizontal = s.number("inset").dp).then(if (s.flag("fill")) Modifier.fillMaxWidth() else Modifier),
            singleLine = !s.flag("multiline"), minLines = s.number("minLines", 1),
            maxLines = s.number("maxLines", Int.MAX_VALUE), isError = s.flag("error"))
        "radioField" -> Row(verticalAlignment = Alignment.CenterVertically) {
            RadioButton(checked, click, Modifier.semantics { contentDescription = "Use $label" })
            OutlinedTextField(value, { send(it, "other") }, label = { Text(label) }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), isError = "error" in data,
                supportingText = if ("error" in data) ({ Text(text("error")) }) else null)
        }
        "checkbox", "switch" -> {
            val box = kind == "checkbox"
            val role = if (box) Role.Checkbox else Role.Switch
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
                .toggleable(checked, role = role) { send(it) }.padding(horizontal = 20.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                if (box) Checkbox(checked, null)
                Text(label, Modifier.weight(1f))
                if (!box) Switch(checked, null)
            }
        }
        "dropdown" -> Box {
            var expanded by remember { mutableStateOf(false) }
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
                .clickable(role = Role.DropdownList) { expanded = true }
                .padding(horizontal = s.number("inset", 20).dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(label, Modifier.weight(1f))
                Text(value, Modifier.weight(if (value.length > 9) 1.1f else .6f, fill = false), color = green, fontWeight = FontWeight.Bold,
                    textAlign = androidx.compose.ui.text.style.TextAlign.End, maxLines = 3, overflow = TextOverflow.Ellipsis)
                Text("▾", color = green)
            }
            DropdownMenu(expanded, { expanded = false }, containerColor = MaterialTheme.colorScheme.surface) {
                options.forEach { option ->
                    DropdownMenuItem(text = { Text(option) }, onClick = {
                        expanded = false
                        send(option)
                    })
                }
            }
        }
        "disclosure" -> TextButton(click, Modifier.fillMaxWidth()) {
            if ("detail" in data) Description(label, text("detail"), Modifier.weight(1f))
            else Text(label, Modifier.weight(1f))
            Text("›")
        }
        else -> error("Unsupported control $kind")
    }
}

@Composable
private fun Countdown(label: String, due: Long) {
    val remaining by produceState(0L, due) {
        do {
            value = ((due - System.currentTimeMillis() + 999) / 1000).coerceAtLeast(0)
            delay(1000)
        } while (value > 0)
    }
    Copy(label + "%02d:%02d".format(remaining / 60, remaining % 60), size = 15)
}
