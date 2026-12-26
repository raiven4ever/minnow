--!strict
local UI = require("@minnow/ui")
local Bots = require("@minnow/bots")

local function engine(draft: Bots.Draft, random: boolean)
    UI.menu("Engine", function()
        if not random then
            local defaults = Bots.defaults(not draft.maia)
            draft.maia = defaults.maia
            draft.level = defaults.level
            draft.budget = defaults.budget
        end
    end, { value = if draft.maia then "Maia 3" else "Stockfish 19" })
end

local function parameters(draft: Bots.Draft)
    local level = if draft.maia then "Maia Elo" else "Skill level"
    local budget = if draft.maia then "Temperature" else "Nodes"
    UI.menu(level, function()
        local label = if draft.maia then "Maia Elo (800–2400)" else "Skill (0–20)"
        UI.prompt(label, draft.level, function(value)
            draft.level = value
        end)
    end, { value = draft.level })
    UI.menu("Search limit", nil, { value = budget })
    UI.menu(budget, function()
        local label = if draft.maia then "Temperature (0–2, above zero)" else "Nodes (1–40000)"
        UI.prompt(label, draft.budget, function(value)
            draft.budget = value
        end)
    end, { value = draft.budget })
end

return function(draft: Bots.Draft, random: boolean, cancel: () -> (), select: (string?) -> ())
    UI.bar("Edit bot", cancel, function()
        UI.link("Cancel", cancel)
    end)
    UI.section("Name")
    UI.field("", draft.name, function(name)
        draft.name = name
    end, { inset = 20 })
    UI.space(14)
    UI.column(function()
        engine(draft, random)
        parameters(draft)
    end)
    local valid = Bots.valid(draft)
    UI.space()
    UI.notice("This bot has no current strength estimate. Games against it won’t affect your rating.", "Unrated")
    if not valid and draft.name:find("%S") then
        UI.copy("Check the name and engine settings.", nil, "error")
    end
    UI.space()
    UI.command("Save bot", function()
        select(Bots.save(draft))
    end, { primary = true, enabled = valid })
end
