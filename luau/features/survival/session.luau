--!strict
local App = require("@minnow/app")
local UI = require("@minnow/ui")
local Survival = require("@minnow/survival")
local Library = require("@minnow/library")
local Recall = require("@minnow/recall")
local Study = require("@minnow/study")

local labels = {
    restart = "Restart",
    next = "Next position",
    library = "Return to library",
    home = "Home",
    retryAnalysis = "Retry analysis",
    retryMaia = "Retry Maia",
}

local function feedback(game: Survival.Session)
    if not game.grading and game.grade then
        local accuracy = string.format("%.1f%%", game.accuracy)
        local label = `{game.attempted}   ·   {game.grade}   ·   {accuracy}`
        UI.grade(game.grade, label)
    end
    if game.recommendation then
        local prefix = if App.desktop then "Best move  ·  " else "Best move · "
        UI.copy(prefix .. game.recommendation, nil, "ink")
    end
    local outcome = game.outcome
    if outcome then
        UI.row(function()
            UI.icon("task_alt", "green")
            UI.copy(outcome, nil, "ink")
        end)
    end
end

local function details(game: Survival.Session)
    UI.section("Move history")
    UI.column(function()
        UI.text(if game.history == "" then "Starting position" else game.history, { lineHeight = 25, color = "ink" })
    end, 0, 20, { fill = true })
    UI.section("Survival target")
    UI.column(function()
        UI.progress(game.streak / math.max(game.target, 1), 0, "green")
        local left = game.target - game.streak
        local label = if left <= 0 then "Target reached"
            elseif left == 1 then "Survive one more move"
            else `Survive {left} more moves`
        UI.text(label, { top = 10, color = "muted" })
        UI.text("Stockfish 19   /   " .. game.limit, { color = "muted", size = 14 })
    end, 0, 20, { fill = true })
end

local function controls(game: Survival.Session)
    if not game.grading and game.phase ~= "opponent" then
        UI.link("Add shown position to Recall", function()
            Recall.position("survival")
        end)
    end
    local action = game.action
    if action == "restart" then
        UI.command("Analyze blunder", Study.inspect)
    end
    if not game.grading and game.phase == "player" then
        UI.link("From library", Library.browse)
    end
    if action then
        UI.command(labels[action], function()
            Survival.perform(action)
        end, { primary = true })
    end
    if game.promoting then
        UI.promote(Survival.promote)
    end
end

return function()
    local game = Survival.session()
    UI.row(function()
        UI.icon("arrow_back", "ink", "Back", App.back)
        UI.text("Maia · 2000", { weight = 1, size = 18, bold = true })
        UI.text(`{game.streak} / {game.target}`, { color = "green", size = 18, bold = true })
    end, { inset = 12 })
    UI.text(game.status, { inset = 16, live = true, color = "muted", align = "center" })
    UI.board("survival", Survival.tap)
    feedback(game)
    if App.desktop then
        details(game)
    end
    UI.space()
    controls(game)
end
