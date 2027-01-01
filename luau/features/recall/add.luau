--!strict
local Board = require("@minnow/board")
local App = require("@minnow/app")
local UI = require("@minnow/ui")
local Decks = require("./decks")
local manage = require("./manage")
local Recall = require("@minnow/recall")

local function destination(tree: Decks.Tree, title: string): string
    if not tree.nodes.GAMES then return "" end
    for id, node in tree.nodes do
        if node.parent == "GAMES" and string.lower(node.name) == string.lower(title) then return id end
    end
    local key = Decks.change(tree, "", "GAMES", title)
    return key
end

return function()
    local selection = Recall.selection()
    local orientation = App.remember("orientation", function()
        local item = selection.items[1]
        return { side = if item.side == "WHITE" then 1 elseif item.side == "BLACK" then 2 else 3, destination = if item.game then "GAMES" else Board.phase(item.fen),
            pick = false, custom = false }
    end)
    local tree = Decks.load()
    if orientation.pick then
        manage.pick(function() orientation.pick = false end, function(key)
            orientation.destination, orientation.custom, orientation.pick = key, true, false
        end)
        return
    end
    UI.bar("Add to Recall", App.back, function()
        UI.link("Cancel", App.back)
    end)
    local games = false
    UI.section("Selected items")
    UI.column(function()
        for _, item in selection.items do
            games = games or item.game
            UI.menu(item.title, nil, {
                detail = if item.game then "One puzzle per selected turn" else "One saved position",
                board = Board.still(item.fen),
                size = 62,
            })
        end
    end)
    if games then
        UI.section("Game turns to include")
        UI.choices({ "White", "Black", "Both" }, orientation.side, function(index)
            orientation.side = index
        end)
    end
    UI.space()
    local target = tree.nodes[orientation.destination]
    local name = if target then target.name else "Unfiled"
    if games and target and not orientation.custom then name ..= " / " .. selection.items[1].title end
    if #selection.items > 1 and not orientation.custom then name = "By game and phase" end
    UI.menu("Destination deck", function() orientation.pick = true end, { detail = name })
    UI.copy("Existing cards keep their deck and review dates.", 15)
    UI.space()
    UI.copy("The engine evaluates each position when you review it.", 15)
    UI.command("Add selected items", function()
        local targets: {string} = {}
        for _, item in selection.items do
            local key = if orientation.custom then orientation.destination
                elseif item.game then destination(tree, item.title) else Board.phase(item.fen)
            table.insert(targets, key)
        end
        Recall.create(({ "WHITE", "BLACK", "BOTH" })[orientation.side], targets)
    end, { primary = true })
end
