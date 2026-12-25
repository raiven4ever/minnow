package io.github.raiven4ever.minnow.desktop.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.raiven4ever.minnow.desktop.ui.theme.muted

@Composable
internal fun ColumnScope.Space() = Spacer(Modifier.weight(1f))

@Composable
internal fun Heading(value: String) {
    Text(value, Modifier.fillMaxWidth().padding(horizontal = 20.dp),
        fontSize = 32.sp, lineHeight = 38.sp, fontWeight = FontWeight.Black)
}

@Composable
internal fun Title(value: String) {
    Text(value, Modifier.padding(horizontal = 20.dp), textAlign = TextAlign.Center,
        fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.Black)
}

@Composable
internal fun Copy(value: String, color: Color = muted, size: Int = 18) {
    Text(value, Modifier.padding(horizontal = 20.dp), color,
        fontSize = size.sp, textAlign = TextAlign.Center)
}

@Composable
internal fun Symbol(name: String, tint: Color, label: String? = null) {
    val px = with(LocalDensity.current) { 24.dp.roundToPx() }
    val icon = remember(name, px) { artwork(name, px) }
    Image(icon, label, Modifier.size(24.dp), colorFilter = ColorFilter.tint(tint))
}

@Composable
internal fun Command(
    title: String, icon: String? = null, primary: Boolean = false,
    enabled: Boolean = true, click: () -> Unit
) {
    Button(
        onClick = click, enabled = enabled, shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).heightIn(min = 46.dp),
        colors = if (primary) ButtonDefaults.buttonColors() else ButtonDefaults.filledTonalButtonColors()
    ) {
        if (icon != null) {
            Symbol(icon, LocalContentColor.current)
            Spacer(Modifier.width(8.dp))
        }
        Text(title, fontSize = 18.sp, fontWeight = FontWeight.Bold, lineHeight = 24.sp)
    }
}

internal fun artwork(name: String, pixels: Int, scale: Float = 1f): ImageBitmap {
    val raw = checkNotNull(object {}.javaClass.getResourceAsStream("/symbols/$name.svg")).use { it.readBytes() }
    org.jetbrains.skia.Data.makeFromBytes(raw).use { bytes ->
        org.jetbrains.skia.svg.SVGDOM(bytes).use { svg ->
            org.jetbrains.skia.Surface.makeRasterN32Premul(pixels, pixels).use { surface ->
                val canvas = surface.canvas
                val margin = pixels * (1f - scale) / 2f
                canvas.translate(margin, margin)
                val factor = pixels / 24f * scale
                canvas.scale(factor, factor)
                svg.setContainerSize(24f, 24f)
                svg.render(canvas)
                return surface.makeImageSnapshot().use { it.toComposeImageBitmap() }
            }
        }
    }
}
