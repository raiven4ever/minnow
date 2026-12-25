package io.github.raiven4ever.minnow.desktop.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.raiven4ever.minnow.chess.Chess
import io.github.raiven4ever.minnow.session.*
import io.github.raiven4ever.minnow.session.TrainingController.*
import io.github.raiven4ever.minnow.desktop.ui.analysis.StudyScreen
import io.github.raiven4ever.minnow.desktop.ui.board.ChessBoard
import io.github.raiven4ever.minnow.desktop.ui.components.*
import io.github.raiven4ever.minnow.desktop.ui.home.HomeScreen
import io.github.raiven4ever.minnow.desktop.ui.importing.*
import io.github.raiven4ever.minnow.desktop.ui.library.LibraryScreen
import io.github.raiven4ever.minnow.desktop.ui.practice.PracticeScreen
import io.github.raiven4ever.minnow.desktop.ui.survival.SurvivalScreen
import io.github.raiven4ever.minnow.desktop.ui.theme.*

@Composable
internal fun MinnowScreen(state: TrainingController.State, controller: TrainingController,
                          pick: () -> Unit, libraryPick: () -> Unit) {
    val pages = rememberSaveableStateHolder()
    MaterialTheme(colorScheme = palette) {
        Surface(Modifier.fillMaxSize(), color = Color(0xffe9eee6)) {
            BoxWithConstraints(Modifier.fillMaxSize().padding(22.dp), contentAlignment = Alignment.Center) {
                if (state is LibraryController.Screen) {
                    Surface(shape = RoundedCornerShape(14.dp)) {
                        pages.SaveableStateProvider("library") { LibraryScreen(state, controller.library, libraryPick) }
                    }
                    return@BoxWithConstraints
                }
                val game = controller.practice
                val page = (state as? Practice.Screen)?.page
                val withBoard = state is Playing || state is StudyController.Study || state is Home ||
                    page in listOf(Practice.Page.EDITOR, Practice.Page.GAME, Practice.Page.REVIEW)
                val width = if (withBoard) (maxWidth * .36f).coerceIn(380.dp, 452.dp) else minOf(680.dp, maxWidth)
                val height = maxHeight
                val board = minOf(maxWidth - width - 24.dp, maxHeight, 960.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (withBoard) Box(Modifier.size(board)) { DesktopBoard(state, controller, game) }
                    Surface(Modifier.width(width).height(if (withBoard) minOf(height, maxOf(board, 630.dp)) else height),
                        shape = RoundedCornerShape(14.dp)) {
                        key(state.javaClass, page) {
                            val scroll = rememberScrollState()
                            Box(Modifier.fillMaxSize()) {
                                val material = page == Practice.Page.MATERIAL
                                Column(Modifier.fillMaxSize().then(if (material) Modifier else Modifier.verticalScroll(scroll))
                                    .padding(vertical = 10.dp, horizontal = 10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    when (state) {
                                        is Practice.Screen -> PracticeScreen(state, game)
                                        is StudyController.Study -> StudyScreen(state, controller)
                                        is Home -> HomeScreen(state, controller, pick)
                                        is Playing -> SurvivalScreen(state, controller)
                                        is Loading -> { Heading(state.title); CircularProgressIndicator() }
                                        is Failure -> {
                                            Heading("Minnow")
                                            Copy(state.message, ink)
                                            Command("Import PGN", primary = true, click = pick)
                                            Command("Home") { controller.home("") }
                                        }
                                        is Choose -> ChoosePlayer(state, controller)
                                        is Importing -> ImportProgress(state, controller)
                                    }
                                }
                                if (!material) VerticalScrollbar(rememberScrollbarAdapter(scroll),
                                    Modifier.align(Alignment.CenterEnd).fillMaxHeight())
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DesktopBoard(state: TrainingController.State, host: TrainingController, game: Practice) {
    val area = Modifier.fillMaxSize()
    when (state) {
        is Home -> {
            val board = remember { Chess() }
            ChessBoard(Position(board.board, true, -1, 0, null, null), area) {
                host.navigation.analysis()
                host.study.tap(it)
            }
        }
        is Playing -> ChessBoard(state.position, area) { host.game()?.tap(it) }
        is StudyController.Study -> ChessBoard(state.position, area, host.study::tap)
        is Practice.Screen -> when (state.page) {
            Practice.Page.GAME -> ChessBoard(game.game.view.position, area) {
                if (game.game.view.result.isEmpty()) game.game.tap(it)
            }
            Practice.Page.REVIEW -> ChessBoard(game.recall.view().position, area, game.recall.actions::tap)
            Practice.Page.EDITOR -> {
                val draft = game.editor.draft
                val view = draft.view()
                ChessBoard(Position(view.board, view.bottom, view.selected, 0, null, null), area) {
                    draft.tap(it)
                    game.show(Practice.Page.EDITOR)
                }
            }
            else -> Unit
        }
    }
}
