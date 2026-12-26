package io.github.raiven4ever.minnow

import android.content.Intent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import io.github.raiven4ever.minnow.android.LuauRuntime
import io.github.raiven4ever.minnow.sdk.FeatureBundle
import io.github.raiven4ever.minnow.session.PeerSync
import io.github.raiven4ever.minnow.ui.home.LocalSync
import io.github.raiven4ever.minnow.android.Mobile
import io.github.raiven4ever.minnow.session.SavedState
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
import io.github.raiven4ever.minnow.session.TrainingController
import io.github.raiven4ever.minnow.ui.MinnowScreen

internal val LocalFeatures = compositionLocalOf<FeatureBundle?> { null }

class MainActivity : ComponentActivity() {
    private lateinit var runtime: LuauRuntime
    private var features by mutableStateOf<FeatureBundle?>(null)
    private lateinit var sync: PeerSync
    private lateinit var controller: TrainingController
    private var screen by mutableStateOf<TrainingController.State?>(null)
    private val picker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) controller.imports.read { PgnInput.payload(this, Intent().setData(uri)) }
    }

    private val libraryPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) controller.library.imports.read { PgnInput.payload(this, Intent().setData(uri)) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val platform = Mobile(this)
        runtime = LuauRuntime(this) { features = it }
        controller = TrainingController(platform) { screen = it }
        sync = PeerSync(platform, controller.sync, null) {
            runOnUiThread { if (!isDestroyed && screen is TrainingController.Home) controller.home("") }
        }
        controller.open(savedInstanceState?.let(Mobile::restore),
            if (PgnInput.hasShare(intent)) { { PgnInput.payload(this, intent) } } else null)
        setContent {
            val current = screen ?: return@setContent
            BackHandler(current !is TrainingController.Home) { controller.navigation.back(current) }
            CompositionLocalProvider(LocalSync provides sync, LocalFeatures provides features) {
                MinnowScreen(current, controller, { picker.launch(arrayOf("*/*")) }) {
                    libraryPicker.launch(arrayOf("*/*"))
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (PgnInput.hasShare(intent)) controller.imports.read { PgnInput.payload(this, intent) }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        val saved = SavedState()
        controller.save(saved)
        Mobile.save(saved, outState)
        super.onSaveInstanceState(outState)
    }

    override fun onStart() {
        super.onStart()
        controller.setForeground(true)
        sync.setForeground(true)
    }

    override fun onStop() {
        controller.setForeground(false)
        sync.setForeground(false)
        super.onStop()
    }

    override fun onDestroy() {
        runtime.close()
        sync.close()
        controller.close()
        super.onDestroy()
    }
}
