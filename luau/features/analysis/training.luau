--!strict
local App = require("@minnow/app")
local Board = require("@minnow/board")
local Study = require("@minnow/study")
local UI = require("@minnow/ui")

local circle: Board.Brush = { color = 0xff1561ac, width = 0.065 }
local focus: Board.Brush = { color = 0xff00614b }
local tint: Board.Brush = { color = 0xffffb441, opacity = 0.55 }

return function(state: Study.State, close: () -> ())
    local fen = Study.fen()
    local view = App.remember("map", function()
        return { fen = fen, selected = -1, drawing = false, marks = {} :: {Board.Mark} }
    end)
    if view.fen ~= fen then
        view.fen, view.selected, view.marks = fen, -1, {}
    end
    local position = Board.inspect(fen)
    local under: {Board.Mark} = {}
    local over: {Board.Mark} = {}
    local destinations: {[number]: boolean} = {}
    local count = 0
    for _, move in position.moves do
        if (view.selected < 0 or move.from == view.selected) and not destinations[move.to] then
            destinations[move.to] = true
            count += 1
            under[#under + 1] = { kind = "square", from = move.to, brush = tint }
            local empty = position.pieces:sub(move.to + 1, move.to + 1) == "."
            over[#over + 1] = { kind = if empty then "dot" else "ring", from = move.to, brush = focus }
        end
    end
    local function draw(input: Board.Input)
        for i, mark in view.marks do
            if mark.from == input.from and mark.to == input.to then
                table.remove(view.marks, i)
                return
            end
        end
        view.marks[#view.marks + 1] = {
            kind = if input.from == input.to then "ring" else "arrow",
            from = input.from, to = input.to, brush = if input.from == input.to then circle else nil,
        }
    end
    UI.bar("Move map", close, function()
        UI.link("Done", close)
    end)
    UI.board(Board.new("map", {
        pieces = position.pieces, bottom = state.position.bottom,
        selected = view.selected, check = position.check,
    }, {
        theme = { coordinates = "edges" },
        layers = {
            { plane = "under", marks = under },
            { plane = "over", marks = over },
            { plane = "over", marks = view.marks },
        },
        draw = view.drawing, snap = true, onDraw = draw,
        onTap = function(square)
            view.selected = if view.selected == square then -1 else square
        end,
    }))
    local subject = if view.selected < 0 then "All pieces" else Board.name(view.selected)
    UI.copy(`{subject} - {count} destination{if count == 1 then "" else "s"}`, 18)
    UI.pair(if view.drawing then "Select" else "Draw", function()
        view.drawing = not view.drawing
    end, "Clear", function()
        view.selected, view.marks = -1, {}
    end)
    UI.notice(if view.drawing then "Drag to draw an arrow. Tap to circle. Repeat to erase."
        else "Tap a piece to isolate its moves. Tap again to show all destinations.")
end
