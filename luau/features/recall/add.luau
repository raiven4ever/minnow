--!strict
local Board = require("@minnow/board")
local App = require("@minnow/app")
local UI = require("@minnow/ui")
local Recall = require("@minnow/recall")

return function()
    local selection = Recall.selection()
    local orientation = App.remember("orientation", function()
        return { white = selection.bottom }
    end)
    UI.bar("Add to Recall", App.back, function()
        UI.link("Cancel", App.back)
    end)
    local saved = false
    UI.section("Selected items")
    UI.column(function()
        for _, item in selection.items do
            saved = saved or item.id ~= "0"
            UI.menu(item.title, nil, {
                detail = if item.game then "Turns from both sides" else "One saved position",
                board = Board.still(item.fen),
                size = 62,
            })
        end
    end)
    if saved then
        UI.choices({ "White at bottom", "Black at bottom" }, if orientation.white then 1 else 2, function(index)
            orientation.white = index == 1
        end)
    end
    UI.space()
    UI.notice("Existing puzzles keep their review dates. New puzzles join your single queue.", "One deck")
    UI.space()
    UI.copy("Patricia will prepare one-move solutions.", 15)
    UI.command("Add selected items", function()
        Recall.create(orientation.white)
    end, { primary = true })
end
