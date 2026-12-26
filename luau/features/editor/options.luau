--!strict
local UI = require("@minnow/ui")
local App = require("@minnow/app")
local Editor = require("@minnow/editor")

local function rights(board: Editor.Board)
    UI.section("Castling rights")
    UI.column(function()
        for index, name in { "White short", "White long", "Black short", "Black long" } do
            local flag = string.sub("KQkq", index, index)
            local enabled = board.rights:find(flag, 1, true) ~= nil
            UI.menu(name, function()
                Editor.toggle(flag)
            end, { value = if enabled then "On" else "Off" })
        end
    end)
end

return function(board: Editor.Board, close: () -> ())
    local function load(format: string)
        UI.prompt(`Load {format}`, "", function(text)
            Editor.load(text)
            close()
        end, { label = format, lines = 8, confirm = "Load" })
    end
    UI.bar("Board options", close, function()
        UI.link("Done", close)
    end)
    local active = if board.white then 1 else 2
    UI.section("Turn")
    UI.choices({ "White", "Black" }, active, function(index)
        if index ~= active then
            Editor.turn()
        end
    end)
    rights(board)
    UI.section("Notation")
    UI.column(function()
        UI.menu("Load FEN", function()
            load("FEN")
        end)
        UI.menu("Choose a move from PGN", function()
            load("PGN")
        end)
        UI.menu("Copy FEN", function()
            App.copy(board.fen)
        end)
    end)
end
