--!strict
local App = require("@minnow/app")
local UI = require("@minnow/ui")
local Survival = require("@minnow/survival")
local navigation = require("./navigation")
local material = require("./play/material")
local sources = require("./play/sources")
local import = require("./survival/import")

local function loading()
    UI.heading(App.title())
    if not App.desktop then
        UI.space()
    end
    UI.spinner()
    if not App.desktop then
        UI.space()
    end
end

local function failure()
    UI.heading("Minnow")
    if not App.desktop then
        UI.space()
    end
    UI.copy(App.message(), nil, "ink")
    if not App.desktop then
        UI.space()
    end
    UI.command("Import PGN", function()
        App.pickFile(Survival.import)
    end, { primary = true, icon = if App.desktop then nil else "upload_file" })
    UI.command("Home", App.refresh)
end

local views: {[string]: () -> ()} = {
    home = require("./home/view"),
    shortcuts = require("./home/shortcuts"),
    library = require("./library/view"),
    choose = import.choose,
    importing = import.progress,
    survival = require("./survival/session"),
    study = require("./analysis/board"),
    modes = require("./play/modes"),
    openings = sources,
    favorites = sources,
    custom = sources,
    material = material.material,
    weakest = material.weakest,
    line = require("./play/line"),
    editor = require("./editor/view"),
    bots = require("./bots/picker"),
    match = require("./play/match"),
    game = require("./play/game"),
    add = require("./recall/add"),
    prepare = require("./recall/prepare"),
    deck = require("./recall/deck"),
    review = require("./recall/review"),
    history = require("./recall/history"),
    stats = require("./recall/stats"),
    loading = loading,
    failure = failure,
}

local function feedback(page: App.Page)
    if page == "prepare" or not App.practice() then
        return
    end
    if App.busy() and page ~= "game" then
        UI.progress()
    end
    if App.message() ~= "" then
        UI.copy(App.message(), 15, "error")
    end
end

return function()
    local page = App.page()
    if page ~= "home" then
        App.onBack(navigation.back)
    end
    navigation.shortcuts()
    UI.layout(if page == "library" then "full" elseif page == "material" then "fixed" else "scroll")
    feedback(page)
    views[page]()
end
