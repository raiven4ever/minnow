--!strict
local Board = require("@minnow/board")
local Navigation = require("../navigation")
local App = require("@minnow/app")
local UI = require("@minnow/ui")
local Recall = require("@minnow/recall")
local manage = require("./manage")
local settings = require("./settings/view")

local function metric(label: string, value: number)
    UI.column(function()
        UI.text(tostring(value), { size = 34, bold = true, color = "green" })
        UI.text(label, { color = "muted", size = 14 })
    end, 0, 0, { weight = 1, center = true })
end

local function summary(queue: Recall.Queue)
    UI.section("Your review queue")
    UI.row(function()
        metric("New", queue.fresh)
        metric("Learning", queue.learning)
        metric("Due", queue.due)
    end, { vertical = 20, evenly = true })
    if queue.hidden > 0 then
        UI.copy(`{queue.hidden} held by daily limits`, 14)
    end
    UI.divider(20)
end

local function status(queue: Recall.Queue)
    local first = queue.first
    if first then
        UI.preview(Board.still(first.fen, first.bottom), 160)
        UI.title("Find one move")
        UI.copy("Practise both colors from your side.", 15)
    elseif queue.learning > 0 then
        UI.title("Learning")
        UI.countdown("Next puzzle in ", queue.nextDue)
    elseif queue.hidden > 0 then
        UI.title("Daily limit reached")
        UI.copy("Adjust today’s limits in Settings to study more.", 15)
    else
        UI.title("Nothing due")
        UI.copy("Choose a game or position to add puzzles.", 15)
    end
end

return function()
    if manage.show() then return end
    local queue = Recall.queue()
    App.wake(queue.nextDue)
    UI.bar("Recall", App.back, function()
        settings()
        UI.link("Statistics", function()
            App.go("stats")
        end)
    end)
    summary(queue)
    if queue.first then
        UI.command("Review all", function()
            manage.study("*", false)
        end, { primary = true })
    else
        UI.command("Open library", Navigation.browse, { primary = true })
    end
    manage.resume()
    manage.list(queue)
    UI.space()
    status(queue)
    UI.space()
    UI.menu("Browse puzzles", function()
        App.go("history")
    end, { detail = "History, suspension and deletion" })
    if queue.undo then
        UI.link("Undo last grade", Recall.undo)
    end
end
