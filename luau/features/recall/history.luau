--!strict
local Board = require("@minnow/board")
local App = require("@minnow/app")
local UI = require("@minnow/ui")
local Recall = require("@minnow/recall")

local function detail(card: Recall.Card, close: () -> ())
    App.onBack(close)
    UI.bar("Puzzle history", close)
    UI.preview(Board.still(card.fen, card.bottom), 214)
    UI.title(if card.white then "White to move" else "Black to move")
    UI.copy(Recall.caption(card.id), 15)
    UI.section("Past reviews")
    local events = Recall.events(card.id)
    if #events == 0 then
        UI.copy("New")
    end
    UI.column(function()
        for _, event in events do
            UI.menu(event.date, nil, {
                detail = string.format("%.1f seconds", event.elapsed / 1000),
                value = event.grade,
            })
        end
    end)
    UI.space()
    UI.pair(if card.suspended then "Resume" else "Suspend", function()
        Recall.suspend(card.id, not card.suspended)
    end, "Delete", function()
        UI.confirm("Delete card?", "This also removes the review history.", function()
            Recall.delete(card.id)
        end, "Delete card", true)
    end)
end

return function()
    local selection = App.remember("card", function()
        return { id = "" }
    end)
    local cards = Recall.cards()
    for _, card in cards do
        if selection.id == card.id then
            detail(card, function()
                selection.id = ""
            end)
            return
        end
    end
    UI.bar("Browse puzzles", App.back)
    if #cards == 0 then
        UI.copy("No puzzles yet.")
    end
    for _, card in cards do
        local status = if card.suspended then "Suspended" elseif card.new then "New" else "History"
        UI.menu(card.title, function()
            selection.id = card.id
        end, { detail = if card.leech then status .. " · Leech" else status, board = Board.still(card.fen), size = 62 })
    end
end
