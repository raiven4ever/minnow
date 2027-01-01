--!strict
local UI = require("@minnow/ui")
local App = require("@minnow/app")
local Play = require("@minnow/play")
local Bots = require("@minnow/bots")
local Links = require("../library/links")
local Identities = require("../library/identities")
local Survival = require("@minnow/survival")
local Config = require("../survival/config")
local Storage = require("@minnow/storage")
local Catalog = require("./catalog")
local selector = require("../bots/selector")

local function saving(draft: Play.Settings, title: string)
    UI.text(title, { inset = 20 })
    UI.choices({ "Automatic", "Manual" }, if draft.automatic then 1 else 2, function(index)
        draft.automatic = index == 1
    end)
end

local function training(add: Catalog.Register, draft: Play.Settings)
    local description = if draft.frozen then "Choose how many correct moves in a row complete an attempt. Adaptive progress stays paused."
        else "The window grows with accepted moves and shrinks after mistakes."
    add("Survival", "Training window", description, "adaptive frozen streak target correct moves", function(title)
        UI.text(title, { style = "titleMedium", inset = 20 })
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
        local draft = Play.settings()
        local configs = { MIDDLEGAME = Config.load("MIDDLEGAME", draft.training), ENDGAME = Config.load("ENDGAME", draft.training) }
        return { opening = Storage.load("openingColor", "RANDOM"), linked = false, phase = "", configs = configs :: {[string]: Survival.Config}, identity = false, rules = Identities.read(), search = { query = "", focus = "", collapsed = {} } :: Catalog.Search, draft = draft, panel = nil :: Bots.Use?, title = "" }
    end)
    if state.linked then
        Links.view(function() state.linked = false end, true)
        return
    end
    if state.identity then
        Identities.edit(state.rules, function() state.identity = false end)
        return
    end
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
    if state.phase ~= "" then
        local key = state.phase
        local pool = if key == "MIDDLEGAME" then draft.training.middle else draft.training.ending
        state.configs[key].advantage = pool.advantage
        Config.view(key, function() state.phase = "" end, state.configs[key], function(values)
            state.configs[key] = values
            pool.advantage = values.advantage
        end)
        return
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
        for key, values in state.configs do Config.save(key, values) end
        Storage.save("openingColor", state.opening)
        Identities.save(state.rules)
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
    add("Library", "Linked collections", "Manage refresh preferences and offline caches.", "chess.com lichess github directory", function(title)
        UI.menu(title, function() state.linked = true end)
    end)
    add("Library", "My identities", "Recognize your side and result in imported and linked games.", "player names alias PGN site event", function(title)
        UI.menu(title, function() state.identity = true end)
    end)
    training(add, draft)
    local queue = "Survival / Queue playback"
    add(queue, "Shuffle positions", "Play in random order without repeating a position during a pass.", "", function(title)
        UI.checkbox(title, draft.shuffle, function(value) draft.shuffle = value end)
    end)
    add(queue, "Loop queue", "Continue automatically and repeat the queue until you tap Done.", "playlist", function(title)
        UI.checkbox(title, draft.loop, function(value) draft.loop = value end)
    end)
    add("Survival / Opening", "Default color", "Choose your side for standard and named openings.", "play as white random black pinned variation", function(title)
        local colors = { "WHITE", "RANDOM", "BLACK" }
        UI.text(title, { inset = 20 })
        UI.choices({ "White", "Random", "Black" }, table.find(colors, state.opening) or 2, function(index)
            state.opening = colors[index]
        end)
    end)
    for _, name in { "Middlegame", "Endgame" } do
        add("Survival / " .. name, "Configuration", "Generated positions or games from a collection.",
            "white black generation engines starting position source specific remember last recency half-life classification original resource charging background weighted latest random exclude recent games FEN PGN opening advantage filter",
            function(title) UI.menu(title, function() state.phase = string.upper(name) end, { detail = name }) end)
        Catalog.pool(add, name, if name == "Middlegame" then draft.training.middle else draft.training.ending)
    end
    Catalog.training(add, draft.training, state.configs)
    add("Recall / Engine", "Solution engine", "Find the exact best move for each review.", "Stockfish Patricia live evaluation", function(title)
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
