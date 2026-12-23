package io.github.raiven4ever.minnow.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.raiven4ever.minnow.android.TrainingController
import io.github.raiven4ever.minnow.android.TrainingController.Choose
import io.github.raiven4ever.minnow.android.TrainingController.Failure
import io.github.raiven4ever.minnow.android.TrainingController.Home
import io.github.raiven4ever.minnow.android.TrainingController.Importing
import io.github.raiven4ever.minnow.android.TrainingController.Loading
import io.github.raiven4ever.minnow.android.TrainingController.Playing
import io.github.raiven4ever.minnow.ui.components.Command
import io.github.raiven4ever.minnow.ui.components.Copy
import io.github.raiven4ever.minnow.ui.components.Heading
import io.github.raiven4ever.minnow.ui.components.Space
import io.github.raiven4ever.minnow.ui.home.HomeScreen
import io.github.raiven4ever.minnow.ui.importing.ChoosePlayer
import io.github.raiven4ever.minnow.ui.importing.ImportProgress
import io.github.raiven4ever.minnow.ui.survival.SurvivalScreen
import io.github.raiven4ever.minnow.ui.theme.ink
import io.github.raiven4ever.minnow.ui.theme.palette

@Composable
internal fun MinnowScreen(state: TrainingController.State, controller: TrainingController, pick: () -> Unit) {
    MaterialTheme(colorScheme = palette) {
        Surface(Modifier.fillMaxSize()) {
            BoxWithConstraints(Modifier.safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
                val height = maxHeight
                key(state.javaClass) {
                    Column(
                        Modifier.widthIn(max = 560.dp).fillMaxWidth()
                            .verticalScroll(rememberScrollState()).heightIn(min = height)
                            .padding(vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        when (state) {
                            is Home -> HomeScreen(state, controller, pick)
                            is Loading -> {
                                Heading(state.title)
                                Space()
                                CircularProgressIndicator()
                                Space()
                            }
                            is Failure -> {
                                Heading("Minnow")
                                Space()
                                Copy(state.message, ink)
                                Space()
                                Command("Import PGN", "upload_file", true, click = pick)
                                Command("Home") { controller.home("") }
                            }
                            is Choose -> ChoosePlayer(state, controller)
                            is Importing -> ImportProgress(state, controller)
                            is Playing -> SurvivalScreen(
                                state, controller, Modifier.sizeIn(maxWidth = minOf(520.dp, height))
                            )
                        }
                    }
                }
            }
        }
    }
}
