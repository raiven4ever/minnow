--!strict
local UI = require("@minnow/ui")
local App = require("@minnow/app")
local Play = require("@minnow/play")

local function material()
    UI.bar("Reduced Material", App.back)
    UI.copy("Both sides always keep kings and pawns.", 15)
    UI.command("Play weakest combination", function()
        Play.material(nil)
    end, { primary = true })
    UI.section("Added pieces", function()
        UI.text("Minnow Elo  ", { color = "muted", bold = true, size = 14 })
    end)
    local rows = App.remember("ratings", Play.combinations)
    UI.list("combinations", function()
        for _, row in rows do
            UI.rate(row.label, tostring(math.round(row.rating)), row.fraction, function()
                Play.material(row.group)
            end)
        end
    end)
    UI.range("combinations", #rows)
end

local function weakest()
    local game = Play.option()
    UI.bar("Weakest combination", App.back)
    UI.preview(game.fen, 294)
    UI.title(game.title)
    UI.copy(`{math.round(game.rating)} Minnow Elo  ·  {game.pieces} pieces per side`, 15)
    UI.space()
    UI.notice(game.reason)
    UI.space()
    UI.menu("Opponent", function()
        App.go("bots")
    end, { value = "Automatic" })
    UI.command("Review game", function()
        App.go("match")
    end, { primary = true })
end

return { material = material, weakest = weakest }
