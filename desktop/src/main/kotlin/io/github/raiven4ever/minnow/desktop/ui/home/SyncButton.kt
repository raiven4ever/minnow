package io.github.raiven4ever.minnow.desktop.ui.home

import io.github.raiven4ever.minnow.sdk.Render
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import io.github.raiven4ever.minnow.desktop.LocalSync
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.delay

@Composable
internal fun SyncButton() {
    val peer = LocalSync.current
    var open by remember { mutableStateOf(false) }
    TextButton(onClick = { open = true }) { Text("Sync") }
    if (!open) return
    val status by produceState(peer.status()) {
        while (true) {
            value = peer.status()
            delay(400)
        }
    }
    val dismiss = {
        if (!peer.status().paired) peer.cancel()
        open = false
    }
    AlertDialog(onDismissRequest = dismiss, title = { Text("Sync with Android") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Render("sync/pairing") { part ->
                    when (part.id) {
                        "status" -> {
                            Text(status.message)
                            if (status.last > 0) Text("Last sync " + DateFormat.getDateTimeInstance().format(Date(status.last)))
                        }
                        "connection" -> {
                            when {
                                status.paired -> {
                                    Text("Keep both apps open on the same network to sync automatically.")
                                    TextButton(onClick = peer::syncNow) { Text("Sync now") }
                                    TextButton(onClick = peer::revoke) { Text("Unpair phone") }
                                }
                                status.code.isNotEmpty() -> {
                                    Text("Confirm only if both devices show this code.")
                                    Text(status.code, fontSize = 32.sp)
                                    TextButton(onClick = peer::confirm) { Text("Codes match") }
                                }
                                status.qr.isNotEmpty() -> {
                                    Qr(status.qr)
                                    Text("Open Sync on your phone and scan this code or choose Find nearby PC.")
                                }
                                else -> {
                                    Text("Pairing shares your games and training history over the local network.")
                                    TextButton(onClick = { peer.pair("") }) { Text("Pair phone") }
                                }
                            }
                        }
                    }
                }
            }
        }, confirmButton = { TextButton(onClick = dismiss) { Text("Close") } })
}

@Composable
private fun Qr(text: String) {
    val matrix = remember(text) { QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 1, 1) }
    Canvas(Modifier.size(244.dp)) {
        drawRect(Color.White)
        val step = (size.width / matrix.width).toInt().toFloat()
        val origin = (size.width - step * matrix.width) / 2
        for (x in 0 until matrix.width) for (y in 0 until matrix.height)
            if (matrix[x, y]) drawRect(Color.Black, Offset(origin + x * step, origin + y * step), Size(step, step))
    }
}
