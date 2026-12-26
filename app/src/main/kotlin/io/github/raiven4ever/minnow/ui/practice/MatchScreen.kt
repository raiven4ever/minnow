package io.github.raiven4ever.minnow.ui.practice

import io.github.raiven4ever.minnow.sdk.Render
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import io.github.raiven4ever.minnow.ui.library.share
import io.github.raiven4ever.minnow.ui.library.PgnExport
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.raiven4ever.minnow.session.PlayGame
import io.github.raiven4ever.minnow.session.PlaySetup
import io.github.raiven4ever.minnow.session.PlaySetup.Side
import io.github.raiven4ever.minnow.session.Practice
import io.github.raiven4ever.minnow.session.Practice.Page
import io.github.raiven4ever.minnow.chess.Chess
import io.github.raiven4ever.minnow.ui.board.ChessBoard
import io.github.raiven4ever.minnow.ui.board.PreviewPieces
import io.github.raiven4ever.minnow.ui.components.Command
import io.github.raiven4ever.minnow.ui.components.Copy
import io.github.raiven4ever.minnow.ui.components.MenuLine
import io.github.raiven4ever.minnow.ui.components.MoveLabel
import io.github.raiven4ever.minnow.ui.components.Notice
import io.github.raiven4ever.minnow.ui.components.Space
import io.github.raiven4ever.minnow.ui.components.Steps
import io.github.raiven4ever.minnow.ui.components.Title
import io.github.raiven4ever.minnow.ui.library.ActionPair
import io.github.raiven4ever.minnow.ui.library.Choices
import io.github.raiven4ever.minnow.ui.library.LibraryBar
import io.github.raiven4ever.minnow.ui.survival.PromotionDialog
import io.github.raiven4ever.minnow.ui.theme.green
import kotlin.math.roundToInt

@Composable
internal fun ColumnScope.MatchPreview(host: Practice, option: PlaySetup.Option, pick: Boolean) {
    if (pick) {
        BotPicker(host.bots, option, host.routes::back) {
            host.setup.configure(it, option.side, true)
        }
        return
    }
    val opponent = option.opponent
    val estimate = opponent.estimate
    Render("play/match") { part ->
        when (part.id) {
            "header" -> {
                LibraryBar(option.title, host.routes::back) {
                    TextButton(onClick = { host.show(Page.BOTS) }) { Text("Bots") }
                }
            }
            "preview" -> PreviewPieces(option.start.board, Modifier.size(220.dp), option.side != Side.BLACK)
            "rating" -> Title("${option.rating.points.roundToInt()} Minnow Elo")
            "placement" -> Copy(option.placement(), size = 15)
            "seat" -> Seat(option.side) { host.setup.configure(option.opponent, it, option.rated) }
            "firstMove" -> {
                if (option.side == Side.RANDOM) Copy("Your color is drawn when the game starts.", size = 14)
                else if ((option.side == Side.WHITE) != option.start.isWhiteToMove) Copy("The bot moves first.", size = 14)
            }
            "opponent" -> {
                MenuLine(if (option.automatic) part[0] else part[1],
                    (if (opponent.maia()) "Maia 3" else "Stockfish 19") + "  ·  " + opponent.name,
                    estimate?.let { "Est. ${it.roundToInt()}" } ?: "Unrated") { host.show(Page.BOTS) }
            }
            "rated" -> {
                if (estimate != null) {
                    Notice("Estimates are for Minnow. Your Chess.com Rapid rating may differ substantially.")
                    TextButton(onClick = { host.setup.configure(opponent, option.side, !option.rated) }) {
                        Text(if (option.rated) "Play unrated" else "Play rated")
                    }
                } else Notice("This bot has no current strength estimate. Games against it won’t affect your rating.", "Unrated")
            }
            "space" -> Space()
            "start" -> {
                if (host.routes.isPaused) {
                    Copy("Finish the paused game before starting another.", size = 15)
                    Command("Resume game", primary = true, click = host.routes::resume)
                } else Command(if (option.rated) "Start rated game" else "Start unrated game", primary = true,
                    click = host.game::start)
            }
        }
    }
}

@Composable
internal fun Seat(side: Side, select: (Side) -> Unit) {
    val labels = mapOf(Side.WHITE to "Play White", Side.BLACK to "Play Black", Side.RANDOM to "Random")
    Choices(labels.values.toList(), labels.getValue(side)) { choice ->
        select(labels.keys.first { labels[it] == choice })
    }
}

@Composable
internal fun ColumnScope.GameScreen(host: Practice, view: PlayGame.View, state: Practice.Screen) {
    val game = view.match
    if (view.result.isNotEmpty()) {
        Result(host, view)
        return
    }
    var resign by remember { mutableStateOf(false) }
    val castles = game.castles(view.position.selected)
    Render("play/game") { part ->
        when (part.id) {
            "heading" -> MatchHeading(host, game, castles.isNotEmpty())
            "board" -> ChessBoard(view.position, Modifier.widthIn(max = 520.dp), host.game::tap)
            "castles" -> {
                if (castles.isNotEmpty()) {
                    Text("Choose a rook to castle with", fontWeight = FontWeight.Bold)
                    Steps(castles.map { "Castle · " + Chess.square(it) }, castles.map { true }) { host.game.tap(castles[it]) }
                    castles.forEach { Copy(game.castleHint(it).replace(". The rook", ".\nThe rook"), size = 15) }
                    return
                } else {
                    MoveLabel(game.notation())
                    Space()
                    Copy(game.title + if (game.rated) "  ·  Rated game" else "  ·  Unrated game", size = 15)
                }
            }
            "retry" -> {
                if (state.message.isNotEmpty()) Command(part[0]) { host.routes.open(Page.GAME) }
            }
            "controls" -> ActionPair(part[0], part[1], { if (!state.busy) resign = true }, host.routes::back)
            "promotion" -> {
                if (view.promoting) PromotionDialog(host.game::promote)
            }
            "confirmation" -> {
                if (resign) Confirm(part[0], part[1], { resign = false }) {
                    resign = false
                    host.game.resign()
                }
            }
        }
    }
}

@Composable
private fun MatchHeading(host: Practice, game: io.github.raiven4ever.minnow.training.Match, castling: Boolean) {
    LibraryBar(if (!castling) game.bot.name else game.title, host.routes::back) {
        if (!castling) game.bot.estimate?.let {
            Text("Est. ${it.roundToInt()}  ", color = green, fontWeight = FontWeight.Bold)
        }
    }
    val turn = if (game.board.isWhiteToMove) "White" else "Black"
    val status = if (castling) "King selected" else if (game.myTurn()) "Your move" else "Bot to move"
    Copy("$turn · $status", size = 16)
}

@Composable
private fun ColumnScope.Result(host: Practice, view: PlayGame.View) {
    val game = view.match
    val item = requireNotNull(view.archive)
    val context = LocalContext.current
    val saved = item.id > 0
    Render("play/result") { part ->
        when (part.id) {
            "export" -> LibraryBar(game.title, host.routes::back) { PgnExport(item.raw) }
            "preview" -> PreviewPieces(game.board.board, Modifier.size(254.dp), game.white)
            "result" -> Title(view.result.substringBefore(" by "))
            "detail" -> {
                val reason = view.result.substringAfter(" by ", "").replaceFirstChar { it.uppercase() }
                Copy(listOf(reason, view.move)
                    .filter { it.isNotEmpty() }.joinToString(" · "), size = 16)
            }
            "space" -> Space()
            "rating" -> {
                if (game.rated) {
                    val after = game.finish(view.result == "You resigned")
                    Copy("Your ${game.title} rating", size = 16)
                    Text("${game.before.points.roundToInt()} → ${after.points.roundToInt()}", fontSize = 32.sp,
                        fontWeight = FontWeight.Black)
                    Text(if (after.established()) "Established" else "Provisional · ${after.games}/10",
                        fontWeight = FontWeight.Bold, color = green)
                } else Copy("Unrated game")
            }
            "gap" -> Space()
            "saved" -> Copy(if (saved) part[0] else part[1], size = 15)
            "archive" -> {
                ActionPair(if (saved) part[0] else part[1], part[2], {
                    if (saved) host.item(item.id) else host.game.save()
                }) { share(context, listOf(item)) }
            }
            "back" -> Command(part[0], primary = true, click = host.routes::back)
        }
    }
}

@Composable
internal fun Confirm(title: String, detail: String, cancel: () -> Unit, confirm: () -> Unit) {
    AlertDialog(onDismissRequest = cancel, title = { Text(title) }, text = { Text(detail) },
        dismissButton = { TextButton(onClick = cancel) { Text("Cancel") } },
        confirmButton = { TextButton(onClick = confirm) { Text("Confirm") } })
}
