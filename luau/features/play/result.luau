--!strict
local Board = require("@minnow/board")
local UI = require("@minnow/ui")
local App = require("@minnow/app")
local Play = require("@minnow/play")
local Study = require("@minnow/study")
local Library = require("@minnow/library")

local function rating(title: string, update: Play.RatingChange)
    UI.copy(`Your {title} rating`, 16)
    UI.text(`{math.round(update.before)} → {math.round(update.after)}`, { size = 32, black = true })
    local status = if update.established then "Established" else `Provisional · {update.games}/10`
    UI.text(status, { bold = true, color = "green" })
end

return function(game: Play.Game, result: Play.Result)
    local item = result.archive
    UI.bar(game.title, App.back, function()
        UI.export(item.raw)
    end)
    if App.desktop then
        UI.board(Board.new("game", game.position))
    else
        UI.preview(Board.still(item.fen, game.bottom), 254)
    end
    local title, reason = result.outcome:match("^(.-) by (.+)$")
    local details: {string} = {}
    if reason then
        table.insert(details, (reason:gsub("^%l", string.upper)))
    end
    if result.move ~= "" then
        table.insert(details, result.move)
    end
    UI.title(title or result.outcome)
    UI.copy(table.concat(details, " · "), 16)
    UI.space()
    if result.rating then
        rating(game.title, result.rating)
    else
        UI.copy("Unrated game")
    end
    if result.hasMoves then
        UI.command("Game Review", Study.match, { primary = true, enabled = not App.status().busy })
    end
    UI.space()
    local saved = item.id ~= "0"
    UI.copy(if saved then "Saved to Library · Games" else "Leaving without saving discards this game.", 15)
    UI.pair(if saved then "Open game" else "Save to Library", function()
        if saved then
            Library.open(item.id)
        else
            Play.save()
        end
    end, if App.desktop then "Copy PGN" else "Share PGN", function()
        App.share({ item.raw })
    end)
    UI.command("Done", App.back)
end
