package io.github.raiven4ever.minnow.presentation

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter

@Composable
internal fun Qr(text: String, pixels: Int) {
    val matrix = remember(text) { QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 1, 1) }
    Canvas(Modifier.size(pixels.dp)) {
        drawRect(Color.White)
        val step = (size.width / matrix.width).toInt().toFloat()
        val origin = (size.width - step * matrix.width) / 2
        for (x in 0 until matrix.width) for (y in 0 until matrix.height)
            if (matrix[x, y]) drawRect(Color.Black, Offset(origin + x * step, origin + y * step), Size(step, step))
    }
}
