--!strict
local UI = require("@minnow/ui")
local App = require("@minnow/app")
local Play = require("@minnow/play")

local function limits(draft: Play.Settings)
    UI.column(function()
        UI.text("Survival analysis", { style = "titleMedium" })
        UI.text("Stockfish checks moves while you think. Choose one limit per search. Save keeps all three values.")
        for _, kind in Play.limits do
            local value = draft.amounts[kind.id]
            UI.radioField(kind.label, draft.active == kind.id, function()
                draft.active = kind.id
            end, value, function(amount)
                draft.amounts[kind.id] = amount
            end, Play.limitError(kind.id, value))
        end
    end, 8)
end

local function filter(draft: Play.Settings)
    UI.column(function()
        UI.text("Survival moves", { style = "titleMedium" })
        UI.text("Train from positions before these moves. Hiding a position keeps your progress.")
        for _, grade in Play.grades do
            UI.checkbox(grade, draft.grades[grade] == true, function(checked)
                draft.grades[grade] = if checked then true else nil
            end)
        end
        if not next(draft.grades) then
            UI.text("Choose at least one classification.", { color = "error" })
        end
        UI.link("Reset move filter", function()
            draft.grades = Play.defaultGrades()
        end)
    end)
end

local function saving(draft: Play.Settings)
    UI.text("Save completed games to Library")
    UI.choices({ "Automatic", "Manual" }, if draft.automatic then 1 else 2, function(index)
        draft.automatic = index == 1
    end)
    UI.text(if draft.automatic then "Every finished game appears in Games."
        else "Tap Save to Library on the result screen to keep a game.")
    UI.text("You can always share a PGN. Recall stays opt-in.")
end

return function(saved: (() -> ())?)
    local dialog = App.remember("gameSettings", function()
        return { draft = nil :: Play.Settings? }
    end)
    UI.link("Settings", function()
        dialog.draft = Play.settings()
    end)
    local draft = dialog.draft
    if not draft then
        return
    end
    local function close()
        dialog.draft = nil
    end
    UI.dialog("Game settings", close, function()
        limits(draft)
        UI.divider()
        filter(draft)
        UI.divider()
        saving(draft)
    end, {
        cancel = "Cancel",
        confirm = "Save",
        enabled = Play.validSettings(draft),
        submit = function()
            Play.saveSettings(draft)
            close()
            if saved then
                saved()
            end
        end,
    })
end
