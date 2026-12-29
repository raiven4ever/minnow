--!strict
local Board = require("@minnow/board")
local Navigation = require("../navigation")
local UI = require("@minnow/ui")
local App = require("@minnow/app")
local Library = require("@minnow/library")
local Survival = require("@minnow/survival")
local Study = require("@minnow/study")
local Recall = require("@minnow/recall")
local actions = require("./actions")
local sync = require("../sync/view")

local function detail(skill: string): string
    local labels: {[string]: string} = { set = "Reduced Material", line = "Openings", position = "Custom Positions" }
    local prefix = string.match(skill, "^(%a+):")
    local label = if prefix then labels[prefix] else nil
    return if label then `Last played · {label}` else "Last played"
end

local function playLabel(home: App.Home): string
    if home.paused then
        return `Resume game · {home.paused}`
    elseif home.recent and home.recent.skill == "Standard" then
        return "Play Standard · Last played"
    end
    return "Play Standard"
end

local function training(count: number)
    local due = Recall.due()
    UI.section("Your training", function()
        UI.link("Survival queue", Survival.queue)
    end)
    UI.column(function()
        UI.menu("Survive", actions.train, {
            detail = if count == 1 then "1 position to train" else `{count} positions to train`,
        })
        UI.menu("Recall", function()
            App.prepare(Recall.open)
        end, {
            detail = if due == 1 then "1 puzzle due" else `{due} puzzles due`,
        })
    end)
end

local function favorites()
    local manual = Library.preferences().manual
    UI.section(if manual then "Pinned" else "Favorites", function()
        UI.link("Edit shortcuts", function()
            actions.show("shortcuts")
        end)
    end)
    UI.column(function()
        local empty = true
        for _, link in Library.bookmarks() do
            local visible = if manual then link.pinned else link.favorite
            if visible then
                empty = false
                UI.menu(link.title, function()
                    actions.open(link)
                end, { detail = link.label, board = Board.still(link.fen), size = 62 })
            end
        end
        if empty and App.desktop then
            UI.copy(if manual then "Pin a position for quick access." else "Star games in your Library to see them here.", 14)
        end
    end)
end

return function()
    local home = actions.current()
    App.wake(home.nextDue)
    local ready = home.positions >= 0
    if App.desktop then
        UI.board(Board.new("initial", { fen = App.initialFen }, { onTap = actions.explore }))
    end
    UI.brand("minnow", function()
        if App.desktop then
            sync()
        end
        UI.link("Settings", function()
            App.go("settings")
        end)
        UI.link("Library", Navigation.browse, ready)
    end)
    UI.space(4)
    UI.command(playLabel(home), actions.play, { primary = true, enabled = ready })
    UI.pair("Play modes", function()
        actions.show("modes")
    end, "Analysis", Study.start)

    local recent = home.recent
    if recent and recent.skill ~= "Standard" then
        UI.menu(recent.title, actions.replay, { detail = detail(recent.skill), board = Board.still(recent.start), size = 56 })
    end
    if home.message ~= "" then
        UI.copy(home.message, 15)
    end
    training(math.max(0, home.positions))
    if ready then
        favorites()
    end
    if not App.desktop then
        sync()
    end
    UI.space()
    UI.copy(if App.desktop then "Drop a PGN here or press Ctrl+O for Survival."
        else "You can also share a PGN from Chess.com.", 14)
    UI.command("Import game or position", function()
        Navigation.newImport()
    end, { enabled = ready })
end
