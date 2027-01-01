--!strict
local Board = require("@minnow/board")
local UI = require("@minnow/ui")
local Library = require("@minnow/library")
local Browser = require("./browser")

export type Preview = { id: string, title: string, game: boolean, raw: string, fen: string, description: string }
local catalog = {}

function catalog.search(query: string, filter: string, change: (string, string) -> ())
    local labels = { "All games", "Wins", "Losses", "Draws", "As White", "As Black" }
    local keys = { "", "Win", "Loss", "Draw", "WHITE", "BLACK" }
    UI.field("Search games", query, function(value) change(value, filter) end, { inset = 20, fill = true })
    UI.dropdown("Show", labels[table.find(keys, filter) or 1], labels, function(value)
        change(query, keys[table.find(labels, value) or 1])
    end)
end

function catalog.noMatches(clear: () -> ())
    UI.space(20)
    UI.title("No matching games")
    UI.copy("Try a different name or clear the filters.", 15)
    UI.link("Clear search and filters", clear)
end

function catalog.columns(layout: string): number
    return if layout == "Small" then 3 elseif layout == "Large" then 2 else 1
end

function catalog.card(browser: Browser.Browser, item: Preview, layout: string, linked: (() -> ())?)
    local key = if linked then "-" .. item.id else item.id
    local selected = table.find(browser.selected, item.id) ~= nil
    local function toggle()
        Browser.toggle(browser, item.id)
    end
    local function open()
        if linked then
            linked()
        elseif browser.selecting then
            toggle()
        else
            Library.show(item.id)
        end
    end
    local single = browser.replay == "Selected only"
    local preview = item.game and not browser.trash
    local detail = item.description
    local tile = layout == "Small" or layout == "Large"
    local kind = if item.game then "PGN" else "Position"
    local function play()
        browser.preview = key
    end
    UI.card(item.title, open, {
        key = key,
        detail = if tile then detail else kind .. "  ·  " .. (if selected then "Selected" else detail),
        board = if layout == "List" then nil else Board.new(key, { fen = item.fen }, {
            replay = if preview and not browser.selecting and (not single or browser.preview == key) then item.raw else nil,
            interval = 900,
        }),
        preview = if preview and single and not browser.selecting then play else nil,
        longPress = if browser.trash or linked then nil else toggle,
        selected = if browser.selecting and not linked then selected else nil,
        tile = tile,
    })
end

return catalog
