--!strict
local App = require("@minnow/app")
local UI = require("@minnow/ui")
local Survival = require("@minnow/survival")
local Config = require("./config")
local openings = require("./openings")
local Setup = require("./setup")
local Storage = require("@minnow/storage")
local Browser = require("../library/browser")
local Navigation = require("../navigation")

return function()
    local menu = Survival.menu()
    local draft = Setup.preference()
    local panel = App.remember("practiceSource", function() return { mode = "", explicit = false } end)
    local pending = Config.pending()
    if pending.edit then
        panel.mode, pending.edit = pending.phase, false
    elseif panel.mode == "" then
        pending.phase, pending.values = "", nil
    end
    if panel.mode == "OPENING" then
        openings({
            title = "Opening", early = true, action = "Practice this opening",
            close = function() panel.mode = "" end,
            header = function() Setup.color(draft.color, function(value) draft.color = value end) end,
            select = function(line)
                panel.mode = ""
                if line then Survival.opening(line.moves, draft.color) else Survival.startPhase("OPENING", draft.color) end
            end,
        })
        return
    end
    if panel.mode ~= "" then
        Config.view(panel.mode, function() panel.mode = "" end, nil, nil)
        return
    end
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
    Setup.color(draft.color, function(value) draft.color, panel.explicit = value, true end)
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
            UI.menu(name, function()
                if key == "OPENING" and not panel.explicit then draft.color = Storage.load("openingColor", "RANDOM") end
                draft.explicit = panel.explicit
                panel.mode = key
            end, { detail = objective })
        end
    end
    phase("Opening", "Develop from the starting board and reach the middlegame.")
    phase("Middlegame", "Survive the complications and reach the endgame.")
    phase("Endgame", "Convert the position into a win or hold a draw.")
end
