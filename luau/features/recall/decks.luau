--!strict
local Storage = require("@minnow/storage")
local Recall = require("@minnow/recall")
local App = require("@minnow/app")

type Node = { name: string, parent: string, collapsed: boolean }
export type Tree = { nodes: {[string]: Node}, moved: {[string]: string}, serial: number }
export type Row = { id: string, title: string, depth: number, children: boolean }
type Counts = { [string]: number }
local decks = {}

-- One compact membership snapshot per deck frame, shared by detail, totals and actions.
local snapshot: {{id: string, origin: string, state: string}}? = nil

function decks.invalidate()
    snapshot = nil
end

local function cards()
    local rows = snapshot or Recall.members()
    snapshot = rows
    return rows
end

function decks.load(): Tree
    return App.persist("recallTree", function()
        local initial: Tree = { nodes = {}, moved = {}, serial = 0 }
        for _, name in { "Opening", "Middlegame", "Endgame", "Games" } do
            initial.nodes[string.upper(name)] = { name = name, parent = "", collapsed = false }
        end
        return Storage.load("recallTree", initial)
    end)
end

function decks.save(tree: Tree)
    Storage.save("recallTree", tree)
end

function decks.under(tree: Tree, id: string, ancestor: string): boolean
    local current = id
    while current ~= "" do
        if current == ancestor then return true end
        current = tree.nodes[current].parent
    end
    return ancestor == ""
end

function decks.rows(tree: Tree, expand: boolean): {Row}
    local children: {[string]: {string}} = {}
    for id, node in tree.nodes do
        children[node.parent] = children[node.parent] or {}
        table.insert(children[node.parent], id)
    end
    local result: {Row} = {}
    local stack: {Row} = {}
    local function push(parent: string, depth: number)
        local list = children[parent]
        if not list then return end
        table.sort(list, function(a, b)
            return string.lower(tree.nodes[a].name) > string.lower(tree.nodes[b].name)
        end)
        for _, id in list do
            table.insert(stack, { id = id, title = tree.nodes[id].name, depth = depth, children = children[id] ~= nil })
        end
    end
    push("", 0)
    while #stack > 0 do
        local row = table.remove(stack) :: Row
        table.insert(result, row)
        if expand or not tree.nodes[row.id].collapsed then push(row.id, row.depth + 1) end
    end
    return result
end

function decks.change(tree: Tree, id: string, parent: string, value: string): (string, string)
    local name = string.match(value, "^%s*(.-)%s*$") or ""
    if name == "" then return "", "Enter a deck name." end
    if id ~= "" and decks.under(tree, parent, id) then return "", "Choose a parent outside this deck." end
    for key, node in tree.nodes do
        if key ~= id and node.parent == parent and string.lower(node.name) == string.lower(name) then
            return "", "This name is already used here."
        end
    end
    local key = id
    if key == "" then
        tree.serial += 1
        key = "deck-" .. tostring(tree.serial)
    end
    tree.nodes[key] = { name = name, parent = parent, collapsed = false }
    if parent ~= "" then tree.nodes[parent].collapsed = false end
    decks.save(tree)
    return key, ""
end

local function owner(tree: Tree, card: string, origin: string): string
    local key = tree.moved[card] or origin
    return if tree.nodes[key] then key else ""
end

function decks.members(tree: Tree, deck: string, includeChildren: boolean): {string}
    local ids: {string} = {}
    for _, card in cards() do
        local key = owner(tree, card.id, card.origin)
        if deck == "*" or key == deck or (deck ~= "" and includeChildren and decks.under(tree, key, deck)) then
            table.insert(ids, card.id)
        end
    end
    return ids
end

function decks.counts(tree: Tree, queue: Recall.Queue): {[string]: Counts}
    local totals: {[string]: Counts} = {}
    for _, card in cards() do
        local id = owner(tree, card.id, card.origin)
        repeat
            local counts: Counts = totals[id] or { fresh = 0, learning = 0, due = 0, total = 0 }
            counts.total += 1
            if card.state ~= "" then counts[card.state] += 1 end
            totals[id] = counts
            if id == "" then break end
            id = tree.nodes[id].parent
        until id == ""
    end
    for _, counts in totals do
        counts.fresh = math.min(counts.fresh, queue.fresh)
        counts.due = math.min(counts.due, queue.due)
    end
    return totals
end

function decks.remove(tree: Tree, id: string)
    local parent = tree.nodes[id].parent
    for _, card in decks.members(tree, id, false) do tree.moved[card] = parent end
    tree.nodes[id] = nil
    for _, node in tree.nodes do
        if node.parent == id then
            node.parent = parent
            local original = node.name
            local suffix = 1
            for _ = 1, tree.serial + 5 do
                local conflict = false
                for _, other in tree.nodes do
                    if other ~= node and other.parent == parent and string.lower(other.name) == string.lower(node.name) then
                        conflict = true
                        break
                    end
                end
                if not conflict then break end
                suffix += 1
                node.name = original .. " (" .. tostring(suffix) .. ")"
            end
        end
    end
    decks.save(tree)
end

return decks
