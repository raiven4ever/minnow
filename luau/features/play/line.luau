--!strict
local Board = require("@minnow/board")
local UI = require("@minnow/ui")
local App = require("@minnow/app")
local Library = require("@minnow/library")
local Editor = require("@minnow/editor")
local Play = require("@minnow/play")
local seat = require("./seat")
local moves = require("../editor/moves")

local function variation(source: Editor.Source)
    local picker = App.remember("variation", function()
        return { expanded = false }
    end)
    local link = source.link
    UI.menu(source.name, function()
        Library.mark(link, not link.favorite, link.pinned)
    end, {
        detail = if source.moves == "" then source.move else source.moves,
        value = if link.favorite then "★" else "☆",
    })
    UI.menu("Variation", function()
        picker.expanded = not picker.expanded
    end, { value = source.variation })
    if not picker.expanded then
        return
    end
    for _, line in source.choices do
        UI.menu(line.name, function()
            picker.expanded = false
            Editor.select(line.key)
        end)
    end
    if source.last > 0 then
        UI.slider(source.ply, source.last, Editor.jump)
    end
end

return function()
    local source = Editor.source()
    local board = Editor.board()
    local selection = App.remember("seat", function()
        return { side = "white" :: Play.Side }
    end)
    local turn = if board.white then "White" else "Black"
    UI.bar(if source.opening then "Openings" else "Custom Positions", App.back, function()
        if source.opening then
            UI.link("Favorites", function()
                App.go("favorites")
            end)
        end
    end)
    if source.opening then
        variation(source)
    else
        UI.pair("Library", function()
            App.go("custom")
        end, "Set up", function()
            Editor.edit()
            App.go("editor")
        end)
    end
    UI.space()
    UI.preview(Board.still(board.fen, selection.side ~= "black"), if source.opening then 246 else 256)
    if not source.opening then
        UI.title(source.name)
    end
    UI.copy(`{source.move}  ·  {turn} to move`, 16, "ink")
    if source.last > 0 and not source.opening then
        moves(source)
    end
    UI.space()
    seat(selection.side, function(side)
        selection.side = side
    end)
    if source.opening then
        UI.menu("Opponent", function()
            if Editor.play(selection.side) then
                App.go("bots")
            end
        end, { value = "Automatic" })
    else
        UI.copy(`{turn} will play first.`, 15)
    end
    UI.space()
    UI.command("Review game", function()
        Editor.play(selection.side)
    end, { primary = true })
end
