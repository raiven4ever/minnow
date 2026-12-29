--!strict
local Board = require("@minnow/board")
local App = require("@minnow/app")
local UI = require("@minnow/ui")
local Recall = require("@minnow/recall")

return function()
    local selection = Recall.selection()
    local orientation = App.remember("orientation", function()
        return { side = 3 }
    end)
    UI.bar("Add to Recall", App.back, function()
        UI.link("Cancel", App.back)
    end)
    local games = false
    UI.section("Selected items")
    UI.column(function()
        for _, item in selection.items do
            games = games or item.game
            UI.menu(item.title, nil, {
                detail = if item.game then "One puzzle per selected turn" else "One saved position",
                board = Board.still(item.fen),
                size = 62,
            })
        end
    end)
    if games then
        UI.section("Game turns to include")
        UI.choices({ "White", "Black", "Both" }, orientation.side, function(index)
            orientation.side = index
        end)
    end
    UI.space()
    UI.notice("Existing puzzles keep their review dates. New puzzles join your single queue.", "One deck")
    UI.space()
    UI.copy("Patricia will prepare one-move solutions.", 15)
    UI.command("Add selected items", function()
        Recall.create(({ "WHITE", "BLACK", "BOTH" })[orientation.side])
    end, { primary = true })
end
