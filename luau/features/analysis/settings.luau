--!strict
local App = require("@minnow/app")
local UI = require("@minnow/ui")
local Study = require("@minnow/study")
local role = require("./role")

return function(state: Study.State, replies: boolean, close: () -> ())
    local opponent = not state.bottom
    local draft = App.remember("studySettings", function()
        return { options = state.options, editing = "" }
    end)
    local options = Study.resolve(draft.options)
    local player = if opponent then options.white else options.black
    local linked = if opponent then options.linkWhite else options.linkBlack
    if replies then
        role(if opponent then "White" else "Black", player, options, state.random, close, function(value)
            Study.configure(Study.change(options, opponent, value, false))
            close()
        end)
        return
    end

    local function analyst(value: Study.Role)
        draft.options = Study.changeAnalyst(options, value)
    end
    if draft.editing ~= "" then
        local function cancel()
            draft.editing = ""
        end
        local engine = draft.editing == "Analyst"
        local white = draft.editing == "White"
        local current = if engine then options.analyst elseif white then options.white else options.black
        role(draft.editing, current, options, state.random, cancel, function(value)
            if engine then
                analyst(value)
            else
                draft.options = Study.change(options, white, value, false)
            end
            cancel()
        end)
        return
    end
    UI.bar("Analysis settings", close, function()
        UI.link("Done", function()
            Study.configure(options)
            close()
        end)
    end)
    UI.section("Analyst")
    UI.column(function()
        UI.menu("Engine", function()
            draft.editing = "Analyst"
        end, { value = options.analyst.name })
        UI.copy(options.analyst.details or "", 15)
    end)
    UI.section("Players")
    UI.column(function()
        for _, white in { true, false } do
            local side = if white then "White" else "Black"
            UI.menu(side, function()
                draft.editing = side
            end, {
                detail = if white == opponent then "Opponent" else "Your side",
                value = if white then options.white.name else options.black.name,
            })
        end
    end)
    UI.section("Link analyst and opponent")
    UI.choices({ "Independent", "Linked" }, if linked then 2 else 1, function(index)
        draft.options = Study.change(options, opponent, player, index == 2)
    end)
    UI.copy("Link to use the analyst’s engine and settings for the opponent’s replies.", 15)
end
