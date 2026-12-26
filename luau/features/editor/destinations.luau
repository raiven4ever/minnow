--!strict
local UI = require("@minnow/ui")
local Editor = require("@minnow/editor")

local function save()
    UI.prompt("Save position", "", function(name)
        Editor.use("save", name)
    end)
end

return function(source: Editor.Source, close: () -> ())
    UI.bar("Use position", close)
    UI.preview(Editor.board().fen, 220)
    UI.command("Play from here", function()
        Editor.play("white", false)
    end, { primary = true })
    UI.pair("Analyze", function()
        Editor.use("analyze")
    end, "Survive", function()
        Editor.use("survive")
    end)
    UI.command("Save new position", save)
    if source.link.item ~= "0" and source.last == 0 then
        UI.menu("Replace original", function()
            UI.confirm("Replace original?", "The original and its history move to Trash for 30 days.", function()
                Editor.use("replace", source.name)
            end)
        end)
    end
end
