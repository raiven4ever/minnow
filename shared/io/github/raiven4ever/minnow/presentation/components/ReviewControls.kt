package io.github.raiven4ever.minnow.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.raiven4ever.minnow.presentation.theme.green
import io.github.raiven4ever.minnow.presentation.theme.ink
import io.github.raiven4ever.minnow.presentation.theme.muted

@Composable
internal fun MenuLine(
    title: String, detail: String = "", value: String = "",
    icon: (@Composable () -> Unit)? = null, action: (() -> Unit)? = null,
    accessory: (@Composable () -> Unit)? = null
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        val target = if (action == null) Modifier else Modifier.clickable(onClick = action)
        Row(target.fillMaxWidth().heightIn(min = if (detail.isBlank()) 56.dp else 70.dp)
            .padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            icon?.invoke()
            Column(Modifier.weight(1f)) {
                Text(title, color = androidx.compose.material3.LocalContentColor.current,
                    fontWeight = FontWeight.Bold, fontSize = 17.sp, lineHeight = 22.sp, maxLines = 2,
                    overflow = TextOverflow.Ellipsis)
                if (detail.isNotEmpty()) Text(detail, color = muted, fontSize = 14.sp, lineHeight = 20.sp)
            }
            if (value.isNotEmpty()) {
                Text(value, Modifier.widthIn(max = 155.dp), color = green, fontWeight = FontWeight.Bold,
                    fontSize = 15.sp, lineHeight = 19.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            } else if (action != null && accessory == null) Text("›", color = muted, fontSize = 28.sp)
            accessory?.invoke()
        }
        HorizontalDivider(color = ink.copy(alpha = .12f))
    }
}

@Composable
internal fun Notice(message: String, title: String = "", error: Boolean = false) {
    val scheme = MaterialTheme.colorScheme
    val color = if (error) Color(0xfffbe9df) else scheme.secondaryContainer
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)
        .background(color, RoundedCornerShape(10.dp)).padding(14.dp)) {
        if (title.isNotEmpty()) Text(title, color = if (error) scheme.error else green,
            fontWeight = FontWeight.Bold, fontSize = 17.sp)
        Text(message, color = ink, fontSize = 15.sp, lineHeight = 21.sp)
    }
}

@Composable
internal fun Steps(labels: List<String>, enabled: List<Boolean>, click: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        labels.forEachIndexed { i, label ->
            Box(Modifier.weight(1f).clip(RoundedCornerShape(9.dp))
                .background(MaterialTheme.colorScheme.secondaryContainer)
                .clickable(enabled = enabled[i]) { click(i) }.heightIn(min = 48.dp),
                contentAlignment = Alignment.Center) {
                Text(label, color = if (enabled[i]) green else muted, fontSize = 15.sp,
                    fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
internal fun RateBar(title: String, value: String, fraction: Float, action: (() -> Unit)? = null) {
    val target = if (action == null) Modifier else Modifier.clickable(onClick = action)
    Row(Modifier.fillMaxWidth().then(target).padding(horizontal = 20.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text(value, fontWeight = FontWeight.Bold, color = if (action == null) green else ink)
            }
            Spacer(Modifier.height(6.dp))
            val shape = RoundedCornerShape(8.dp)
            Box(Modifier.fillMaxWidth().height(6.dp).background(MaterialTheme.colorScheme.secondaryContainer, shape)) {
                Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(6.dp).background(green, shape))
            }
        }
        if (action != null) Text("›", Modifier.padding(start = 14.dp), color = muted, fontSize = 27.sp)
    }
}

@Composable
internal fun MoveLabel(text: String) {
    Text(text, Modifier.padding(horizontal = 20.dp), textAlign = TextAlign.Center,
        fontSize = 17.sp, fontWeight = FontWeight.Bold, color = ink)
}
