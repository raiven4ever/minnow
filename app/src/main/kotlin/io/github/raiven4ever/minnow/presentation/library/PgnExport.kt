package io.github.raiven4ever.minnow.presentation.library

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import io.github.raiven4ever.minnow.android.PgnOutput
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun PgnExport(pgn: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val create = ActivityResultContracts.CreateDocument("application/x-chess-pgn")
    val picker = rememberLauncherForActivityResult(create) { uri ->
        if (uri != null) scope.launch {
            val message = try {
                withContext(Dispatchers.IO) { PgnOutput.write(context, uri, pgn) }
                "PGN exported"
            } catch (_: IOException) {
                "Could not write the PGN. Choose another location."
            } catch (_: SecurityException) {
                "Access denied. Choose another location."
            }
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        }
    }
    TextButton(onClick = { picker.launch("Minnow.pgn") }) { Text("Export .pgn") }
}
