--!strict
local UI = require("@minnow/ui")
local App = require("@minnow/app")
local Survival = require("@minnow/survival")
local Play = require("@minnow/play")
local Navigation = require("../navigation")

return function()
    local entries = Survival.entries()
    local settings = Play.settings()
    UI.bar("Survival queue", App.back, function()
        UI.link("Library", Navigation.browse)
    end)
    local order = if settings.shuffle then "Shuffle" else "In order"
    UI.section(order .. (if settings.loop then " / Loop on" else " / Loop off"))
    local saved = Survival.savedPhases()
    for _, phase in saved do
        local name = string.lower(phase)
        UI.menu("Resume " .. name, function() Survival.resumePhase(phase) end)
        UI.link("End saved " .. name .. " attempt", function() Survival.discard(phase) end)
    end
    if #entries == 0 and #saved > 0 then return end
    if #entries == 0 then
        UI.copy("No positions queued. Open a game or position in Survival from your Library.", 16)
        UI.command("Open Library", Navigation.browse, { primary = true })
        return
    end
    local pending = 0
    for _, entry in entries do
        pending += entry.pending
    end
    if pending > 0 then
        UI.command(`Play queue ({pending})`, Survival.start, { primary = true })
    else
        UI.command("Repeat queue", function()
            Survival.replay(true)
        end, { primary = true })
    end
    UI.copy("Remove keeps the game and your progress in Library. Open it there to resume.", 15)
    for _, entry in entries do
        local side = if entry.white then "White" else "Black"
        local detail = if entry.pending == 0 then "Ready to repeat"
            elseif entry.pending == 1 then "1 position left" else `{entry.pending} positions left`
        local limit = if entry.target == "" then "Global" else `Target {entry.target}`
        UI.menu(entry.title, nil, { detail = `{side} · {detail} · {limit}` },
            { text = "Remove", description = "Remove from queue", action = function()
                Survival.remove(entry.id)
            end })
    end
end
