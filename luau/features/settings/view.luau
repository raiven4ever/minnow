--!strict
local UI = require("@minnow/ui")
local App = require("@minnow/app")
local Play = require("@minnow/play")
local Bots = require("@minnow/bots")
local selector = require("../bots/selector")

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

local function window(draft: Play.Settings)
    UI.section("Training window")
    UI.choices({ "Adaptive", "Frozen" }, if draft.frozen then 2 else 1, function(index)
        draft.frozen = index == 2
    end)
    if not draft.frozen then
        UI.copy("The window grows with accepted moves and shrinks after mistakes.", 15)
        return
    end
    local target = Play.target(draft.target)
    UI.field("Streak target", draft.target, function(text)
        draft.target = text
    end, { inset = 20, fill = true, error = not target })
    if target then
        UI.copy("Choose how many correct moves in a row complete an attempt. Adaptive progress stays paused.", 15)
    else
        UI.copy("Enter a whole number of at least 1.", 15, "error")
    end
end

return function()
    local state = App.remember("settings", function()
        return { draft = Play.settings(), panel = nil :: Bots.Use?, title = "" }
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
    local valid = next(draft.grades) ~= nil and (not draft.frozen or Play.target(draft.target) ~= nil)
    UI.bar("Settings", close, function()
        UI.link("Save", save, valid)
    end)
    UI.menu("Engines", function()
        open("ALL", "Engines")
    end, { detail = "Create and manage shared configurations" })
    UI.section("Survival")
    choose("EVALUATION", "Evaluation engine")
    choose("OPPONENT", "Opponent engine")
    window(draft)
    UI.section("Queue playback")
    UI.column(function()
        UI.checkbox("Shuffle positions", draft.shuffle, function(value)
            draft.shuffle = value
        end)
        UI.text("Play in random order without repeating a position during a pass.")
        UI.checkbox("Loop queue", draft.loop, function(value)
            draft.loop = value
        end)
        UI.text("Continue automatically and repeat the queue until you tap Done.")
    end)
    filter(draft)
    UI.section("Recall")
    choose("RECALL", "Solution engine")
    UI.copy("Applies only to new answers. Saved solutions stay unchanged.", 15)
    UI.section("Bot games")
    UI.column(function()
        saving(draft)
    end, 8)
    UI.section("About")
    UI.menu("Minnow", nil, { value = "Version " .. draft.version })
    UI.space(12)
    UI.command("Save settings", save, { primary = true, enabled = valid })
end
