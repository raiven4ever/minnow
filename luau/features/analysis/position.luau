--!strict
local Board = require("@minnow/board")
local Navigation = require("../navigation")
local App = require("@minnow/app")
local UI = require("@minnow/ui")
local Recall = require("@minnow/recall")
local Study = require("@minnow/study")
local Editor = require("@minnow/editor")

local function turn(white: boolean)
    local current = if white then 1 else 2
    UI.choices({ "White to move", "Black to move" }, current, function(index)
        if index ~= current then
            Study.switchTurn()
        end
    end)
end

local function add()
    Recall.position("study")
end

local function tools(state: Study.State, close: () -> ())
    UI.bar("Analysis tools", close, function()
        UI.link("Done", close)
    end)
    UI.section("Position")
    turn(state.white)
    UI.notice("The board stays in place. Changing turns clears en passant and starts a trial line.")
    UI.column(function()
        UI.menu("Restore original line", function()
            Study.restore()
            close()
        end)
        UI.menu("Set up position", function()
            local fen = Study.fen()
            App.prepare(function()
                Editor.fresh(fen)
            end)
        end)
        UI.menu("Add position to Recall", add)
    end)
    UI.section("Open")
    UI.column(function()
        UI.menu("Paste PGN or FEN", function()
            UI.prompt("Analyze a game or position", "", function(text)
                close()
                Study.paste(text)
            end, { label = "PGN or FEN", lines = 6, confirm = "Analyze" })
        end)
        UI.menu("Starting position", Study.start)
        UI.menu("From library", Navigation.browse, { detail = "Choose a game or position" })
    end)
end

local function blocked(state: Study.State, close: () -> ())
    local function retry()
        close()
        Study.retry()
    end
    App.onBack(retry)
    UI.bar("Change turn", retry)
    UI.board(Board.new("study", state.position))
    turn(state.white)
    local side = if state.white then "White" else "Black"
    local other = if state.white then "Black" else "White"
    UI.notice(`{side} is in check. The turn cannot pass to {other} until {side} gets out of check.`,
        "Turn unchanged", true)
    UI.space()
    UI.command("Return to analysis", retry, { primary = true })
end

return { turn = turn, add = add, tools = tools, blocked = blocked }
