--!strict
local UI = require("@minnow/ui")
local App = require("@minnow/app")
local Editor = require("@minnow/editor")
local options = require("./options")
local destinations = require("./destinations")
local palette = require("./palette")
local moves = require("./moves")

return function()
    local panel = App.remember("panel", function()
        return { name = "" }
    end)
    local source = Editor.source()
    local board = Editor.board()
    local function close()
        panel.name = ""
    end
    if panel.name ~= "" then
        App.onBack(close)
        if App.desktop then
            UI.board("editor", Editor.tap)
        end
        if panel.name == "options" then
            options(board, close)
        else
            destinations(source, close)
        end
        return
    end
    UI.bar("Set up", App.back, function()
        UI.link("Options", function()
            panel.name = "options"
        end)
    end)
    UI.board("editor", Editor.tap)
    palette.show(board.tool)
    if source.last > 0 then
        moves(source)
    end
    if board.problem ~= "" then
        UI.copy(board.problem, 16, "error")
    else
        UI.copy(palette.hint(board.tool), 15)
    end
    UI.space()
    UI.command("Use position", function()
        panel.name = "use"
    end, { primary = true, enabled = board.problem == "" })
end
