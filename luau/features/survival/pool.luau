--!strict
local App = require("@minnow/app")
local UI = require("@minnow/ui")
local Board = require("@minnow/board")
local Navigation = require("../navigation")
local Survival = require("@minnow/survival")

return function()
    local pool = Survival.collection()
    local title = if pool.name == "ENDGAME" then "Endgames" else "Middlegames"
    local function change(action: string, value: string?)
        Survival.pool(pool.name, action, value or "")
    end
    App.onBack(Navigation.browse)
    UI.bar(title, Navigation.browse, function()
        UI.link(if pool.locked then "Unlock" else "Relock", function()
            change(if pool.locked then "unlock" else "lock")
        end)
    end)
    UI.copy(if pool.locked then "Minnow manages these positions. Unlock to add or remove positions."
        else "Manual positions stay until you remove them.", 15)
    if not pool.locked then
        UI.command("Add position from FEN", function()
            UI.prompt("Add position", "", function(fen) change("add", fen) end,
                { label = "FEN", lines = 3, confirm = "Add position" })
        end)
    end
    if pool.message ~= "" then UI.copy(pool.message, 15, "ink") end
    UI.section(`{#pool.entries} positions`)
    if pool.generating then
        UI.spinner()
        UI.copy("Maia is playing for a new position. You can leave at any time.")
    elseif #pool.entries == 0 then
        UI.copy("Start phase practice to generate a position.")
        UI.command("Survival", Survival.open)
    end
    for _, entry in pool.entries do
        local origin = if entry.origin == "manual" then "Manual" elseif entry.origin == "player" then "From Survival" else "Maia self-play"
        local score = string.format("%+.2f", entry.score / 100)
        UI.menu(origin, nil, { board = Board.still(entry.fen), size = 90,
            detail = `White {score} · {entry.wins} successes · {entry.failures} misses` })
        if not pool.locked then
            UI.link("Remove position", function() change("remove", entry.key) end)
        end
    end
end
