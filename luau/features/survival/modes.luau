--!strict
local App = require("@minnow/app")
local UI = require("@minnow/ui")
local Survival = require("@minnow/survival")
local Setup = require("./setup")
local Browser = require("../library/browser")
local Navigation = require("../navigation")

return function()
    local menu = Survival.menu()
    local draft = Setup.preference()
    local function browse(tab: string)
        draft.explicit = true
        local browser = Browser.get()
        browser.folder = ""
        browser.trash = false
        browser.tab = tab
        Browser.clear(browser)
        Navigation.browse()
    end
    UI.bar("Survival", App.back, function()
        UI.link("Queue", Survival.queue)
    end)
    if menu.pending > 0 then
        UI.command(`Resume queue ({menu.pending})`, Survival.start, { primary = true })
    end
    Setup.color(draft.color, function(value) draft.color = value end)
    UI.section("Library")
    UI.menu("From a game", function() browse("Games") end, { detail = "Train the moves you selected in Settings." })
    UI.menu("From a position", function() browse("Positions") end, { detail = "Start from a saved board." })
    UI.link("Import PGN", function() App.pickFile(Survival.import) end)
    UI.section("Phase practice")
    local function phase(name: string, objective: string)
        local key = string.upper(name)
        if table.find(menu.saved, key) then
            UI.menu("Resume " .. string.lower(name), function() Survival.resumePhase(key) end, { detail = objective })
            UI.link("End saved " .. string.lower(name) .. " attempt", function() Survival.discard(key) end)
        else
            UI.menu(name, function() Survival.startPhase(key, draft.color) end, { detail = objective })
        end
    end
    phase("Opening", "Develop from the starting board and reach the middlegame.")
    phase("Middlegame", "Survive the complications and reach the endgame.")
    phase("Endgame", "Convert the position into a win or hold a draw.")
end
