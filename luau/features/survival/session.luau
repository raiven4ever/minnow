--!strict
local Board = require("@minnow/board")
local Navigation = require("../navigation")
local App = require("@minnow/app")
local UI = require("@minnow/ui")
local Config = require("./config")
local Survival = require("@minnow/survival")
local Library = require("@minnow/library")
local Recall = require("@minnow/recall")
local Study = require("@minnow/study")

local objectives: {[string]: string} = {
    OPENING = "Opening · Reach the middlegame",
    MIDDLEGAME = "Middlegame · Reach the endgame",
    ENDGAME = "Endgame · Win or draw",
}

local function status(game: Survival.Session): string
    if game.checking then
        return `Checking {game.status}…`
    elseif game.status ~= "" then
        return game.status
    elseif game.phase == "opponent" then
        return game.opponent .. " is thinking…"
    elseif game.phase == "review" then
        return "Attempt ended"
    elseif game.phase == "complete" then
        return "Exercise complete"
    end
    local color = if game.white then "White" else "Black"
    return color .. (if game.check then " in check" else "") .. " · Your move"
end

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
    if game.coaching and game.phase ~= "opponent" then
        UI.copy("Coach · " .. game.coaching.label .. "  " .. game.coaching.text, 15, "ink")
    end
    local outcome = game.outcome
    if outcome then
        UI.row(function()
            UI.icon(if game.success then "task_alt" else "close", if game.success then "green" else "ink")
            UI.copy(outcome, nil, "ink")
        end)
    end
end

local function details(game: Survival.Session)
    UI.section("Move history")
    UI.column(function()
        UI.text(if game.history == "" then "Starting position" else game.history, { lineHeight = 25, color = "ink" })
    end, 0, 20, { fill = true })
    if game.objective then return end
    UI.section("Survival target")
    UI.column(function()
        UI.progress(game.streak / math.max(tonumber(game.target) or 1, 1), 0, "green")
        local left = game.left
        local label = if left == "0" then "Target reached"
            elseif left == "1" then "Survive one more move"
            else `Survive {left} more moves`
        UI.text(label, { top = 10, color = "muted" })
        UI.text(game.limit, { color = "muted", size = 14 })
    end, 0, 20, { fill = true })
end

local function completed(game: Survival.Session)
    if game.objective then
        local phase = game.objective
        local function another()
            if phase == "OPENING" then Survival.repeatPhase(true) else Config.repeatSession(phase) end
        end
        UI.command("Practice another", another, { primary = true })
        UI.command("Play again", function() Survival.repeatPhase(false) end)
        UI.command("Done", Survival.done)
        if game.loop then App.after("next-phase", 2500, another) end
        return
    end
    local function again()
        Survival.replay(false)
    end
    local function advance()
        if game.remaining > 0 and game.id ~= "-1" then
            Survival.next()
        else
            Survival.replay(true)
        end
    end
    if game.loop then
        UI.copy(if game.remaining > 0 and game.id ~= "-1" then "Next position coming up" else "Repeating Survival", 15)
        UI.command("Done", Survival.done, { primary = true })
        App.after("survival-" .. game.id, 2500, advance)
        return
    end
    if game.lastInGame then
        UI.copy("Play again?", 18, "ink")
        UI.command("Play again", again, { primary = true })
    end
    if game.remaining > 0 then
        UI.command("Next position", Survival.next, { primary = not game.lastInGame })
    else
        UI.command(if game.source then "Return to library" else "Home", App.back)
    end
end

local function controls(game: Survival.Session)
    if not game.grading and game.phase ~= "opponent" then
        if game.recall == "added" then
            UI.copy("Added to Recall", 15, "green")
        else
            UI.link("Add shown position to Recall", function()
                Recall.position("survival")
            end)
        end
    end
    if not game.grading and game.phase == "player" then
        UI.link("From library", Navigation.browse)
        if not game.objective and game.id ~= "-1" then
            UI.link("Survival queue", Survival.queue)
        end
    end
    if game.retry then
        UI.command(if game.grading then "Retry analysis" else "Retry reply", Survival.retry, { primary = true })
    elseif game.phase == "review" then
        UI.command("Analyze blunder", Study.inspect)
        UI.command("Restart", Survival.restart, { primary = true })
    elseif game.phase == "complete" and game.remaining >= 0 then
        completed(game)
    end
    if (game.loop or game.objective) and game.phase ~= "complete" and not game.grading then
        UI.command("Done", Survival.done)
    end
    if game.promoting then
        UI.promote(Survival.promote)
    end
end

return function()
    local game = Survival.session()
    local source = game.source
    App.onBack(function()
        if source then
            Library.open(source)
        else
            App.refresh()
        end
    end)
    UI.row(function()
        UI.icon("arrow_back", "ink", "Back", App.back)
        UI.text(game.opponent, { weight = 1, size = 18, bold = true })
        UI.text(if game.objective then `{game.streak} moves` else `{game.streak} / {game.target}`, { color = "green", size = 18, bold = true })
    end, { inset = 12 })
    if game.objective then UI.copy(objectives[game.objective], 16, "ink") end
    UI.text(status(game), { inset = 16, live = true, color = "muted", align = "center" })
    UI.board(Board.interactive("survival", game.position, Survival.tap, {
        movable = if game.white then "white" else "black",
    }))
    feedback(game)
    if App.desktop then
        details(game)
    end
    UI.space()
    controls(game)
end
