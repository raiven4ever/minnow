--!strict
local UI = require("@minnow/ui")
local App = require("@minnow/app")
local Library = require("@minnow/library")
local Browser = require("./browser")
local grid = require("./grid")
local selection = require("./selection")
local itemPage = require("./item")
local Links = require("./links")
local sort = require("./sort")
local import = require("./import")

local function browse(browser: Browser.Browser)
    local function back()
        Browser.leave(browser)
    end
    App.onBack(back)
    local title = if browser.trash then "Trash" elseif browser.folder ~= "" then browser.folder else "Library"
    UI.bar(title, back, function()
        if browser.selecting then
            UI.link("Done", function()
                Browser.clear(browser)
            end)
        elseif not browser.trash then
            UI.link("Import", function()
                browser.importing = true
            end)
        end
    end)
    if Browser.root(browser) and not browser.selecting then
        local tabs = { "Games", "Positions", "Collections" }
        UI.choices(tabs, table.find(tabs, browser.tab) or 1, function(index)
            browser.tab = tabs[index]
        end)
    end
    if not browser.trash and not browser.selecting and (browser.tab == "Games" or browser.folder ~= "") then
        local filters = { "", "Win", "Loss", "Draw", "WHITE", "BLACK" }
        UI.field("Search games", browser.query, function(value) browser.query = value end, { inset = 20, fill = true })
        UI.choices({ "All", "Wins", "Losses", "Draws" }, table.find({ "", "Win", "Loss", "Draw" }, browser.filter) or 1, function(i)
            browser.filter = filters[i]
        end)
        UI.pair(if browser.filter == "WHITE" then "✓ White" else "As White", function()
            browser.filter = if browser.filter == "WHITE" then "" else "WHITE"
        end, if browser.filter == "BLACK" then "✓ Black" else "As Black", function()
            browser.filter = if browser.filter == "BLACK" then "" else "BLACK"
        end)
    end
    if #browser.clip > 0 then
        selection.paste(browser)
    end
    grid(browser)
end

return function()
    local browser = Browser.get()
    if Library.importRequested() then
        browser.importing = true
    end
    local item = Library.current()
    if item and browser.importing then
        browser.importing = false
        browser.tab = if item.game then "Games" else "Positions"
    end
    if App.status().busy then
        UI.progress()
    end
    if not browser.importing and App.status().message ~= "" then
        UI.copy(App.status().message, 15, "error")
    end
    if item then
        UI.scroll(function()
            itemPage(browser, item)
        end)
    elseif browser.linked then
        UI.scroll(function() Links.view(function() browser.linked = false end, false) end)
    elseif browser.importing then
        UI.scroll(function()
            import(browser)
        end)
    elseif browser.sorting then
        UI.scroll(function()
            sort(browser)
        end)
    else
        browse(browser)
    end
end
