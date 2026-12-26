package io.github.raiven4ever.minnow.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap

@Composable
internal fun artwork(): (String, Int, Float) -> ImageBitmap = ::artwork

private fun artwork(name: String, pixels: Int, scale: Float = 1f): ImageBitmap {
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
