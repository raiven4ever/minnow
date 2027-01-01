--!strict
local UI = require("@minnow/ui")
local Study = require("@minnow/study")
local Board = require("@minnow/board")
local App = require("@minnow/app")

local review = {}
local labels = { "Brilliant", "Great", "Tricky", "Best", "Excellent", "Good", "Book", "Forced",
    "Inaccuracy", "Mistake", "Miss", "Blunder" }
local symbols: {[string]: string} = { Brilliant = "!!", Great = "!", Tricky = "!?", Inaccuracy = "?!", Mistake = "?", Blunder = "??" }
local glyphs = { "!", "?", "!!", "??", "!?", "?!" }

export type View = { node: number, mode: string, playback: string, ply: number, feedback: string, autoplay: boolean }

function review.select(view: View, id: number)
    view.mode, view.playback, view.feedback, view.ply = "moves", "", "", 0
    view.autoplay = false
    Study.jump(id)
end

function review.chart(t: Study.Timeline, select: (number) -> (), strip: boolean, graph: boolean)
    local points: {UI.Point} = {}
    for _, row in t.rows do
        local suffix = glyphs[row.glyph] or symbols[row.label] or ""
        local marker = if row.fork then "⑂ " else ""
        points[#points + 1] = {
            text = marker .. row.text .. suffix .. (if row.noted then " •" else ""),
            value = row.value, mark = row.critical,
            color = if row.label == "Mistake" or row.label == "Blunder" or row.label == "Miss" then "error"
                elseif row.label == "Inaccuracy" then "muted" elseif row.critical then "green" else "ink",
        }
    end
    UI.timeline(points, t.index, function(i) select(t.rows[i].id) end, graph, strip, "Evaluation by move")
end

function review.overview(t: Study.Timeline, view: View)
    local summary = Study.summary()
    local function select(id: number)
        review.select(view, id)
    end
    local white, black = summary.white, summary.black
    local done, total = white.done + black.done, #t.rows
    UI.section("Accuracy")
    UI.row(function()
        UI.text(if summary.whiteName == "" then "White" else summary.whiteName,
            { size = 14, bold = true, weight = 1, align = "center", lineHeight = 17 })
        UI.text(if summary.blackName == "" then "Black" else summary.blackName,
            { size = 14, bold = true, weight = 1, align = "center", lineHeight = 17 })
    end, { inset = 14, spacing = 12 })
    UI.row(function()
        UI.text(white.accuracy, { size = 26, weight = 1, bold = true, color = "green", align = "center" })
        UI.text(black.accuracy, { size = 26, weight = 1, bold = true, color = "green", align = "center" })
    end, { inset = 14, spacing = 12 })
    review.chart(t, select, false, true)
    if t.running then
        UI.progress(done / math.max(1, total), 20, "green")
        UI.link(`Stop review · {done} / {total}`, Study.stopReview)
    elseif done < total then
        UI.command("Continue review", Study.review, { primary = true })
    end
    local critical: {Study.Row} = {}
    for _, row in t.rows do
        if row.critical then table.insert(critical, row) end
    end
    if App.desktop and done > 0 then
        UI.command("Start review", function() select(t.rows[1].id) end, { primary = true })
    end
    if #critical > 0 then
        UI.section("Critical moments")
        local points: {UI.Point} = {}
        for _, row in critical do table.insert(points, { text = row.text .. " · " .. row.label }) end
        UI.timeline(points, 0, function(i) select(critical[i].id) end, false, true, "Critical moves")
    end
    UI.section("Move quality")
    for _, label in labels do
        local a, b = white.counts[label] or 0, black.counts[label] or 0
        if a + b > 0 then
            UI.row(function()
                UI.text(tostring(a), { weight = 1, bold = true, align = "center" })
                UI.link(label .. (symbols[label] or ""), function()
                    for _, row in t.rows do if row.label == label then
                            select(row.id)
                            break
                        end end
                end)
                UI.text(tostring(b), { weight = 1, bold = true, align = "center" })
            end)
        end
    end
    UI.copy("Minnow estimates · Forced moves excluded from accuracy", 13)
end

local function arrow(move: Board.Path, color: number): Board.Mark
    return { kind = "arrow", from = move.from, to = move.to, brush = { color = color, opacity = 0.78 } }
end

local function retry(view: View, report: Study.Report, before: Board.Analysis, bottom: boolean): Board.Spec
    local selected = App.remember("retry", function()
        return { square = -1, promote = "", node = view.node }
    end)
    if selected.node ~= view.node then
        selected.node, selected.square, selected.promote = view.node, -1, ""
    end
    local function compare(uci: string)
        if report.best[1].uci == uci then
            view.feedback = "You found the engine move."
            view.playback, view.ply = "best", 1
        else
            view.feedback = "Try another move or compare the engine line."
        end
    end
    if selected.promote ~= "" then
        UI.promote(function(index)
            if index >= 0 then compare(selected.promote .. string.sub("qrbn", index + 1, index + 1)) end
            selected.promote = ""
        end)
    end
    local function tryMove(input: Board.Input)
        for _, move in before.moves do
            if move.from == input.from and move.to == input.to and move.uci then
                selected.square = -1
                if #move.uci == 5 then selected.promote = string.sub(move.uci, 1, 4) else compare(move.uci) end
                return
            end
        end
    end
    local targets = {}
    for _, move in before.moves do
        if move.from == selected.square then table.insert(targets, move.to) end
    end
    return Board.new("study-retry", { pieces = before.pieces, bottom = bottom, selected = selected.square, targets = targets }, {
        onMove = tryMove, movable = if before.white then "white" else "black",
        onTap = function(square)
            if table.find(targets, square) then
                tryMove({ from = selected.square, to = square, piece = "", captured = "", holdMs = 0,
                    control = false, shift = false, secondary = false })
                selected.square = -1
            else
                selected.square = square
            end
        end,
    })
end

function review.board(state: Study.State, t: Study.Timeline, view: View): Board.Spec
    local report = t.report
    local marks: {Board.Mark} = {}
    local layers: {Board.Layer} = { { plane = "over", marks = marks } }
    if report and view.playback ~= "" then
        local board = Board.inspect(report.fen)
        if view.playback == "retry" then return retry(view, report, board, state.bottom) end
        local moves = if view.playback == "best" then report.best else report.played
        for i = 1, math.min(view.ply, #moves) do
            local nextBoard = Board.play(board.fen, moves[i].uci or "")
            if nextBoard then board = nextBoard end
        end
        if moves[view.ply + 1] then table.insert(marks, arrow(moves[view.ply + 1], 0xff308849)) end
        return Board.new("study-line", { pieces = board.pieces, bottom = state.bottom, last = board.last }, { layers = layers })
    end
    if view.mode == "analysis" and t.threat ~= "" then
        if t.threatMove then table.insert(marks, arrow(t.threatMove, 0xffc8322f)) end
    elseif report and (view.mode ~= "analysis" or t.engine) and state.position.selected == -1 then
        local move = report.played[1]
        marks[#marks + 1] = { kind = "ring", from = move.to, brush = { color = if report.error then 0xffc8322f else 0xff318049 } }
        for _, target in report.targets do marks[#marks + 1] = { kind = "ring", from = target } end
        if report.played[2] then table.insert(marks, arrow(report.played[2], 0xffc4771c)) end
    elseif t.lines[1] and state.position.selected == -1 then
        table.insert(marks, arrow(t.lines[1].move, 0xff308849))
    end
    local colors: {[string]: number} = { Y = 0xffe0a624, R = 0xffc8322f, B = 0xff3972ca, G = 0xff318049 }
    for _, mark in t.marks do
        local drawing: Board.Mark = {
            kind = if mark.from == mark.to then "ring" else "arrow", from = mark.from, to = mark.to,
            brush = { color = colors[mark.color], opacity = 0.72 },
        }
        table.insert(marks, drawing)
    end
    local function draw(input: Board.Input)
        Study.draw(input.from, input.to, if input.control then (if input.shift then "G" else "B") elseif input.shift then "R" else "Y")
    end
    local pos = table.clone(state.position)
    pos.opening = nil
    if view.mode ~= "analysis" then
        return Board.new("study-review", pos, { layers = layers, onDraw = draw })
    end
    return Board.interactive("study", pos, Study.tap, {
        movable = if state.white then "white" else "black", layers = layers, onDraw = draw,
    })
end

function review.coach(t: Study.Timeline, view: View)
    local report = t.report
    if not report then return end
    UI.column(function()
        UI.row(function()
            UI.text(t.rows[t.index].text .. "  " .. report.glyph .. " " .. report.label,
                { weight = 1, bold = true, color = if report.error then "error" else "green", size = 17 })
            UI.text(report.score, { bold = true, size = 16 })
        end)
        UI.text(report.text, { size = 15, lineHeight = 20, live = true })
        if view.feedback ~= "" then UI.text(view.feedback, { color = "green", bold = true }) end
    end, 3, 18, { fill = true })
    if view.playback == "" then
        UI.steps({ "Best", "Retry", "Line" }, { true, true, true }, function(i)
            view.playback = ({ "best", "retry", "played" })[i]
            view.ply, view.autoplay = 0, false
        end)
    elseif view.playback == "retry" then
        UI.pair("Best line", function() view.playback = "best" end, "Done", function()
            view.playback, view.feedback = "", ""
        end)
    else
        local moves = if view.playback == "best" then report.best else report.played
        App.shortcut("left", function() view.ply = math.max(0, view.ply - 1) end)
        App.shortcut("right", function() view.ply = math.min(#moves, view.ply + 1) end)
        UI.steps({ "Prev", `{view.ply}/{#moves}`, "Next", "Done" }, { view.ply > 0, false, view.ply < #moves, true }, function(i)
            if i == 4 then view.playback, view.feedback = "", ""
            elseif i == 1 then view.ply -= 1
            elseif i == 3 then view.ply += 1 end
        end)
    end
end

return review
