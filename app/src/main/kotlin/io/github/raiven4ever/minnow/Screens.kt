package io.github.raiven4ever.minnow

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.raiven4ever.minnow.TrainingController.*

private val green = Color(0xff395f3b)
private val ink = Color(0xff20291f)
private val muted = Color(0xff586457)
private val palette = lightColorScheme(
    primary = green, onPrimary = Color.White, secondaryContainer = Color(0xffe8ede4),
    onSecondaryContainer = green, surface = Color(0xfff8f8f4), onSurface = ink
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
                            is Home -> {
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
                                    controller.start()
                                }
                                Command("Import PGN", "upload_file", state.count == 0,
                                    enabled = state.count >= 0, click = pick)
                            }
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
                                Command("Home") { controller.home() }
                            }
                            is Choose -> ChoosePlayer(state, controller)
                            is Importing -> {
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
                                Command("Cancel import") { controller.home() }
                            }
                            is Playing -> Game(state, controller, Modifier.sizeIn(maxWidth = minOf(520.dp, height)))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.Space() = Spacer(Modifier.weight(1f))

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
private fun Copy(value: String, color: Color = muted, size: Int = 18) {
    Text(value, Modifier.padding(horizontal = 20.dp), color,
        fontSize = size.sp, textAlign = TextAlign.Center)
}

@Composable
private fun Symbol(name: String, tint: Color, label: String? = null) {
    val assets = LocalContext.current.assets
    val px = with(LocalDensity.current) { 24.dp.roundToPx() }
    val icon = remember(name, px) { artwork(assets, name, px) }
    Image(icon, label, Modifier.size(24.dp), colorFilter = ColorFilter.tint(tint))
}

@Composable
private fun Command(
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
    Command("White   ·   ${state.game.white}") { controller.analyze(state.game, true, save) }
    Command("Black   ·   ${state.game.black}") { controller.analyze(state.game, false, save) }
    Space()
    Command("Cancel") { controller.home() }
}

@Composable
private fun ColumnScope.Game(state: Playing, controller: TrainingController, modifier: Modifier) {
    val session = state.session
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { controller.home() }) { Symbol("arrow_back", ink, "Home") }
        Text("Maia · 2000", Modifier.weight(1f), fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Text(stringResource(R.string.progress, session.streak, session.target),
            color = green, fontSize = 18.sp, fontWeight = FontWeight.Bold)
    }
    Text(state.status, Modifier.padding(horizontal = 16.dp).semantics { liveRegion = LiveRegionMode.Polite },
        color = muted, textAlign = TextAlign.Center)
    ChessBoard(state.position, modifier, controller::tap)
    val grade = session.grade
    if (!state.grading && grade != null) {
        val feedback = "%.1f%%".format(session.accuracy)
        val label = "${session.attempted}   ·   $grade   ·   $feedback"
        Row(Modifier.padding(horizontal = 12.dp).clearAndSetSemantics {
            contentDescription = "$label accuracy"
            liveRegion = LiveRegionMode.Polite
        }, verticalAlignment = Alignment.CenterVertically) {
            Symbol(grade.symbol, Color(grade.color))
            Text(label, Modifier.padding(start = 8.dp), color = Color(grade.color),
                fontWeight = FontWeight.Black, fontSize = 18.sp)
        }
    }
    session.recommendation?.let { Copy(stringResource(R.string.recommendation, session.board.san(it)), ink) }
    session.outcome?.let {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Symbol("task_alt", green)
            Copy(it, ink)
        }
    }
    Space()
    state.action?.let { action ->
        val title = when (action) {
            Action.RESTART -> "Restart"
            Action.NEXT -> "Next position"
            Action.HOME -> "Home"
            Action.RETRY_ANALYSIS -> "Retry analysis"
            Action.RETRY_MAIA -> "Retry Maia"
        }
        Command(title, if (action == Action.RESTART) "restart_alt" else null, true) {
            controller.perform(action)
        }
    }
    if (state.promoting) {
        AlertDialog(onDismissRequest = { controller.promote(-1) }, title = { Text("Promote pawn") },
            text = {
                Column {
                    listOf("Queen", "Rook", "Bishop", "Knight").forEachIndexed { index, piece ->
                        TextButton(onClick = { controller.promote(index) }, Modifier.fillMaxWidth()) { Text(piece) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { controller.promote(-1) }) { Text("Cancel") } })
    }
}
