--!strict
local UI = require("@minnow/ui")
local App = require("@minnow/app")
local Survival = require("@minnow/survival")

local function choose()
    local players = Survival.players()
    local choice = App.remember("player", function()
        return { save = players.saved == nil }
    end)
    UI.heading("Import PGN")
    UI.title("Which player are you?")
    if players.saved then
        UI.copy(`Neither player matches {players.saved}. Choose your side for this game.`)
        UI.checkbox("Remember this player instead", choice.save, function(save)
            choice.save = save
        end)
    else
        UI.copy("We’ll remember your choice for future imports.")
    end
    UI.space()
    UI.command(`White   ·   {players.white}`, function()
        Survival.analyze(true, choice.save)
    end)
    UI.command(`Black   ·   {players.black}`, function()
        Survival.analyze(false, choice.save)
    end)
    UI.space()
    UI.command("Cancel", App.refresh)
end

local function progress()
    local job = Survival.progress()
    UI.heading("Import PGN")
    UI.space()
    UI.title("Analyzing game")
    UI.copy("Stockfish is classifying your moves for Survival.")
    UI.copy(job.player, 14, "green")
    UI.title(if job.total == 0 then "…" else `{job.done} / {job.total}`)
    UI.progress(if job.total > 0 then job.done / job.total else nil, 20)
    UI.copy("Your moves analyzed", 14)
    UI.space()
    UI.copy("This runs on your device.", 14)
    UI.command("Cancel import", App.refresh)
end

return { choose = choose, progress = progress }
