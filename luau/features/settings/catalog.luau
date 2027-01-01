--!strict
local UI = require("@minnow/ui")
local Survival = require("@minnow/survival")
local Play = require("@minnow/play")

type Render = (string) -> ()
export type Field = { path: string, label: string, description: string, keywords: string, render: Render }
export type Register = (string, string, string, string, Render) -> ()
export type Search = { query: string, focus: string, collapsed: {[string]: boolean} }

local function pool(add: Register, name: string, values: Play.Pool)
    local path = "Survival / " .. name
    local function count(key: string, label: string, help: string, keywords: string)
        add(path, label, help, keywords, function(title)
            UI.field(title, values[key], function(text) values[key] = text end, { fill = true, inset = 20 })
        end)
    end
    count("minimum", "Minimum population", "Refill below this number of positions.", "minimum size")
    count("maximum", "Maximum automatic population", "Manual additions are outside this limit.", "capacity cap")
    count("recent", "Recently played positions excluded", "Avoid repeats when alternatives exist.", "recent history")
    count("retire", "Successes before retirement", "Manual positions never retire.", "wins completions")
    count("fresh", "New positions per completion", "Request fresh positions after a successful exercise.", "replenish refill")
    count("cap", "Maximum starting evaluation", "Absolute Stockfish evaluation in pawns for automatic admission.", "advantage limit")
    add(path, "Starting advantage", "Relative to your color. Balanced is within half a pawn.", "winning losing any", function(title)
        local label = string.upper(string.sub(values.advantage, 1, 1)) .. string.lower(string.sub(values.advantage, 2))
        UI.dropdown(title, label, { "Balanced", "Winning", "Losing", "Any" }, function(value)
            values.advantage = string.upper(value)
        end)
    end)
    add(path, "Restore defaults", "", "reset", function(title)
        UI.link(title, function()
            for key, value in Play.defaults() do values[key] = value end
        end)
    end)
end

local function training(add: Register, draft: Play.Training, configs: {[string]: Survival.Config})
    local path = "Survival / Recall"
    add(path, "Automatically add mistakes to Recall", "Answers are evaluated when you review.", "spaced repetition puzzles", function(title)
        UI.checkbox(title, draft.autoRecall, function(value) draft.autoRecall = value end)
    end)
    for _, grade in { "Inaccuracy", "Mistake", "Blunder" } do
        local name = if grade == "Inaccuracy" then "Inaccuracies" else grade .. "s"
        add(path, name, "", "automatic enrollment " .. grade, function(title)
            UI.checkbox(title, draft.enroll[grade], function(value) draft.enroll[grade] = value end)
        end)
    end
    path = "Survival / Generation"
    add(path, "Background generation", "Set both phases together. Each phase can override this in Configuration.",
        "self-play automatic refill", function(title)
            UI.checkbox(title, draft.generate, function(value)
                draft.generate = value
                for _, config in configs do config.generate = value end
            end)
        end)
    add(path, "Only while charging", "Limit background generation to external power.", "battery energy", function(title)
        UI.checkbox(title, draft.charging, function(value)
            draft.charging = value
            for _, config in configs do config.charging = value end
        end)
    end)
end

local function search(state: Search, fields: {Field})
    UI.field("Search settings", state.query, function(text)
        state.query = text
        state.focus = ""
    end, { inset = 20, fill = true })
    local query = string.lower(state.query):match("^%s*(.-)%s*$") or ""
    if query ~= "" then
        UI.link("Clear search", function() state.query = "" end)
        local matches = 0
        for _, field in fields do
            local text = table.concat({ field.label, field.path, field.description, field.keywords }, " ")
            if string.find(string.lower(text), query, 1, true) then
                matches += 1
                UI.menu(field.label, function()
                    state.collapsed[field.path] = false
                    state.focus = field.path .. "/" .. field.label
                    state.query = ""
                end, { detail = field.path })
            end
        end
        if matches == 0 then UI.copy("No settings found. Try a shorter search.", 16) end
        return
    end
    local grouped: {[string]: {Field}} = {}
    local paths: {string} = {}
    for _, field in fields do
        if not grouped[field.path] then
            grouped[field.path] = {}
            table.insert(paths, field.path)
        end
        table.insert(grouped[field.path], field)
    end
    local ordered: {Field} = {}
    for _, path in paths do
        for _, field in grouped[path] do table.insert(ordered, field) end
    end
    local previous = ""
    for _, field in ordered do
        local path = field.path
        if previous ~= path then
            previous = path
            UI.section(path, function()
                UI.link(if state.collapsed[path] then "Show" else "Hide", function()
                    state.collapsed[path] = not state.collapsed[path]
                end)
            end)
        end
        if not state.collapsed[path] then
            local key = path .. "/" .. field.label
            UI.destination(key, state.focus == key, function()
                field.render(field.label)
                if field.description ~= "" then UI.text(field.description, { color = "muted", size = 14, inset = 20 }) end
            end)
        end
    end
end

return { pool = pool, training = training, search = search }
