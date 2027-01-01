--!strict
local App = require("@minnow/app")
local Board = require("@minnow/board")
local Lines = require("@minnow/lines")
local UI = require("@minnow/ui")
local openings = require("./openings")

return function(phase: string, close: () -> (), accept: (string) -> ())
    local state = App.remember("startSelector", function()
        return { panel = "", text = "", error = "", line = "", index = 1,
            games = {} :: {string}, boards = {} :: {Lines.Board} }
    end)
    local function back()
        if state.panel == "moves" then
            state.panel = "PGN"
        elseif state.panel ~= "" then
            state.panel, state.error, state.text, state.line = "", "", "", ""
            state.games, state.boards = {}, {}
        else
            close()
        end
    end
    local function select(value: string)
        local checked = Lines.start(value, phase)
        if checked.line then accept(checked.line) else state.error = checked.error or "Invalid position" end
    end
    if state.panel == "opening" then
        openings({ title = "Choose an opening", early = false, close = back, action = "Use position",
            select = function(line) select(if line then Lines.opening(line.moves) else "") end })
        if state.error ~= "" then UI.copy(state.error, 15, "error") end
        return
    end
    App.onBack(back)
    UI.bar("Starting position", back)
    if state.panel == "" then
        UI.preview(Board.still(App.initialFen), 168)
        UI.command("Standard starting position", function() select("") end)
        UI.menu("Enter FEN", function() state.panel = "FEN" end)
        UI.menu("Import PGN", function() state.panel = "PGN" end)
        UI.menu("Choose an opening", function() state.panel = "opening" end)
        return
    end
    if state.panel == "moves" then
        local line: {string} = {}
        for index = 2, state.index do table.insert(line, state.boards[index].move) end
        state.line = state.boards[1].fen .. (if #line > 0 then "|" .. table.concat(line, " ") else "")
        UI.preview(Board.still(state.boards[state.index].fen), 240)
        UI.copy(string.format("Ply %d of %d", #line, #state.boards - 1))
        UI.pair("Previous", function() state.index = math.max(1, state.index - 1) end,
            "Next", function() state.index = math.min(#state.boards, state.index + 1) end)
        UI.pair("First", function() state.index = 1 end, "Last", function() state.index = #state.boards end)
        UI.copy(table.concat(line, " "), 14)
    else
        UI.field(state.panel, state.text, function(value)
            state.text, state.error, state.games = value, "", {}
        end, { fill = true, inset = 20, multiline = true, minLines = 3, maxLines = 6 })
        if state.panel == "PGN" then
            local function read(text: string, file: boolean)
                Lines.read(text, file, function(result)
                    state.games, state.error = result.names or {}, result.error or ""
                end)
            end
            UI.pair("Choose file", function()
                App.pickFile(function(path) read(path, true) end)
            end, "Read PGN", function() read(state.text, false) end)
            if state.error ~= "" then UI.copy(state.error, 15, "error") end
            for index, title in state.games do
                UI.menu(title, function()
                    Lines.game(index, function(result)
                        if result.boards then
                            state.boards, state.index, state.panel = result.boards, 1, "moves"
                        else
                            state.error = result.error or "Invalid game"
                        end
                    end)
                end)
            end
            return
        end
        state.line = state.text
        if state.text == "" then return end
    end
    local checked = Lines.start(state.line, phase)
    if checked.error then UI.copy(checked.error, 15, "error") end
    if checked.fen and state.panel == "FEN" then UI.preview(Board.still(checked.fen), 220) end
    if checked.name then UI.copy(checked.name, 14) end
    UI.command("Use position", function() select(state.line) end, { primary = true, enabled = checked.line ~= nil })
end
