--!strict
local Board = require("@minnow/board")
local UI = require("@minnow/ui")
local App = require("@minnow/app")
local Play = require("@minnow/play")
local result = require("./result")

local function heading(game: Play.Game)
    local castling = #game.castles > 0
    UI.bar(if castling then game.title else game.bot.name, App.back, function()
        local estimate = game.bot.estimate
        if estimate and not castling then
            UI.text(`Est. {math.round(estimate)}  `, { bold = true, color = "green" })
        end
    end)
    local turn = if game.white then "White" else "Black"
    local status = if castling then "King selected" elseif game.myTurn then "Your move" else "Bot to move"
    UI.copy(`{turn} · {status}`, 16)
end

local function castle(game: Play.Game)
    local labels = {}
    local enabled = {}
    for _, rook in game.castles do
        table.insert(labels, `Castle · {rook.name}`)
        table.insert(enabled, true)
    end
    UI.text("Choose a rook to castle with", { bold = true })
    UI.steps(labels, enabled, function(index)
        Play.tap(game.castles[index].square)
    end)
    for _, rook in game.castles do
        UI.copy((rook.hint:gsub("%. The rook", ".\nThe rook")), 15)
    end
end

local function resign()
    if not App.status().busy then
        UI.confirm("Resign this game?", "This counts as a loss.", Play.resign, "Resign", true)
    end
end

return function()
    local game = Play.game()
    if game.result then
        result(game, game.result)
        return
    end
    heading(game)
    UI.board(Board.interactive("game", game.position, Play.tap, {
        movable = if game.white then "white" else "black",
    }))
    if #game.castles > 0 then
        castle(game)
        return
    end
    UI.move(game.notation)
    UI.space()
    UI.copy(game.title .. (if game.rated then "  ·  Rated game" else "  ·  Unrated game"), 15)
    if App.status().message ~= "" then
        UI.command("Retry", function()
            App.prepare(Play.resume, "play")
        end)
    end
    UI.pair("Resign", resign, "Pause", App.back)
    if game.promoting then
        UI.promote(Play.promote)
    end
end
