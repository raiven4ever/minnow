package io.github.raiven4ever.minnow

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*

class MainActivity : ComponentActivity() {
    private lateinit var controller: TrainingController
    private var screen by mutableStateOf<TrainingController.State?>(null)
    private val picker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) controller.read(Intent().setData(uri))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        controller = TrainingController(applicationContext) { screen = it }
        controller.open(savedInstanceState, intent)
        setContent {
            val current = screen ?: return@setContent
            BackHandler(current !is TrainingController.Home) { controller.home() }
            MinnowScreen(current, controller) { picker.launch(arrayOf("*/*")) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        controller.share(intent)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        controller.save(outState)
        super.onSaveInstanceState(outState)
    }

    override fun onStart() {
        super.onStart()
        controller.resume()
    }

    override fun onStop() {
        controller.pause()
        super.onStop()
    }

    override fun onDestroy() {
        controller.close()
        super.onDestroy()
    }
}
