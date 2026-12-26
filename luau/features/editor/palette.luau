--!strict
local UI = require("@minnow/ui")
local Editor = require("@minnow/editor")

local names: {[string]: string} = {
    K = "king",
    Q = "queen",
    R = "rook",
    B = "bishop",
    N = "knight",
    P = "pawn",
}

local function hint(piece: string): string
    local name = names[piece:upper()]
    if not name then
        return if piece == "." then "Tap a piece to remove it" else "Tap a piece to move it"
    end
    local color = if piece == piece:upper() then "White" else "Black"
    return `{color} {name} selected · Tap a square to place`
end

local function palette(tool: string)
    for _, pieces in { "KQRBNP", "kqrbnp" } do
        UI.row(function()
            for piece in pieces:gmatch(".") do
                UI.piece(piece, hint(piece), tool == piece, function()
                    Editor.tool(if tool == piece then "" else piece)
                end)
            end
        end, { inset = 24, spacing = 6 })
    end
    local toggle = if tool == "." then "Move" else "Remove"
    UI.steps({ toggle, "Flip", "Clear", "Reset" }, { true, true, true, true }, function(index)
        if index == 1 then
            Editor.tool(if tool == "." then "" else ".")
        elseif index == 2 then
            Editor.flip()
        elseif index == 3 then
            Editor.clear()
        else
            Editor.reset()
        end
    end)
end

return { hint = hint, show = palette }
