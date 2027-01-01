--!strict
local UI = require("@minnow/ui")
local Board = require("@minnow/board")
local App = require("@minnow/app")
local Play = require("@minnow/play")
local Survival = require("@minnow/survival")
local Storage = require("@minnow/storage")
local Lines = require("@minnow/lines")
local Bots = require("@minnow/bots")
local selector = require("../bots/selector")
local chooseStart = require("./start")
local Setup = require("./setup")
local config = {}
type Config = Survival.Config

function config.pending()
    return App.persist("practiceRequest", function()
        return { phase = "", values = nil :: Config?, edit = false }
    end)
end

function config.defaults(): Config
    return { source = "Generated", color = "RANDOM", advantage = "BALANCED",
        white = "starter-generation", black = "starter-generation", position = "", specific = "",
        preference = "Specific", collection = "", link = "", method = "Latest", strategy = "Phase transition",
        inherit = true, grades = {}, half = "20", exclude = "10", generate = true, charging = true }
end

function config.load(phase: string, settings: Play.Training): Config
    local defaults = config.defaults()
    defaults.generate, defaults.charging = settings.generate, settings.charging
    local values = Storage.load("config/" .. phase, defaults)
    values.advantage = if phase == "MIDDLEGAME" then settings.middle.advantage else settings.ending.advantage
    if not Bots.exists(values.white) then values.white = defaults.white end
    if not Bots.exists(values.black) then values.black = defaults.black end
    local previous = Storage.load("last/" .. phase, "")
    values.position = if values.preference == "Remember last" and previous ~= "" and Lines.start(previous, phase).line
        then previous elseif Lines.start(values.specific, phase).line then values.specific else ""
    return values
end

function config.save(phase: string, values: Config)
    Storage.save("config/" .. phase, values)
end

function config.repeatSession(phase: string)
    local saved = Storage.load("session/" .. phase, nil :: Config?)
    if saved then Survival.configured(phase, saved, function() end) else Survival.repeatPhase(true) end
end

local function games(values: Config, names: {string}, keys: {[string]: string})
    UI.section("Collection")
    UI.dropdown("Collection", if values.collection == "" then "All games" else values.collection, names,
        function(value)
            values.collection = if value == "All games" then "" else value
            values.link = keys[value] or ""
        end)
    UI.section("Game selection")
    UI.dropdown("Selection", values.method, { "Latest", "Weighted", "Random" }, function(value) values.method = value end)
    if values.method == "Weighted" then
        UI.field("Recency half-life in games", values.half, function(text) values.half = text end, { fill = true, inset = 20 })
    end
    UI.field("Exclude recent games", values.exclude, function(text) values.exclude = text end, { fill = true, inset = 20 })
    UI.section("Starting position")
    UI.dropdown("Strategy", values.strategy, { "Phase transition", "Move classification" }, function(value)
        values.strategy = value
    end)
    if values.strategy == "Move classification" then
        UI.checkbox("Inherit global Survival filter", values.inherit, function(value) values.inherit = value end)
        if not values.inherit then
            for _, grade in Play.grades do
                UI.checkbox(grade, values.grades[grade] == true, function(value)
                    values.grades[grade] = if value then true else nil
                end)
            end
        end
    end
end

local function validate(values: Config): string
    if values.source == "Generated" then return "" end
    if values.method == "Weighted" and (tonumber(values.half) or 0) <= 0 then return "Enter a positive half-life." end
    if not string.match(values.exclude, "^%d+$") or (tonumber(values.exclude) or math.huge) > 2147483647 then
        return "Enter a nonnegative number of recent games."
    end
    if values.strategy == "Move classification" and not values.inherit and not next(values.grades) then
        return "Choose at least one classification."
    end
    return ""
end

local function engines(values: Config, open: (string) -> ())
    UI.section("Generation")
    local function button(title: string, id: string)
        local bot = Bots.get(id)
        UI.menu(title, function() open(title) end, { detail = bot.name .. " · " .. bot.details })
    end
    button("White engine", values.white)
    button("Black engine", values.black)
end

function config.view(phase: string, close: () -> (), global: Config?, apply: ((Config) -> ())?)
    local state = App.remember("phaseConfig/" .. phase, function()
        local choice: Config = if global then table.clone(global) else config.load(phase, Play.settings().training)
        local pending = config.pending()
        local previous = pending.values
        if not global and previous and pending.phase == phase then choice = previous end
        choice.grades = table.clone(choice.grades)
        if not global and Setup.preference().explicit then choice.color = Setup.preference().color end
        return { draft = choice, panel = "", names = { "All games" }, keys = {} :: {[string]: string},
            loading = false, loaded = false }
    end)
    local draft = state.draft
    if draft.source == "From games" and not state.loading and not state.loaded then
        state.loading = true
        Lines.catalog(function(result)
            state.loading, state.loaded = false, true
            for title, id in result.keys or {} do
                state.keys[title] = id
                if id == draft.link then draft.collection = title end
            end
            for _, name in result.names or {} do table.insert(state.names, name) end
        end)
    end
    local function finish() state.panel = "" end
    local function open(title: string) state.panel = title end
    if state.panel == "start" then
        chooseStart(phase, finish, function(line)
            if global then draft.specific = line else draft.position = line end
            finish()
        end)
        return
    elseif state.panel ~= "" then
        local white = state.panel == "White engine"
        selector(state.panel, "PLAYER", if white then draft.white else draft.black, finish, function(id)
            if white then draft.white = id else draft.black = id end
            finish()
        end, nil, { white = draft.white, black = draft.black })
        return
    end
    App.onBack(close)
    local title = if phase == "MIDDLEGAME" then "Middlegame" else "Endgame"
    UI.bar(if global then title .. " configuration" else title, close)
    local fromGames = draft.source == "From games"
    UI.choices({ "Generated", "From games" }, if fromGames then 2 else 1, function(index)
        draft.source = if index == 1 then "Generated" else "From games"
        if index == 1 and draft.color == "ORIGINAL" then draft.color = "RANDOM" end
    end)
    if fromGames then
        if state.loading then
            UI.progress()
            return
        end
        UI.section("Play as")
        local colors = { "ORIGINAL", "WHITE", "RANDOM", "BLACK" }
        UI.choices({ "Original", "White", "Random", "Black" }, table.find(colors, draft.color) or 3, function(i)
            draft.color = colors[i]
        end)
        games(draft, state.names, state.keys)
    else
        Setup.color(draft.color, function(value) draft.color = value end)
        engines(draft, open)
        UI.section("Starting position")
        if global then
            UI.dropdown("Use", draft.preference, { "Specific", "Remember last" }, function(value) draft.preference = value end)
        end
        local saved = if global then draft.specific else draft.position
        local preview = Lines.start(saved, phase)
        UI.preview(Board.still(preview.fen or App.initialFen, draft.color ~= "BLACK"), 160)
        UI.menu(if global then "Specific default" else "Starting position", function() open("start") end,
            { detail = if saved == "" or saved == App.initialFen then "Standard starting position"
                elseif preview.name and preview.name ~= "" then preview.name else preview.fen or "Standard fallback" })
        UI.section("Starting advantage")
        UI.dropdown("Advantage", string.sub(draft.advantage, 1, 1) .. string.lower(string.sub(draft.advantage, 2)),
            { "Balanced", "Winning", "Losing", "Any" }, function(value) draft.advantage = string.upper(value) end)
    end
    if global then
        UI.checkbox("Background generation", draft.generate, function(value) draft.generate = value end)
        UI.checkbox("Only while charging", draft.charging, function(value) draft.charging = value end)
        UI.link("Restore defaults", function() state.draft = config.defaults() end)
    end
    local issue = validate(draft)
    if issue ~= "" then UI.copy(issue, 15, "error") end
    UI.command(if global then "Apply to draft" else "Start practice", function()
        if apply then
            apply(draft)
            close()
        else
            local pending = config.pending()
            pending.phase, pending.values = phase, draft
            Survival.configured(phase, draft, function()
                pending.phase, pending.values = "", nil
                if not fromGames then Storage.save("last/" .. phase, draft.position) end
                Storage.save("session/" .. phase, draft)
            end)
        end
    end, { primary = true, enabled = issue == "" })
end

return config
