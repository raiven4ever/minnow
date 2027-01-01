--!strict
local UI = require("@minnow/ui")
local App = require("@minnow/app")
local Library = require("@minnow/library")
local Browser = require("./browser")
local Catalog = require("./catalog")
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
    local entries = Browser.entries(browser)
    if browser.selecting and browser.actions then
        local function returnToList() browser.actions = false end
        App.onBack(returnToList)
        UI.scroll(function()
            UI.bar("Selection", returnToList)
            selection.actions(browser, entries)
        end)
        return
    end
    local title = if browser.selecting then tostring(#browser.selected) .. " selected" elseif browser.trash then "Trash" elseif browser.folder ~= "" then browser.folder else "Library"
    UI.bar(title, back, function()
        if browser.selecting then
            UI.link("Actions", function() browser.actions = true end, #browser.selected > 0)
            UI.link("Done", function()
                Browser.clear(browser)
            end)
        elseif not browser.trash and (#entries > 0 or browser.tab == "Collections"
            or browser.query ~= "" or browser.filter ~= "") then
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
        if browser.query ~= "" or browser.filter ~= "" or #entries > 0 then
            Catalog.search(browser.query, browser.filter, function(query, filter)
                browser.query, browser.filter = query, filter
            end)
        end
    end
    if #browser.clip > 0 then
        selection.paste(browser)
    end
    grid(browser, entries)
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
        Links.view(function() browser.linked = false end, false)
    elseif browser.importing then
        UI.scroll(function()
            import(browser)
        end)
    elseif browser.sorting then
        UI.scroll(function()
            sort(browser, nil)
        end)
    else
        browse(browser)
    end
end
