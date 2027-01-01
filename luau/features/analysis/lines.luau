--!strict
local UI = require("@minnow/ui")
local Study = require("@minnow/study")
local App = require("@minnow/app")

local lines = {}

function lines.forks(t: Study.Timeline)
    if #t.branches < 2 then return end
    local points: {UI.Point} = {}
    local active = 0
    for i, branch in t.branches do
        table.insert(points, { text = branch.text })
        if t.rows[t.index + 1] and branch.id == t.rows[t.index + 1].id then active = i end
    end
    UI.section("Continuations")
    UI.timeline(points, active, function(i) Study.jump(t.branches[i].id) end, false, true, "Choose variation")
end

function lines.tree(t: Study.Timeline)
    for _, branch in Study.tree() do
        local first = branch.moves[1]
        local points: {UI.Point} = {}
        local active = 0
        for i, entry in branch.moves do
            table.insert(points, { text = entry.text .. (if entry.comment == "" then "" else " •") })
            if t.id == entry.id then active = i end
        end
        if branch.depth == 0 then
            UI.section("Main line")
        else
            local label = string.rep("  ", math.min(5, branch.depth - 1)) .. "↳ " .. first.text
            UI.section(label, function()
                UI.link(if branch.collapsed then "Expand" else "Collapse", function() Study.collapse(first.id) end)
            end)
        end
        if not branch.collapsed then
            UI.timeline(points, active, function(i) Study.jump(branch.moves[i].id) end, false, true, "Variation")
        end
    end
end

function lines.book()
    local state = App.remember("openingBook", function() return { visible = false } end)
    UI.link(if state.visible then "Close openings" else "Explore openings", function()
        state.visible = not state.visible
    end)
    if not state.visible then return end
    local options = Study.book()
    if #options == 0 then UI.copy("No named continuation in the opening book.", 14) end
    for _, choice in options do
        UI.menu(choice.san, function() Study.bookMove(choice.uci) end, { detail = choice.name })
    end
end

function lines.engine(t: Study.Timeline)
    for i, line in t.lines do
        UI.row(function()
            UI.text(line.score, { bold = true, size = 15, color = "green" })
            UI.text(line.text, { size = 14, weight = 1, lineHeight = 18 })
            UI.link("Add", function() Study.addLine(i) end)
        end, { spacing = 8, inset = 16 })
    end
end

function lines.tools(t: Study.Timeline)
    UI.section("Engine")
    UI.switch("Show evaluation", t.engine, Study.engine)
    UI.dropdown("Principal variations", tostring(t.count), { "1", "2", "3", "4", "5" }, function(value)
        Study.lineCount(tonumber(value) or 2)
    end)
    UI.section("Variations")
    UI.pair("Previous fork", function() Study.branch(false) end, "Next fork", function() Study.branch(true) end)
    UI.menu("Main line", Study.main)
    if t.index > 0 then
        UI.pair("Promote", function() Study.promoteLine(false) end, "Make main line", function() Study.promoteLine(true) end)
        UI.menu("Delete from here", function()
            UI.confirm("Delete variation?", "Remove this move and its replies from Analysis. The saved game stays intact.",
                Study.deleteLine, "Delete", true)
        end)
    end
    UI.section("Share")
    UI.pair("Copy FEN", function() App.share({ Study.fen() }) end, "Current line", function()
        App.share({ Study.pgn(false) })
    end)
    UI.export(Study.pgn(true))
end

function lines.notes(t: Study.Timeline)
    UI.menu(if t.comment == "" then "Add comment" else "Edit comment", function()
        UI.prompt("Comment", t.comment, Study.comment, { label = "Position notes", lines = 4, confirm = "Save" })
    end)
    if t.index > 0 then
        local glyphs = { "None", "!", "?", "!!", "??", "!?", "?!" }
        UI.dropdown("Annotation", glyphs[t.rows[t.index].glyph + 1] or "None", glyphs, function(value)
            Study.glyph((table.find(glyphs, value) or 1) - 1)
        end)
    end
end

return lines
