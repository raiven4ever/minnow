--!strict
local Board = require("@minnow/board")
local UI = require("@minnow/ui")
local App = require("@minnow/app")
local Library = require("@minnow/library")
local Browser = require("./browser")

local function choose(title: string, options: {string}, current: string, change: (string) -> ())
    UI.section(title)
    UI.choices(options, table.find(options, current) or 1, function(index)
        change(options[index])
    end)
end

local function sample(layout: string, entries: {Library.Item})
    if layout == "List" or layout == "Details" then
        for i = 1, math.min(2, #entries) do
            local item = entries[i]
            UI.row(function()
                if layout == "Details" then
                    UI.preview(Board.still(item.fen), 62)
                end
                UI.description(item.title, item.description)
            end, { inset = 20, spacing = 12 })
        end
    else
        UI.row(function()
            for i = 1, if layout == "Small" then 3 else 2 do
                local item = entries[i]
                UI.column(function()
                    if item then
                        UI.preview(Board.still(item.fen))
                        UI.description(item.title, item.description)
                    end
                end, 0, 0, { weight = 1 })
            end
        end, { inset = 20, spacing = 12 })
    end
end

return function(browser: Browser.Browser)
    local draft = App.remember("sort", function()
        local view = Browser.view(browser)
        return { order = view.order, layout = view.layout, replay = browser.replay }
    end)
    local function close()
        browser.sorting = false
    end
    App.onBack(close)
    UI.bar("Sort & view", close)
    choose("Sort by", { "Name", "Added" }, draft.order, function(order)
        draft.order = order
    end)
    choose("View", { "List", "Details", "Small", "Large" }, draft.layout, function(layout)
        draft.layout = layout
    end)
    choose("Replay games", { "All visible", "Selected only" }, draft.replay, function(replay)
        draft.replay = replay
    end)
    local ids = Browser.entries(browser, draft.order)
    sample(draft.layout, Library.fetch(table.move(ids, 1, math.min(3, #ids), 1, {})))
    UI.flex()
    UI.copy(if draft.replay == "Selected only" then "Tap a board to preview the game. Tap its title to open."
        else "Only games replay. Positions stay still.", 14)
    UI.command("Apply view", function()
        browser.views[browser.folder] = { layout = draft.layout, order = draft.order }
        browser.replay = draft.replay
        close()
    end, { primary = true })
end
