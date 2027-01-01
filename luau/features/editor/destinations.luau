--!strict
local Board = require("@minnow/board")
local Library = require("@minnow/library")
local UI = require("@minnow/ui")
local Editor = require("@minnow/editor")

local function save()
    UI.prompt("Save position", "", function(name)
        Editor.save(name, false, Library.open)
    end)
end

return function(source: Editor.Source, close: () -> ())
    UI.bar("Use position", close)
    UI.preview(Board.still(Editor.board().fen), 220)
    UI.command("Play from here", function()
        Editor.play("white")
    end, { primary = true })
    UI.pair("Analyze", Editor.analyze, "Survive", Editor.survive)
    UI.command("Save new position", save)
    if source.link.item ~= "0" and source.last == 0 then
        UI.menu("Replace original", function()
            UI.confirm("Replace original?", "The original and its history move to Trash for 30 days.", function()
                Editor.save(source.name, true, Library.open)
            end, "Replace original", true)
        end)
    end
end
