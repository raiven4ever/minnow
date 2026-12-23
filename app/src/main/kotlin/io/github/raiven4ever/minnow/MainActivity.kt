package io.github.raiven4ever.minnow

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.raiven4ever.minnow.android.PgnInput
import io.github.raiven4ever.minnow.android.TrainingController
import io.github.raiven4ever.minnow.ui.MinnowScreen

class MainActivity : ComponentActivity() {
    private lateinit var controller: TrainingController
    private var screen by mutableStateOf<TrainingController.State?>(null)
    private val picker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) controller.imports.read(Intent().setData(uri))
    }

    private val libraryPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) controller.library.imports.read(Intent().setData(uri))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        controller = TrainingController(this) { screen = it }
        controller.open(savedInstanceState, intent)
        setContent {
            val current = screen ?: return@setContent
            BackHandler(current !is TrainingController.Home) { controller.navigation.back(current) }
            MinnowScreen(current, controller, { picker.launch(arrayOf("*/*")) }) {
                libraryPicker.launch(arrayOf("*/*"))
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (PgnInput.hasShare(intent)) controller.imports.read(intent)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        controller.save(outState)
        super.onSaveInstanceState(outState)
    }

    override fun onStart() {
        super.onStart()
        controller.setForeground(true)
    }

    override fun onStop() {
        controller.setForeground(false)
        super.onStop()
    }

    override fun onDestroy() {
        controller.close()
        super.onDestroy()
    }
}
