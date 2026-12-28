--!strict
local Board = require("@minnow/board")
local UI = require("@minnow/ui")
local App = require("@minnow/app")
local Library = require("@minnow/library")
local Play = require("@minnow/play")
local Recall = require("@minnow/recall")
local Browser = require("./browser")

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

local function actions(item: Library.Item, white: boolean)
    UI.space(14)
    UI.pair("Analyze", function()
        Library.analyze(item.id)
    end, "Survive", function()
        Library.survive(item.id, white)
    end)
    UI.command(if item.game then "Play from a move" else "Play from here", function()
        App.prepare(function()
            Play.source(item.id, false, -1, "")
        end)
    end)
    UI.command("Add to Recall", function()
        Recall.prepare({ item.id }, white)
    end)
    UI.space()
    local verb = if App.desktop then "Copy" else "Share"
    local format = if item.game then "PGN" else "FEN"
    UI.menu(`{verb} {format}`, function()
        App.share({ item.raw })
    end)
end

return function(browser: Browser.Browser, item: Library.Item)
    local state = App.remember("item/" .. item.id, function()
        return { editing = false, white = true }
    end)
    App.onBack(Library.closeItem)
    UI.bar(item.title, Library.closeItem, function()
        if item.game then
            UI.export(item.raw)
        end
        if not item.deleted then
            UI.link(if state.editing then "Done" else "Edit", function()
                state.editing = not state.editing
            end)
        end
    end)
    if state.editing then
        edit(browser, item)
    end
    UI.preview(Board.still(item.fen), if item.game then 220 else 266)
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
        UI.section("My side in Survival")
        UI.choices({ "White", "Black" }, if state.white then 1 else 2, function(index)
            state.white = index == 1
        end)
    else
        UI.title(detail)
        local labels = table.clone(item.collections)
        table.insert(labels, 1, "Saved position")
        UI.copy(table.concat(labels, "  ·  "), 15)
    end
    actions(item, state.white)
end
