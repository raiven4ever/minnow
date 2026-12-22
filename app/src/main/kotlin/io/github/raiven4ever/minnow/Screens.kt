package io.github.raiven4ever.minnow

import androidx.compose.foundation.Image
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.raiven4ever.minnow.TrainingController.Choose
import io.github.raiven4ever.minnow.TrainingController.Failure
import io.github.raiven4ever.minnow.TrainingController.Home
import io.github.raiven4ever.minnow.TrainingController.Importing
import io.github.raiven4ever.minnow.TrainingController.Loading
import io.github.raiven4ever.minnow.TrainingController.Playing

private const val GREEN_ARGB = 0xff395f3b
private const val INK_ARGB = 0xff20291f
private const val MUTED_ARGB = 0xff586457
private const val TONAL_ARGB = 0xffe8ede4
private const val PAPER_ARGB = 0xfff8f8f4

internal val green = Color(GREEN_ARGB)
internal val ink = Color(INK_ARGB)
internal val muted = Color(MUTED_ARGB)
private val palette = lightColorScheme(
    primary = green, onPrimary = Color.White, secondaryContainer = Color(TONAL_ARGB),
    onSecondaryContainer = green, surface = Color(PAPER_ARGB), onSurface = ink
)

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
                            is Home -> TrainingHome(state, controller, pick)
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
                            is Playing -> Game(state, controller, Modifier.sizeIn(maxWidth = minOf(520.dp, height)))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.TrainingHome(state: Home, controller: TrainingController, pick: () -> Unit) {
    Heading("minnow")
    Space()
    Title("Your training")
    Text(if (state.count < 0) "…" else state.count.toString(),
        color = green, fontSize = 36.sp, fontWeight = FontWeight.Black)
    Copy(if (state.count == 1) stringResource(R.string.position) else "Positions to train", ink)
    if (state.message.isNotEmpty()) Copy(state.message)
    else if (state.count == 0) Copy(stringResource(R.string.empty_queue))
    Space()
    Copy("You can also share a PGN from Chess.com.", size = 14)
    Command("Survive", primary = state.count > 0, enabled = state.count > 0) {
        controller.start(null)
    }
    Command("Import PGN", "upload_file", state.count == 0,
        enabled = state.count >= 0, click = pick)
}

@Composable
private fun ColumnScope.ImportProgress(state: Importing, controller: TrainingController) {
    Heading("Import PGN")
    Space()
    Title("Analyzing game")
    Copy("Stockfish is checking your moves for blunders.")
    Copy(state.player, green, 14)
    Title(if (state.total == 0) "…" else stringResource(R.string.progress, state.done, state.total))
    val bar = Modifier.fillMaxWidth().padding(horizontal = 20.dp)
    if (state.total == 0) LinearProgressIndicator(bar)
    else LinearProgressIndicator({ state.done.toFloat() / state.total }, bar)
    Copy("Your moves analyzed", size = 14)
    Space()
    Copy("This runs on your device.", size = 14)
    Command("Cancel import") { controller.home("") }
}

@Composable
internal fun ColumnScope.Space() = Spacer(Modifier.weight(1f))

@Composable
private fun Heading(value: String) {
    Text(value, Modifier.fillMaxWidth().padding(horizontal = 20.dp),
        fontSize = 32.sp, lineHeight = 38.sp, fontWeight = FontWeight.Black)
}

@Composable
private fun Title(value: String) {
    Text(value, Modifier.padding(horizontal = 20.dp), textAlign = TextAlign.Center,
        fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.Black)
}

@Composable
internal fun Copy(value: String, color: Color = muted, size: Int = 18) {
    Text(value, Modifier.padding(horizontal = 20.dp), color,
        fontSize = size.sp, textAlign = TextAlign.Center)
}

@Composable
internal fun Symbol(name: String, tint: Color, label: String? = null) {
    val assets = LocalContext.current.assets
    val px = with(LocalDensity.current) { 24.dp.roundToPx() }
    val icon = remember(name, px) { artwork(assets, name, px) }
    Image(icon, label, Modifier.size(24.dp), colorFilter = ColorFilter.tint(tint))
}

@Composable
internal fun Command(
    title: String, icon: String? = null, primary: Boolean = false,
    enabled: Boolean = true, click: () -> Unit
) {
    Button(
        onClick = click, enabled = enabled, shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).heightIn(min = 58.dp),
        colors = if (primary) ButtonDefaults.buttonColors() else ButtonDefaults.filledTonalButtonColors()
    ) {
        if (icon != null) {
            Symbol(icon, LocalContentColor.current)
            Spacer(Modifier.width(8.dp))
        }
        Text(title, fontSize = 18.sp, lineHeight = 24.sp)
    }
}

@Composable
private fun ColumnScope.ChoosePlayer(state: Choose, controller: TrainingController) {
    val first = state.saved == null
    var save by rememberSaveable(state.game) { mutableStateOf(first) }
    Heading("Import PGN")
    Title("Which player are you?")
    if (first) Copy("We’ll remember your choice for future imports.")
    else {
        Copy("Neither player matches ${state.saved}. Choose your side for this game.")
        Row(Modifier.toggleable(save, role = Role.Checkbox) { save = it }.heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Checkbox(save, null)
            Text(stringResource(R.string.remember), Modifier.padding(start = 10.dp))
        }
    }
    Space()
    Command("White   ·   ${state.game.white}") { controller.imports.analyze(state.game, true, save) }
    Command("Black   ·   ${state.game.black}") { controller.imports.analyze(state.game, false, save) }
    Space()
    Command("Cancel") { controller.home("") }
}
