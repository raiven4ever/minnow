--!strict
local Board = require("@minnow/board")
local UI = require("@minnow/ui")
local App = require("@minnow/app")
local Play = require("@minnow/play")

local function label(row: Play.Combination): string
    local names = {}
    for _, piece in { {"Q", "Queens"}, {"N", "Knights"}, {"B", "Bishops"}, {"R", "Rooks"} } do
        if string.find(row.rank, piece[1]) then
            table.insert(names, piece[2])
        end
    end
    return if #names == 0 then "None" else table.concat(names, " + ")
end

local function selectStart(row: Play.Combination)
    local title = if row.group == "PAWNS" then "Kings and pawns" else label(row)
    Play.setup("set:" .. row.group, title, row.fen, "white", true)
end

local function selection()
    return App.persist("materialSelection", function()
        return { reason = "" }
    end)
end

local function lowest(rows: {Play.Combination}): Play.Combination
    local scores: {App.Score} = {}
    for i, row in rows do
        scores[i] = { key = i, primary = row.rating, secondary = row.pieces }
    end
    local draw = App.sampleMinimum(scores)
    local chosen = selection()
    if draw.primaryTies == 1 then
        chosen.reason = "This is your lowest-rated combination."
    else
        local reason = if draw.finalTies > 1 then "Chosen at random among the tied starts with the fewest pieces."
            else "This start has fewer pieces than the other tied combinations."
        chosen.reason = "Tied for the lowest rating. " .. reason
    end
    return rows[draw.key]
end

local function material()
    local rows = App.remember("ratings", Play.combinations)
    local scale = 1
    for _, row in rows do
        scale = math.max(scale, row.rating)
    end
    UI.bar("Reduced Material", App.back)
    UI.copy("Both sides always keep kings and pawns.", 15)
    UI.command("Play weakest combination", function()
        selectStart(lowest(rows))
        App.go("weakest")
    end, { primary = true })
    UI.section("Added pieces", function()
        UI.text("Minnow Elo  ", { color = "muted", bold = true, size = 14 })
    end)
    UI.list("combinations", function()
        for _, row in rows do
            UI.rate(label(row), tostring(math.round(row.rating)), row.rating / scale, function()
                selectStart(row)
            end)
        end
    end)
    UI.range("combinations", #rows)
end

local function weakest()
    local game = Play.option()
    UI.bar("Weakest combination", App.back)
    UI.preview(Board.still(game.fen), 294)
    UI.title(game.title)
    UI.copy(`{math.round(game.rating)} Minnow Elo  ·  {game.pieces} pieces per side`, 15)
    UI.space()
    UI.notice(selection().reason)
    UI.space()
    UI.menu("Opponent", function()
        App.go("bots")
    end, { value = "Automatic" })
    UI.command("Review game", function()
        App.go("match")
    end, { primary = true })
end

return { material = material, weakest = weakest }
