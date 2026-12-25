package io.github.raiven4ever.minnow.ui

import io.github.raiven4ever.minnow.session.LibraryController
import io.github.raiven4ever.minnow.session.Practice
import io.github.raiven4ever.minnow.ui.practice.PracticeScreen
import io.github.raiven4ever.minnow.session.StudyController
import io.github.raiven4ever.minnow.ui.library.LibraryScreen
import io.github.raiven4ever.minnow.ui.analysis.StudyScreen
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
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.raiven4ever.minnow.session.TrainingController
import io.github.raiven4ever.minnow.session.TrainingController.Choose
import io.github.raiven4ever.minnow.session.TrainingController.Failure
import io.github.raiven4ever.minnow.session.TrainingController.Home
import io.github.raiven4ever.minnow.session.TrainingController.Importing
import io.github.raiven4ever.minnow.session.TrainingController.Loading
import io.github.raiven4ever.minnow.session.TrainingController.Playing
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
internal fun MinnowScreen(
    state: TrainingController.State,
    controller: TrainingController,
    pick: () -> Unit,
    libraryPick: () -> Unit
) {
    val pages = rememberSaveableStateHolder()
    MaterialTheme(colorScheme = palette) {
        Surface(Modifier.fillMaxSize()) {
            BoxWithConstraints(Modifier.safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
                if (state is LibraryController.Screen) {
                    pages.SaveableStateProvider("library") { LibraryScreen(state, controller.library, libraryPick) }
                    return@BoxWithConstraints
                }
                val height = maxHeight
                val material = (state as? Practice.Screen)?.page == Practice.Page.MATERIAL
                key(state.javaClass, (state as? Practice.Screen)?.page) {
                    Column(
                        Modifier.widthIn(max = 560.dp).fillMaxWidth()
                            .then(if (material) Modifier.fillMaxSize()
                                else Modifier.verticalScroll(rememberScrollState()))
                            .heightIn(min = height)
                            .padding(top = 4.dp, bottom = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        when (state) {
                            is Practice.Screen -> PracticeScreen(state, controller.practice)
                            is StudyController.Study -> StudyScreen(state, controller)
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
