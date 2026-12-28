--!strict
local UI = require("@minnow/ui")
local App = require("@minnow/app")
local Play = require("@minnow/play")

local function mode(piece: string, name: string, detail: string, choose: () -> ())
    UI.space(22)
    UI.menu(name, choose, { piece = piece, detail = detail })
end

return function()
    UI.bar("Play modes", App.back, function()
        UI.link("Settings", function()
            App.go("modeSettings")
        end)
        UI.link("Bots", function()
            Play.setup("Standard", "Standard", App.initialFen, "white", true)
            App.go("bots")
        end, not App.status().busy)
    end)
    if App.status().busy then
        return
    end
    if Play.paused() then
        UI.command("Resume game", Play.resume, { primary = true })
    end
    mode("K", "Standard", "From the starting position", function()
        Play.setup("Standard", "Standard", App.initialFen, "white", true)
    end)
    mode("N", "Fischer Random", "A new Chess960 starting position", function()
        Play.setup("Fischer Random", "Fischer Random", Play.shuffle(), "white", true)
    end)
    mode("B", "Openings", "Choose a variation and side", function()
        App.prepare(function()
            App.go("openings")
        end, "library")
    end)
    mode("R", "Custom Positions", "From your library or board editor", function()
        App.prepare(function()
            App.go("custom")
        end, "library")
    end)
    mode("P", "Reduced Material", "Practise a combination of pieces", function()
        App.go("material")
    end)
    UI.space()
    UI.copy("Your rating belongs to the skill you play.", 15)
    UI.space(16)
end
