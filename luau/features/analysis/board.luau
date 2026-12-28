--!strict
local Board = require("@minnow/board")
local App = require("@minnow/app")
local UI = require("@minnow/ui")
local Study = require("@minnow/study")
local position = require("./position")
local training = require("./training")
local settings = require("./settings")

local function navigation(state: Study.State)
    local actions = { Study.first, Study.previous, Study.next, Study.last }
    local prev, more = state.previous, state.next
    UI.move(if state.notation == "" then "Starting position" else state.notation)
    UI.steps({ "First", "Prev", "Next", "Last" }, { prev, prev, more, more }, function(index)
        actions[index]()
    end)
    if state.error ~= "" then
        UI.menu("Retry", Study.retry, { detail = state.error })
    end
end

local function controls(state: Study.State, open: (string) -> ())
    local manual = state.options.white.manual and state.options.black.manual
    if not manual then
        UI.menu(if state.white then "White to move" else "Black to move", Study.stopReplies, {
            value = "Stop replies",
        })
    elseif state.returnLabel ~= "" then
        UI.menu("Alternative line", Study.restore, { value = state.returnLabel })
    else
        position.turn(state.white)
    end
    local function tools()
        open("tools")
    end
    if manual then
        UI.pair("Replies off", function()
            open("replies")
        end, "Tools", tools)
    else
        UI.pair("Save to Recall", position.add, "Tools", tools)
    end
    if state.survival then
        UI.copy("Back returns to Survival", 14)
    end
    if state.promoting then
        UI.promote(Study.promote)
    end
end

return function()
    local state = Study.state()
    local panel = App.remember("panel", function()
        return { name = "" }
    end)
    local function open(name: string)
        panel.name = name
    end
    local function close()
        open("")
    end
    if state.blocked then
        position.blocked(state, close)
        return
    end
    if panel.name ~= "" then
        App.onBack(close)
        if panel.name == "map" then
            training(state, close)
            return
        end
        if App.desktop then
            UI.board(Board.interactive("study", state.position, Study.tap, {
            movable = if state.white then "white" else "black",
        }))
        end
        if panel.name == "tools" then
            position.tools(state, close, function()
                open("map")
            end)
        else
            settings(state, panel.name == "replies", close)
        end
        return
    end
    UI.bar("Analysis", App.back, function()
        UI.link("Settings", function()
            open("settings")
        end)
    end)
    UI.row(function()
        UI.text(state.options.analyst.name, { color = "green", bold = true, size = 15 })
        UI.text(state.evaluation, { bold = true, size = 15, align = "end", lineHeight = 20, weight = 1 })
    end, { inset = 20, spacing = 12 })
    UI.board(Board.interactive("study", state.position, Study.tap, {
            movable = if state.white then "white" else "black",
        }))
    navigation(state)
    controls(state, open)
end
