--!strict
local Board = require("@minnow/board")
local App = require("@minnow/app")
local UI = require("@minnow/ui")
local Recall = require("@minnow/recall")

local function progress(status: Recall.Status)
    UI.title("Creating cards")
    UI.copy("Patricia is checking the legal moves.", 15)
    UI.space()
    UI.progress(status.done / math.max(1, status.total), 20)
    UI.move(`{status.done} of {status.total} positions ready`)
    UI.space()
    UI.notice("Each card saves the best move and other accepted moves. Reviews use these saved answers "
        .. "without running Patricia.")
    UI.link("Stop after current card", App.refresh)
end

local function failure(status: Recall.Status)
    UI.title(status.title)
    UI.copy(if status.white then "White to move" else "Black to move", 15)
    UI.notice(App.status().message .. " No card was added for this position. Existing review dates are unchanged.",
        "Card creation failed", true)
    UI.space()
    UI.pair("Back to selection", function()
        App.go("add")
    end, "Retry creation", Recall.retry)
end

return function()
    local status = Recall.status()
    UI.bar("Add to Recall", App.back)
    UI.space()
    UI.preview(Board.still(status.fen), 190)
    UI.space()
    if App.status().busy then
        progress(status)
    elseif App.status().message ~= "" then
        failure(status)
    else
        UI.title("Cards ready")
        UI.copy(status.progress, 16)
        UI.space()
        UI.command("Open Recall", function()
            App.prepare(Recall.open)
        end, { primary = true })
    end
end
