--!strict
local Board = require("@minnow/board")
local UI = require("@minnow/ui")
local App = require("@minnow/app")
local Library = require("@minnow/library")
local Play = require("@minnow/play")
local Recall = require("@minnow/recall")
local Browser = require("./browser")
local Links = require("./links")
local Setup = require("../survival/setup")

local function edit(browser: Browser.Browser, item: Library.Item)
    UI.menu("Rename", function()
        UI.prompt("Rename", item.title, function(title)
            Library.rename(item.id, title)
        end)
    end)
    UI.menu(if item.game then "Practise an opening" else "Set up position", function()
        App.prepare(function()
            Play.source(item.id, item.game, -1, "")
        end)
    end)
    UI.menu("Select", function()
        Browser.toggle(browser, item.id)
        Library.closeItem()
    end)
    UI.selectable(function()
        UI.copy(item.raw, 14)
    end)
end

local function actions(item: Library.Item, setup: () -> ())
    UI.space(14)
    UI.pair("Analyze", function()
        Library.analyze(item.id)
    end, "Survive", setup)
    if item.id:sub(1, 1) ~= "-" then
        UI.command(if item.game then "Play from a move" else "Play from here", function()
            App.prepare(function()
                Play.source(item.id, false, -1, "")
            end)
        end)
    end
    UI.command(if item.game then "Add game to Recall" else "Add position to Recall", function()
        Recall.prepare({ item.id }, true)
    end)
    if item.id:sub(1, 1) == "-" then Links.actions(item.id, Library.closeItem) end
    UI.space()
    local verb = if App.desktop then "Copy" else "Share"
    local format = if item.game then "PGN" else "FEN"
    UI.menu(`{verb} {format}`, function()
        App.share({ item.raw })
    end)
    if item.game then UI.export(item.raw) end
end

return function(browser: Browser.Browser, item: Library.Item)
    local state = App.remember("item/" .. item.id, function()
        return { editing = false, setup = false }
    end)
    if state.setup then
        Setup.item(item, function() state.setup = false end)
        return
    end
    App.onBack(Library.closeItem)
    UI.bar(item.title, Library.closeItem, function()
        if not item.deleted and item.id:sub(1, 1) ~= "-" then
            UI.link(if state.editing then "Done" else "Edit", function()
                state.editing = not state.editing
            end)
        end
    end)
    if state.editing then
        edit(browser, item)
    end
    if state.editing then return end
    UI.preview(Board.still(item.fen), if item.game then 220 else 266)
    if item.id:sub(1, 1) == "-" then UI.copy("Linked game · Read only. Survival retains a personal training copy.", 14) end
    local detail = item.description
    if item.deleted then
        UI.copy(detail)
        UI.command("Restore", function()
            Library.restore({ item.id })
        end, { primary = true })
        return
    end
    if item.game then
        UI.copy(detail .. "  ·  Game", 16)
    else
        UI.title(detail)
        local labels = table.clone(item.collections)
        table.insert(labels, 1, "Saved position")
        UI.copy(table.concat(labels, "  ·  "), 15)
    end
    actions(item, function() state.setup = true end)
end
