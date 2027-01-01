--!strict
local App = require("@minnow/app")
local UI = require("@minnow/ui")
local Recall = require("@minnow/recall")

return function()
    local sessions = Recall.sessions(2)
    UI.bar("Statistics", App.back)
    UI.section("Retention")
    if #sessions == 0 then
        UI.copy("Study a puzzle to start seeing your statistics.", 15)
    end
    local longest = 1
    for index, row in sessions do
        local ratio = row.correct / math.max(row.reviews, 1)
        local value = if row.reviews == 0 then "—" else `{math.round(100 * ratio)}%`
        local label = if index == #sessions then "This session" else "Last session"
        local count = if row.attempts == 1 then "1 attempt" else `{row.attempts} attempts`
        UI.rate(`{label}  ·  {count}`, value, ratio)
        longest = math.max(longest, row.millis)
    end
    if #sessions > 0 then UI.section("Average response time") end
    for index, row in sessions do
        local label = if index == #sessions then "This session" else "Last session"
        UI.rate(label, string.format("%.1f s", row.millis / 1000), row.millis / longest)
    end
    UI.space(16)
    UI.notice("Retention counts correct reviews, excluding learning. Time runs from seeing the position to playing "
        .. "a move, excluding pauses.", "About these numbers")
    UI.space()
    UI.menu("Browse puzzle history", function()
        App.go("history")
    end)
end
