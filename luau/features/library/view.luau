--!strict
local UI = require("@minnow/ui")
local App = require("@minnow/app")
local Library = require("@minnow/library")
local Browser = require("./browser")
local grid = require("./grid")
local selection = require("./selection")
local itemPage = require("./item")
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
