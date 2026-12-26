package io.github.raiven4ever.minnow.presentation.components

import android.content.res.AssetManager
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.createBitmap
import com.caverock.androidsvg.SVG

@Composable
internal fun artwork(): (String, Int, Float) -> ImageBitmap {
    val assets = LocalContext.current.assets
    return { name, px, scale -> artwork(assets, name, px, scale) }
}

private fun artwork(assets: AssetManager, name: String, pixels: Int, scale: Float = 1f): ImageBitmap {
    val svg = SVG.getFromAsset(assets, "symbols/$name.svg")
    svg.setDocumentWidth(pixels.toFloat())
    svg.setDocumentHeight(pixels.toFloat())
    val bitmap = createBitmap(pixels, pixels)
    val canvas = android.graphics.Canvas(bitmap)
    canvas.scale(scale, scale, pixels / 2f, pixels / 2f)
    svg.renderToCanvas(canvas)
    return bitmap.asImageBitmap()
}
