--!strict
local Board = require("@minnow/board")
local App = require("@minnow/app")
local UI = require("@minnow/ui")
local Survival = require("@minnow/survival")
local Library = require("@minnow/library")
local Browser = require("./browser")
local Links = require("./links")
local selection = require("./selection")

local function empty(browser: Browser.Browser, centered: boolean)
    local format = if browser.tab == "Positions" then "FEN" else "PGN"
    local function import()
        browser.importing = true
    end
    local function button()
        UI.command(`Import {format}`, import, { primary = true })
    end
    if centered then
        UI.flex()
    end
    UI.column(function()
        local label = if browser.trash then "Trash is empty"
            elseif browser.folder ~= "" then "Empty collection"
            elseif browser.tab == "Positions" then "No saved positions"
            else "No saved games"
        if not browser.trash then
            UI.preview(Board.still(App.initialFen), if centered then 144 else 214)
            UI.space(24)
        end
        UI.title(label)
        UI.space(12)
        if not browser.trash then
            UI.copy(`Import a {format} to start your library.`, 16)
            if not centered then
                UI.space(12)
                button()
            end
        end
    end, 0, 0, { fill = true, center = true, vertical = 28 })
    if centered then
        UI.flex()
        button()
    end
end

local function collections(browser: Browser.Browser)
    UI.span(function()
        UI.section("Survival collections")
        UI.menu("Middlegames", function() Survival.pool("MIDDLEGAME", "open", "") end)
        UI.menu("Endgames", function() Survival.pool("ENDGAME", "open", "") end)
    end)
    UI.span(function()
        UI.section("My collections", function()
            UI.link("New", function()
                UI.prompt("New collection", "", Library.create)
            end)
        end)
    end)
    local function folder(name: string, count: number, open: () -> ())
        UI.span(function()
            UI.disclosure(name, open, if count == 1 then "1 item" else `{count} items`)
            UI.divider()
        end)
    end
    for _, group in Library.folders() do
        folder(group.name, group.count, function()
            browser.folder = group.name
        end)
    end
    UI.span(function()
        Links.list(function() browser.linked = true end)
    end)
    folder("Trash", Library.trashCount(), function()
        browser.trash = true
    end)
end

local function entry(browser: Browser.Browser, item: Library.Item, layout: string)
    local selected = table.find(browser.selected, item.id) ~= nil
    local function toggle()
        Browser.toggle(browser, item.id)
    end
    local function open()
        if browser.selecting then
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
        browser.preview = item.id
    end
    UI.card(item.title, open, {
        key = item.id,
        detail = if tile then detail else kind .. "  ·  " .. (if selected then "Selected" else detail),
        board = if layout == "List" then nil else Board.new(item.id, { fen = item.fen }, {
            replay = if preview and not browser.selecting and (not single or browser.preview == item.id) then item.raw else nil,
            interval = 900,
        }),
        preview = if preview and single and not browser.selecting then play else nil,
        longPress = if browser.trash then nil else toggle,
        selected = if browser.selecting then selected else nil,
        tile = tile,
    })
end

return function(browser: Browser.Browser)
    local root = Browser.root(browser)
    local entries = Browser.entries(browser)
    local view = Browser.view(browser)
    local foldersOnly = root and browser.tab == "Collections"
    local blank = not foldersOnly and #entries == 0 and not App.status().busy
    if blank and root and not browser.selecting and #browser.clip == 0 then
        empty(browser, true)
        return
    end
    if browser.trash then
        UI.notice("Items and training history are permanently deleted 30 days after you move them here.")
    elseif #entries > 0 and not browser.selecting then
        UI.section(if view.order == "Name" then "By name" else "Recently added", function()
            UI.link("Select", function()
                browser.selecting = true
            end)
            UI.link("Sort & view", function()
                browser.sorting = true
            end)
        end)
    end
    local layout = if browser.trash or browser.selecting then "Details" else view.layout
    local columns = if layout == "Small" then 3 elseif layout == "Large" then 2 else 1
    UI.grid(columns, if browser.selecting then 0 else 20, entries, function(visible)
        if blank then
            UI.span(function()
                empty(browser, false)
            end)
        end
        for _, item in Library.fetch(visible) do
            entry(browser, item, layout)
        end
        if browser.selecting then
            UI.span(function()
                selection.actions(browser, entries)
            end)
        elseif root then
            collections(browser)
        end
    end)
    if browser.trash and #entries > 0 then
        UI.command(`Restore all ({#entries})`, function()
            Library.restore(entries)
        end, { primary = true })
    end
end
