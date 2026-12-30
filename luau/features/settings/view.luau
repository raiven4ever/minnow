--!strict
local UI = require("@minnow/ui")
local App = require("@minnow/app")
local Play = require("@minnow/play")
local Bots = require("@minnow/bots")
local Catalog = require("./catalog")
local selector = require("../bots/selector")

local function saving(draft: Play.Settings, title: string)
    UI.text(title)
    UI.choices({ "Automatic", "Manual" }, if draft.automatic then 1 else 2, function(index)
        draft.automatic = index == 1
    end)
end

local function training(add: Catalog.Register, draft: Play.Settings)
    local description = if draft.frozen then "Choose how many correct moves in a row complete an attempt. Adaptive progress stays paused."
        else "The window grows with accepted moves and shrinks after mistakes."
    add("Survival", "Training window", description, "adaptive frozen streak target correct moves", function(title)
        UI.text(title, { style = "titleMedium" })
        UI.choices({ "Adaptive", "Frozen" }, if draft.frozen then 2 else 1, function(index)
            draft.frozen = index == 2
        end)
    end)
    if draft.frozen then
        add("Survival", "Streak target", "", "fixed frozen moves", function(title)
            local target = Play.target(draft.target)
            UI.field(title, draft.target, function(text)
                draft.target = text
            end, { inset = 20, fill = true, error = not target })
            if not target then UI.copy("Enter a whole number of at least 1.", 15, "error") end
        end)
    end
    local path = "Survival / Survival moves"
    for _, grade in Play.grades do
        add(path, grade, "", "import classification filter", function(title)
            UI.checkbox(title, draft.grades[grade] == true, function(checked)
                draft.grades[grade] = if checked then true else nil
            end)
        end)
    end
    add(path, "Reset move filter", "Train from positions before these moves. Hiding a position keeps your progress.", "default", function(title)
        if not next(draft.grades) then UI.copy("Choose at least one classification.", 15, "error") end
        UI.link(title, function() draft.grades = Play.defaultGrades() end)
    end)
end

return function()
    local state = App.remember("settings", function()
        return { search = { query = "", focus = "", collapsed = {} } :: Catalog.Search, draft = Play.settings(), panel = nil :: Bots.Use?, title = "" }
    end)
    local draft = state.draft
    local function close()
        if App.page() == "modeSettings" then
            App.go("modes")
        else
            App.refresh()
        end
    end
    local function open(use: Bots.Use, title: string)
        state.panel, state.title = use, title
    end
    local role = state.panel
    if role then
        local function finish()
            state.panel = nil
        end
        selector(state.title, role, draft.roles[role], finish, function(id)
            draft.roles[role] = id
            finish()
        end, nil, draft.roles)
        return
    end
    local function choose(use: Bots.Use, title: string)
        local engine = Bots.get(draft.roles[use])
        UI.menu(title, function()
            open(use, title)
        end, { detail = engine.name .. " / " .. engine.details })
    end
    App.onBack(close)
    local function save()
        Play.saveSettings(draft)
        close()
    end
    local errorText = Play.validate(draft.training)
    local valid = errorText == "" and next(draft.grades) ~= nil and (not draft.frozen or Play.target(draft.target) ~= nil)
    UI.bar("Settings", close, function()
        UI.link("Save", save, valid)
    end)
    local fields: {Catalog.Field} = {}
    local function add(path: string, label: string, description: string, keywords: string, render: (string) -> ())
        table.insert(fields, { path = path, label = label, description = description, keywords = keywords, render = render })
    end
    add("Engines", "Engines", "Create and manage shared configurations.", "stockfish maia patricia depth time nodes", function(title)
        UI.menu(title, function() open("ALL", title) end)
    end)
    add("Survival", "Evaluation engine", "", "analysis grade", function(title) choose("EVALUATION", title) end)
    add("Survival", "Opponent engine", "", "reply bot", function(title) choose("OPPONENT", title) end)
    training(add, draft)
    local queue = "Survival / Queue playback"
    add(queue, "Shuffle positions", "Play in random order without repeating a position during a pass.", "", function(title)
        UI.checkbox(title, draft.shuffle, function(value) draft.shuffle = value end)
    end)
    add(queue, "Loop queue", "Continue automatically and repeat the queue until you tap Done.", "playlist", function(title)
        UI.checkbox(title, draft.loop, function(value) draft.loop = value end)
    end)
    Catalog.training(add, draft.training)
    add("Recall", "Solution engine", "Applies only to new answers. Saved solutions stay unchanged.", "Patricia", function(title)
        choose("RECALL", title)
    end)
    local savingHint = if draft.automatic then "Every finished game appears in Games."
        else "Tap Save to Library on the result screen to keep a game."
    add("Bot games", "Save completed games to Library", savingHint, "automatic manual PGN", function(title)
        saving(draft, title)
    end)
    add("About", "Minnow", "", "version", function(title) UI.menu(title, nil, { value = "Version " .. draft.version }) end)
    Catalog.search(state.search, fields)
    if errorText ~= "" then UI.copy(errorText, 15, "error") end
    UI.space(12)
    UI.command("Save settings", save, { primary = true, enabled = valid })
end
