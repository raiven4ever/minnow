--!strict
local UI = require("@minnow/ui")
local App = require("@minnow/app")
local Library = require("@minnow/library")
local Play = require("@minnow/play")

local colors = { "WHITE", "RANDOM", "BLACK" }
local setup = {}

function setup.preference()
    return App.persist("trainingColor", function()
        return { color = "RANDOM", explicit = false }
    end)
end

function setup.color(value: string, change: (string) -> ())
    UI.section("Play as")
    UI.choices({ "White", "Random", "Black" }, table.find(colors, value) or 2, function(i)
        change(colors[i])
    end)
end

function setup.item(item: Library.Item, close: () -> ())
    local draft = App.remember("survivalSetup/" .. item.id, function()
        local saved = Library.setup(item.id)
        local preference = setup.preference()
        local color = if preference.explicit then preference.color else saved.color or (if item.side ~= "" then item.side else "RANDOM")
        preference.explicit = false
        return { saved = saved, color = color }
    end)
    App.onBack(close)
    UI.bar("Survival setup", close)
    UI.title(item.title)
    setup.color(draft.color, function(color)
        draft.color = color
    end)
    local side = if draft.color == "RANDOM" then draft.saved.resume or draft.saved.assigned or "RANDOM" else draft.color
    local key = if item.game then side else "position"
    local text = draft.saved[key] or ""
    local custom = draft.saved["mode" .. key] == "custom" or text ~= ""
    UI.section("Streak target")
    UI.choices({ "Global", "Custom" }, if custom then 2 else 1, function(index)
        draft.saved["mode" .. key] = if index == 2 then "custom" else "global"
        draft.saved[key] = if index == 2 then "7" else ""
    end)
    local valid = not custom or Play.validTarget(text)
    if custom then
        UI.field("Correct moves in a row", text, function(value)
            draft.saved[key] = value
            draft.saved["mode" .. key] = "custom"
        end, { inset = 20, fill = true, error = not valid })
        if not valid then UI.copy("Enter a whole number of at least 1.", 15) end
    else
        UI.copy("Use your Adaptive or Frozen target from Settings.", 15)
    end
    UI.command("Start Survival", function()
        Library.survive(item.id, draft.color, text)
    end, { primary = true, enabled = valid })
end

return setup
