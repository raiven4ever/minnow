--!strict
local App = require("@minnow/app")
local Editor = require("@minnow/editor")
local Recall = require("@minnow/recall")
local Library = require("@minnow/library")
local Survival = require("@minnow/survival")
local Study = require("@minnow/study")

local parents: {[string]: App.Page} = {
    weakest = "material",
    match = "modes",
    custom = "modes",
    material = "modes",
    openings = "modes",
    editor = "custom",
    bots = "match",
    favorites = "openings",
}

local function back()
    local page = App.page()
    local parent = parents[page]
    if parent then
        App.go(parent)
    elseif page == "line" then
        App.go(if Editor.source().opening then "openings" else "custom")
    elseif page == "history" or page == "review" or page == "stats" then
        Recall.refresh()
    elseif page == "add" or page == "prepare" then
        Recall.cancel()
    elseif page == "study" then
        Study.leave()
    elseif page == "survival" then
        Survival.leave()
    elseif page == "library" then
        Library.leave()
    else
        App.refresh()
    end
end

local function shortcuts()
    if App.page() == "home" then
        App.shortcut("open", function()
            App.pickFile(Library.newImport)
        end)
        App.onDrop(Library.newImport)
    elseif App.page() == "study" then
        App.shortcut("left", Study.previous)
        App.shortcut("right", Study.next)
    end
end

return { back = back, shortcuts = shortcuts }
