--!strict
local Board = require("@minnow/board")
local App = require("@minnow/app")
local UI = require("@minnow/ui")
local Recall = require("@minnow/recall")
local Study = require("@minnow/study")

local function feedback(view: Recall.Review)
    local result = if view.correct then "Correct" else "Again"
    local label = if view.quality == "" then result else result .. "  ·  " .. view.quality
    UI.title(`{label}  ·  {view.response}`)
    UI.copy(`Best move  ·  {view.best}`, 16, "ink")
    UI.copy(view.explanation, 15, "ink")
    if view.graded then
        UI.copy("Review recorded. Undo to restore the schedule.", 15)
        UI.space()
        UI.command("Next puzzle", Recall.next, { primary = true })
        UI.link("Analyze answer", Study.answer)
        if view.advance > 0 then
            App.after(view.card, view.advance * 1000, Recall.next)
        end
    elseif not App.status().busy and view.correct then
        UI.move("How quickly did you see it?")
        UI.space()
        local grades: {Recall.Grade} = { "Hard", "Good", "Easy" }
        UI.steps(grades, { true, true, true }, function(index)
            Recall.grade(grades[index])
        end)
    elseif not App.status().busy then
        UI.command("Record Again", function()
            Recall.grade("Again")
        end)
    end
end

return function()
    local view = Recall.review()
    UI.bar("Recall", App.back, function()
        if view.undo and (view.graded or view.response == "") then
            UI.link("Undo", Recall.undo, not App.status().busy)
        end
    end)
    local turn = if view.white then "White" else "Black"
    local seat = if view.bottom then "White" else "Black"
    local mate = view.correct and view.response:sub(-1) == "#"
    local label = if mate then "Checkmate" else `{turn} to move`
    UI.copy(`{label}  ·  {seat} at bottom`, 16)
    if view.timer then
        App.tick(1000)
        local elapsed = Recall.elapsed()
        UI.text(string.format("%02d:%02d", elapsed // 60, elapsed % 60))
    end
    UI.board(Board.interactive("review", view.position, Recall.tap, {
        movable = if view.white then "white" else "black",
    }))
    UI.space()
    if view.unavailable then
        UI.notice("Your schedule is unchanged.", "Engine unavailable", true)
        UI.command("Retry evaluation", Recall.retrySearch)
    elseif view.submitted then
        UI.copy("Checking your answer…")
    elseif view.response == "" then
        if view.pending then UI.copy("Evaluating…", 14) end
        UI.title("Find one move")
        UI.copy(`Play a {turn:lower()} piece.`, 15)
        UI.space()
        UI.command("Give up", Recall.giveUp)
    elseif view.best == "" then
        UI.notice(view.response, "Answer unavailable", true)
    else
        feedback(view)
    end
    if view.promoting then
        UI.promote(Recall.promote)
    end
end
