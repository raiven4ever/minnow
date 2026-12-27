--!strict
local App = require("@minnow/app")
local UI = require("@minnow/ui")
local Library = require("@minnow/library")
local Recall = require("@minnow/recall")
local Browser = require("./browser")

local function paste(browser: Browser.Browser)
    local target = browser.folder
    local clip = browser.clip
    if target == "" then
        UI.copy(`Choose a collection to paste {#clip} items.`, 16)
    else
        UI.command(`Paste {#clip} into {target}`, function()
            Library.move(clip, if browser.source == "" then nil else browser.source, target)
            browser.clip = {}
        end, { primary = true, enabled = target ~= browser.source })
    end
    UI.link("Cancel paste", function()
        browser.clip = {}
    end)
end

local function trash(browser: Browser.Browser)
    UI.confirm("Move to Trash?", "Remove from every collection. Restore items and their training history for 30 days.",
        function()
            Library.trash(browser.selected)
            Browser.clear(browser)
        end, "Move to Trash", true)
end

local function actions(browser: Browser.Browser, items: {string})
    local ids = browser.selected
    UI.section(`{#ids} selected`)
    if #ids == 0 then
        return
    end
    local function copy()
        Browser.copy(browser, false)
    end
    if browser.folder ~= "" then
        UI.pair("Cut", function()
            Browser.copy(browser, true)
        end, "Copy", copy)
    else
        UI.command("Copy to collection", copy)
    end
    local function selection()
        local result = {}
        for _, id in items do
            if table.find(ids, id) then
                table.insert(result, id)
            end
        end
        return result
    end
    UI.menu(if App.desktop then "Copy text" else "Share", function()
        local texts = {}
        for _, item in Library.fetch(selection()) do
            table.insert(texts, item.raw)
        end
        App.share(texts)
    end)
    UI.menu("Add to Recall", function()
        Recall.prepare(selection(), true)
    end)
    if browser.folder ~= "" then
        UI.menu(`Remove from {browser.folder}`, function()
            Library.remove(ids, browser.folder)
            Browser.clear(browser)
        end, { detail = "Keep items in your library" })
    end
    UI.menu("Move to Trash", function()
        trash(browser)
    end, { detail = "Remove from every collection", error = true })
    UI.space(42)
    UI.copy("Deleted items can be restored for 30 days.", 14)
end

return { paste = paste, actions = actions }
