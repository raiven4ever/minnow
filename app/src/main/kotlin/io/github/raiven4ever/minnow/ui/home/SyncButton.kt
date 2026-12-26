package io.github.raiven4ever.minnow.ui.home

import io.github.raiven4ever.minnow.sdk.Render
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import io.github.raiven4ever.minnow.session.PeerSync
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.delay

internal val LocalSync = staticCompositionLocalOf<PeerSync> { error("No activity") }

@Composable
internal fun SyncButton() {
    val peer = LocalSync.current
    var open by remember { mutableStateOf(false) }
    TextButton(onClick = { open = true }) { Text("Sync") }
    if (!open) return
    val status by produceState(peer.status(), peer) {
        while (true) {
            value = peer.status()
            delay(400)
        }
    }
    val dismiss = {
        if (!peer.status().paired) peer.cancel()
        open = false
    }
    AlertDialog(onDismissRequest = dismiss, title = { Text("Sync with Windows") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Render("sync/pairing") { part ->
                    when (part.id) {
                        "status" -> {
                            Text(status.message)
                            if (status.last > 0) Text("Last sync " + DateFormat.getDateTimeInstance().format(Date(status.last)))
                        }
                        "connection" -> {
                            if (status.paired) {
                                Text("Chess data syncs while both apps are open on this network.")
                                TextButton(onClick = peer::syncNow) { Text("Sync now") }
                                TextButton(onClick = peer::revoke) { Text("Unpair PC") }
                            } else PairPhone(peer, status)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = dismiss) { Text("Close") } })
}

@Composable
private fun PairPhone(peer: PeerSync, status: PeerSync.Status) {
    val context = LocalContext.current
    var denied by remember { mutableStateOf(false) }
    var scan by remember { mutableStateOf(false) }
    val camera = rememberLauncherForActivityResult(ScanContract()) { result ->
        result.contents?.let(peer::pair)
    }
    val begin = {
        if (scan) camera.launch(ScanOptions().setDesiredBarcodeFormats(ScanOptions.QR_CODE)
            .setPrompt("Scan the code on your PC").setBeepEnabled(false))
        else peer.pair("")
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        denied = !allowed
        if (allowed) begin()
    }
    val request = { useCamera: Boolean ->
        scan = useCamera
        if (Build.VERSION.SDK_INT >= 37 &&
            context.checkSelfPermission(Manifest.permission.ACCESS_LOCAL_NETWORK) != PackageManager.PERMISSION_GRANTED)
            permission.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
        else begin()
    }
    if (status.code.isNotEmpty()) {
        Text("Confirm only if both devices show this code.")
        Text(status.code, fontSize = 30.sp)
        TextButton(onClick = peer::confirm) { Text("Codes match") }
    } else if (!status.pairing) {
        Text("Open Sync on your PC. Pairing shares your games and training history.")
        if (denied) Text("Allow local network access to find your PC.")
        TextButton(onClick = { request(true) }) { Text("Scan QR code") }
        TextButton(onClick = { request(false) }) { Text("Find nearby PC") }
    }
    if (status.pairing) TextButton(onClick = peer::cancel) { Text("Cancel pairing") }
}
