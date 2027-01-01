--!strict
local UI = require("@minnow/ui")
local App = require("@minnow/app")
local Identities = require("../library/identities")
local Survival = require("@minnow/survival")

local function choose()
    local players = Survival.players()
    UI.heading("Import PGN")
    UI.title("Which player are you?")
    local side, remember, manual = Identities.choose(players.raw, players.identified)
    UI.command("Start Survival", function()
        remember()
        Survival.analyze(side == 1, manual)
    end, { primary = true, enabled = side == 1 or side == 2 })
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
