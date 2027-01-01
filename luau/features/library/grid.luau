--!strict
local Board = require("@minnow/board")
local App = require("@minnow/app")
local UI = require("@minnow/ui")
local Survival = require("@minnow/survival")
local Library = require("@minnow/library")
local Browser = require("./browser")
local Catalog = require("./catalog")
local Links = require("./links")

local function empty(browser: Browser.Browser, centered: boolean)
    local format = if browser.tab == "Positions" then "FEN" else "PGN"
    local function import()
        browser.importing = true
    end
    local function button()
        UI.command(`Import {format}`, import, { primary = true })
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
    UI.span(function() UI.section("Recently deleted") end)
    folder("Trash", Library.trashCount(), function()
        browser.trash = true
    end)
end

return function(browser: Browser.Browser, entries: {string})
    local root = Browser.root(browser)
    local view = Browser.view(browser)
    local foldersOnly = root and browser.tab == "Collections"
    local blank = not foldersOnly and #entries == 0 and not App.status().busy
    if blank and not browser.trash and (browser.tab == "Games" or not root)
        and (browser.query ~= "" or browser.filter ~= "") then
        UI.scroll(function()
            Catalog.noMatches(function() browser.query, browser.filter = "", "" end)
        end)
        return
    end
    if blank and root and not browser.selecting and #browser.clip == 0 then
        UI.scroll(function() empty(browser, true) end)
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
    if browser.trash and #entries > 0 then
        UI.command(`Restore all ({#entries})`, function()
            Library.restore(entries)
        end, { primary = true })
    end
    local layout = if browser.trash or browser.selecting then "Details" else view.layout
    local columns = Catalog.columns(layout)
    UI.grid(columns, if browser.selecting then 10 else 20, entries, function(visible)
        if blank then
            UI.span(function()
                empty(browser, false)
            end)
        end
        for _, item in Library.fetch(visible) do
            Catalog.card(browser, item, layout, nil)
        end
        if foldersOnly and not browser.selecting then
            collections(browser)
        end
    end)
end
