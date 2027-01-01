--!strict
local App = require("@minnow/app")
local UI = require("@minnow/ui")
local Recall = require("@minnow/recall")
local Decks = require("./decks")
local Board = require("@minnow/board")
local Storage = require("@minnow/storage")
local manage = {}

local function label(row: Decks.Row): string
    return string.rep("    ", math.min(8, row.depth)) .. row.title
end

function manage.pick(close: () -> (), choose: (string) -> (), moving: string?)
    local tree = Decks.load()
    local picker = App.remember("deckPicker", function()
        return { create = false, name = "", error = "" }
    end)
    App.onBack(close)
    UI.bar(if moving then "Move deck" else "Choose deck", close)
    if picker.create then
        UI.field("Deck name", picker.name, function(value) picker.name = value end, { fill = true, inset = 20 })
        if picker.error ~= "" then UI.copy(picker.error, 15, "error") end
        UI.section("Create under")
    elseif not moving then
        UI.link("Create deck or subdeck", function() picker.create = true end)
    end
    local function target(id: string)
        if picker.create then
            local key, issue = Decks.change(tree, "", id, picker.name)
            if issue ~= "" then picker.error = issue else choose(key) end
        else
            choose(id)
        end
    end
    if moving or picker.create then UI.menu("Top level", function() target("") end) end
    for _, row in Decks.rows(tree, true) do
        if not moving or not Decks.under(tree, row.id, moving) then
            UI.menu(label(row), function() target(row.id) end)
        end
    end
end

local function manager()
    return App.remember("deckManager", function()
        return { id = "", panel = "", name = "", error = "", selected = {} :: {[string]: boolean}, offset = 0 }
    end)
end

function manage.study(id: string, children: boolean)
    local ids = if id == "*" then nil else Decks.members(Decks.load(), id, children)
    Storage.save("reviewScope", { id = id, children = children })
    Recall.scope(ids)
    Recall.next()
end

function manage.resume()
    local scope = App.remember("reviewScope", function()
        return Storage.load("reviewScope", { id = "*", children = false })
    end)
    local tree = Decks.load()
    local node = tree.nodes[scope.id]
    if not node and scope.id ~= "" then return end
    local ids = Decks.members(tree, scope.id, scope.children)
    if #ids > 0 and Recall.queue(ids).first then
        local title = if node then node.name else "Unfiled"
        UI.command("Continue " .. title, function() manage.study(scope.id, scope.children) end)
    end
end

function manage.show(): boolean
    Decks.invalidate()
    local tree = Decks.load()
    local state = manager()
    local function home()
        state.panel, state.id, state.error, state.offset = "", "", "", 0
        table.clear(state.selected)
    end
    local id = state.id
    local node = tree.nodes[id]
    local title = if node then node.name else "Unfiled"
    local function detail()
        state.panel, state.error = "detail", ""
    end
    if state.panel == "move" then
        manage.pick(detail, function(parent)
            local _, issue = Decks.change(tree, id, parent, title)
            detail()
            state.error = issue
        end, id)
    elseif state.panel == "transfer" then
        manage.pick(function() state.panel = "browse" end, function(target)
            for card in state.selected do tree.moved[card] = target end
            Decks.save(tree)
            home()
        end)
    elseif state.panel == "browse" then
        App.onBack(detail)
        UI.bar(title, detail)
        local ids = Decks.members(tree, id, true)
        local page: {string} = {}
        for i = state.offset + 1, math.min(#ids, state.offset + 24) do table.insert(page, ids[i]) end
        if #ids == 0 then
            UI.title("No cards yet")
            UI.copy("Choose this deck when adding a position or game to Recall.", 15)
            return true
        end
        UI.command("Move selected cards", function() state.panel = "transfer" end, { enabled = next(state.selected) ~= nil })
        if state.offset > 0 then UI.link("Previous", function() state.offset -= 24 end) end
        for _, card in Recall.cards(page) do
            UI.menu(card.title, function()
                state.selected[card.id] = if state.selected[card.id] then nil else true
            end, { board = Board.still(card.fen, card.bottom), size = 64,
                detail = if state.selected[card.id] then "Selected" elseif card.suspended then "Suspended" else "Select" })
        end
        if #ids > state.offset + 24 then UI.link("Next", function() state.offset += 24 end) end
    elseif state.panel == "detail" then
        App.onBack(home)
        UI.bar(title, home)
        local all = Decks.members(tree, id, true)
        local own = Decks.members(tree, id, false)
        UI.command("Review deck", function() manage.study(id, false) end,
            { primary = true, enabled = #own > 0 and Recall.queue(own).first ~= nil })
        if #all > #own then UI.command("Review with subdecks", function() manage.study(id, true) end,
            { enabled = Recall.queue(all).first ~= nil }) end
        UI.menu("Browse cards", function() state.panel = "browse" end, { detail = if #all == 1 then "1 card" else tostring(#all) .. " cards" })
        if state.error ~= "" then UI.copy(state.error, 15, "error") end
        if node then
            UI.section("Manage deck")
            UI.menu("Create subdeck", function() state.panel, state.name = "create", "" end)
            UI.menu("Rename", function() state.panel, state.name = "rename", title end)
            UI.menu("Move deck", function() state.panel = "move" end)
            UI.menu("Delete deck", function()
                UI.confirm("Delete " .. title .. "?", "Cards move to the parent or Unfiled. Subdecks move up one level. Review history stays intact.", function()
                    Decks.remove(tree, id)
                    home()
                end, "Keep cards and delete deck", true)
            end, { error = true })
        end
    elseif state.panel ~= "" then
        local rename = state.panel == "rename"
        local back = if id == "" then home else detail
        App.onBack(back)
        UI.bar(if rename then "Rename" elseif id == "" then "Create deck" else "Create subdeck", back)
        UI.field("Deck name", state.name, function(value) state.name = value end, { fill = true, inset = 20 })
        if state.error ~= "" then UI.copy(state.error, 15, "error") end
        UI.command("Save deck", function()
            local _, issue = Decks.change(tree, if rename then id else "", if rename then node.parent else id, state.name)
            if issue ~= "" then state.error = issue else home() end
        end, { primary = true, enabled = state.name:find("%S") ~= nil })
    else
        return false
    end
    return true
end

function manage.list(queue: Recall.Queue)
    local tree = Decks.load()
    local state = manager()
    local counts = Decks.counts(tree, queue)
    UI.section("Decks", function()
        UI.link("Create deck", function() state.panel, state.name = "create", "" end)
    end)
    local function item(id: string, text: string, expandable: boolean)
        local c = counts[id] or { fresh = 0, learning = 0, due = 0 }
        local node = tree.nodes[id]
        local verb = if node and node.collapsed then "Expand" else "Collapse"
        UI.menu(text, function()
            state.id, state.panel = id, "detail"
        end, { detail = string.format("New %d   ·   Learning %d   ·   Due %d", c.fresh, c.learning, c.due) },
            if expandable then { text = verb, description = verb .. " " .. node.name, action = function()
                node.collapsed = not node.collapsed
                Decks.save(tree)
            end } else nil)
    end
    for _, row in Decks.rows(tree, false) do
        item(row.id, label(row), row.children)
    end
    if counts[""] then item("", "Unfiled", false) end
end

return manage
