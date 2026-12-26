--!strict
local UI = require("@minnow/ui")
local App = require("@minnow/app")
local Study = require("@minnow/study")
local Bots = require("@minnow/bots")

type Change = (Study.Role) -> ()

local function depth(role: Study.Role, title: string, change: Change)
    if role.depth <= 0 then
        if role.details then
            UI.copy(role.details, 15)
        end
        return
    end
    local slider = App.remember(title, function()
        return { visible = false }
    end)
    if title == "Depth" then
        UI.menu("Search limit", nil, { value = title })
    end
    UI.menu(title, function()
        slider.visible = not slider.visible
    end, { value = tostring(role.depth) })
    if slider.visible then
        UI.slider(role.depth, 20, function(value)
            change(Study.stockfish(value))
        end, 1, 18)
    end
end

local function edit(name: string, initial: Study.Role, bottom: boolean, close: () -> (), save: Change)
    local analyst = name == "Analyst"
    local draft = App.remember("role", function()
        return { current = initial, saved = false }
    end)
    local function change(role: Study.Role)
        draft.current = role
    end
    App.onBack(close)
    UI.bar(if analyst then name else `{name} replies`, close)
    UI.section(if analyst then "Engine" elseif (name == "White") == bottom then "Your side" else "Opponent")
    UI.column(function()
        for _, role in Study.roles(analyst, draft.current.depth) do
            UI.menu(role.name, function()
                change(role)
            end, { value = if draft.current.id == role.id then "Selected" else "" })
        end
        UI.menu("Saved bot", function()
            draft.saved = not draft.saved
        end)
        if draft.saved then
            local bots = Bots.saved(false)
            if #bots == 0 then
                UI.copy("Save a bot in Play modes first.", 15)
            end
            for _, bot in bots do
                UI.menu(bot.name, function()
                    change(Study.profile(bot.id))
                end, { detail = bot.details })
            end
        end
        depth(draft.current, "Depth", change)
    end)
    if not analyst then
        UI.notice(if draft.current.manual then "Play both sides yourself."
            else `{draft.current.name} will move when it is {name}’s turn. Choose Manual to stop replies.`)
    end
    UI.space()
    UI.command(if analyst then "Use engine" else "Apply to current line", function()
        save(draft.current)
    end, { primary = true })
end

return { depth = depth, edit = edit }
