--!strict
local Board = require("@minnow/board")
local App = require("@minnow/app")
local UI = require("@minnow/ui")
local Study = require("@minnow/study")
local position = require("./position")
local settings = require("./settings")

local review = require("./review")
local lines = require("./lines")

local function navigation(state: Study.State, t: Study.Timeline, view: review.View)
    local prev, more = state.previous, state.next
    local function go(index: number)
        view.playback, view.feedback = "", ""
        if index == 3 then
            view.autoplay = not view.autoplay
        else
            view.autoplay = false
            local action = ({ Study.first, Study.previous, Study.next, Study.last })[if index > 3 then index - 1 else index]
            action()
        end
    end
    UI.steps({ "First", "Prev", if view.autoplay then "Pause" else "Play", "Next", "Last" },
        { prev, prev, more or view.autoplay, more, more }, go)
    if view.autoplay then
        if more then App.after("study" .. tostring(t.id), 1200, Study.next) else view.autoplay = false end
    end
    if state.error ~= "" then UI.menu("Retry", Study.retry, { detail = state.error }) end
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
    local t = Study.timeline()
    local view = App.remember("studyReview", function(): review.View
        return { node = t.id, mode = if Study.origin() == "match" then "overview" else "analysis", playback = "", feedback = "", ply = 0, autoplay = false }
    end)
    if view.node ~= t.id then
        view.node, view.playback, view.feedback, view.ply = t.id, "", "", 0
    end
    local panel = App.remember("panel", function()
        return { name = "" }
    end)
    local function open(name: string)
        view.autoplay = false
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
        if App.desktop then
            UI.board(Board.interactive("study", state.position, Study.tap, {
                movable = if state.white then "white" else "black",
            }))
        end
        if panel.name == "tools" then
            position.tools(state, close)
            lines.tools(t)
        else
            settings(state, panel.name == "replies", close)
        end
        return
    end
    local function leave()
        view.playback, view.feedback, view.mode, view.autoplay = "", "", "analysis", false
        if t.running then Study.stopReview() end
    end
    local function overview()
        view.mode, view.playback, view.autoplay = "overview", "", false
        local summary = Study.summary()
        if not t.running and summary.white.done + summary.black.done < #t.rows then Study.review() end
    end
    local analysis = view.mode == "analysis"
    if not analysis then App.onBack(leave) end
    UI.bar(if analysis then "Analysis" else "Game Review", if analysis then App.back else leave, function()
        if analysis then
            if #t.rows > 0 then UI.link("Review", overview) end
            UI.link("Settings", function() open("settings") end)
        else
            if view.mode == "moves" then UI.link("Highlights", overview) end
            if view.mode == "overview" then
                if not App.desktop and t.rows[1] and t.rows[1].label ~= "" then
                    UI.link("Start review", function() review.select(view, t.rows[1].id) end)
                else
                    UI.link("Analysis", leave)
                end
            end
        end
    end)
    UI.board(review.board(state, t, view), if analysis then 255 else 326, view.mode)
    if view.mode == "overview" then
        if state.error ~= "" then UI.notice(state.error, "Review stopped", true) end
        if not state.options.analyst.evaluator then UI.copy("Review uses the Stockfish evaluation profile.", 14) end
        review.overview(t, view)
        return
    end
    if analysis and t.threat ~= "" then
        UI.notice(t.threat, "Opponent’s best line after a pass")
        UI.link("Return to analysis", Study.threats)
    elseif t.report and (not analysis or t.engine) then
        review.coach(t, view)
    end
    if not App.desktop and view.playback == "" then navigation(state, t, view) end
    if t.running then UI.progress(t.progress / math.max(1, #t.rows), 16, "green") end
    if #t.rows > 0 then
        review.chart(t, function(id)
            view.playback, view.feedback, view.autoplay = "", "", false
            Study.jump(id)
        end, true, not analysis or (t.engine and t.rows[1].value ~= nil and t.rows[#t.rows].value ~= nil))
    end
    if App.desktop and view.playback == "" then navigation(state, t, view) end
    if t.comment ~= "" then UI.copy(t.comment, 15, "ink") end
    if t.warning ~= "" then UI.notice(t.warning) end
    if not analysis then
        if not t.report then UI.copy(if t.running then "Analyzing moves…" else "Select a reviewed move.", 15) end
        UI.link("Next key move", function()
            for i = t.index + 1, #t.rows do
                if t.rows[i].critical then
                    review.select(view, t.rows[i].id)
                    return
                end
            end
            overview()
        end)
        return
    end
    lines.forks(t)
    if #t.rows == 0 then
        UI.copy(if Study.fen() == App.initialFen then "Starting position" else "Custom position", 15, "ink")
    end
    if #t.rows > 0 then
        local tree = App.remember("moveTree", function() return { visible = false } end)
        UI.link(if tree.visible then "Hide variations" else "Move list", function() tree.visible = not tree.visible end)
        if tree.visible then lines.tree(t) end
    end
    if t.engine then
        local engine = if not state.options.analyst.evaluator and #t.lines > 0 then "Stockfish evaluation" else state.options.analyst.name
        UI.section(engine, function()
            if t.depth > 0 then UI.text("Depth " .. tostring(t.depth), { color = "muted", size = 13 }) end
        end)
        if #t.lines > 0 then lines.engine(t) else UI.copy(state.evaluation, 15, "ink") end
        if #t.lines > 0 and not state.options.analyst.evaluator and string.sub(state.evaluation, 1, 9) == "Suggested" then
            UI.copy(state.options.analyst.name .. " · " .. state.evaluation, 15, "ink")
        end
    end
    if state.position.opening and state.position.opening ~= "" then UI.copy(state.position.opening, 14) end
    controls(state, open)
    UI.pair("Flip board", Study.flip, if t.threat == "" then "Threats" else "Hide threats", function()
        view.playback, view.autoplay = "", false
        Study.threats()
    end)
    if not state.random then lines.book() end
    lines.notes(t)
end
