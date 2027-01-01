--!strict
local App = require("@minnow/app")
local UI = require("@minnow/ui")
local Survival = require("@minnow/survival")
local Config = require("./features/survival/config")
local navigation = require("./features/navigation")
local material = require("./features/play/material")
local sources = require("./features/play/sources")
local import = require("./features/survival/import")

local function loading()
    UI.heading(App.status().title)
    if not App.desktop then
        UI.space()
    end
    UI.spinner()
    if App.status().title == "Finding a training position" or string.find(App.status().title, "Maia", 1, true) then
        UI.command("Cancel", Survival.open)
    end
    if not App.desktop then
        UI.space()
    end
end

local function failure()
    UI.heading("Minnow")
    if not App.desktop then
        UI.space()
    end
    UI.copy(App.status().message, nil, "ink")
    if not App.desktop then
        UI.space()
    end
    local pending = Config.pending()
    if pending.values then
        UI.command("Change practice configuration", function()
            pending.edit = true
            Survival.open()
        end, { primary = true })
        UI.command("Home", App.refresh)
        return
    end
    UI.command("Import PGN", function()
        App.pickFile(Survival.import)
    end, { primary = true, icon = if App.desktop then nil else "upload_file" })
    UI.command("Home", App.refresh)
end

local views: {[string]: () -> ()} = {
    home = require("./features/home/view"),
    settings = require("./features/settings/view"),
    modeSettings = require("./features/settings/view"),
    shortcuts = require("./features/home/shortcuts"),
    library = require("./features/library/view"),
    choose = import.choose,
    importing = import.progress,
    training = require("./features/survival/modes"),
    pool = require("./features/survival/pool"),
    queue = require("./features/survival/queue"),
    survival = require("./features/survival/session"),
    study = require("./features/analysis/board"),
    modes = require("./features/play/modes"),
    openings = sources,
    favorites = sources,
    custom = sources,
    material = material.material,
    weakest = material.weakest,
    line = require("./features/play/line"),
    editor = require("./features/editor/view"),
    bots = require("./features/bots/picker"),
    match = require("./features/play/match"),
    game = require("./features/play/game"),
    add = require("./features/recall/add"),
    prepare = require("./features/recall/prepare"),
    deck = require("./features/recall/deck"),
    review = require("./features/recall/review"),
    history = require("./features/recall/history"),
    stats = require("./features/recall/stats"),
    loading = loading,
    failure = failure,
}

local function feedback(page: App.Page)
    if page == "prepare" or not App.status().practice then
        return
    end
    if App.status().busy and page ~= "game" then
        UI.progress()
    end
    if App.status().message ~= "" then
        UI.copy(App.status().message, 15, "error")
    end
end

return App.run(navigation.transition, navigation.resolve, function()
    local page = App.page()
    if page ~= "home" then
        App.onBack(navigation.back)
    end
    navigation.shortcuts()
    UI.layout(if page == "library" then "full" elseif page == "material" then "fixed" else "scroll")
    feedback(page)
    views[page]()
end)
