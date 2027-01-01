--!strict
local App = require("@minnow/app")
local UI = require("@minnow/ui")
local Storage = require("@minnow/storage")
local Pgn = require("@minnow/pgn")

export type Rule = { by: string, site: string, event: string, player: string, aliases: string }
local identities = {}
local modes = { "Site", "Event", "Both" }

function identities.read(): {Rule}
    return Storage.load("identities", {} :: {Rule})
end

function identities.save(rows: {Rule})
    Storage.save("identities", rows)
end

local function valid(text: string): boolean
    return string.find(text, "%S") ~= nil and text ~= "?"
end

function identities.edit(rows: {Rule}, close: () -> ())
    local state = App.remember("identity", function()
        return { index = 0, draft = nil :: Rule? }
    end)
    local draft = state.draft
    if not draft then
        App.onBack(close)
        UI.bar("My identities", close)
        UI.copy("Match PGN player names to sites, events or both. These preferences stay on this device.", 15)
        for index, rule in rows do
            UI.menu(rule.player, function()
                state.index, state.draft = index, table.clone(rule)
            end, { detail = if rule.by == "Both" then rule.site .. " · " .. rule.event elseif rule.by == "Site" then rule.site else rule.event })
        end
        UI.command("Add identity", function()
            state.index, state.draft = 0, { by = "Site", site = "", event = "", player = "", aliases = "" }
        end, { primary = true })
        return
    end
    local function back() state.draft = nil end
    App.onBack(back)
    UI.bar("Player identity", back)
    UI.section("Match by")
    UI.choices(modes, table.find(modes, draft.by) or 1, function(index) draft.by = modes[index] end)
    if draft.by ~= "Event" then UI.field("Site", draft.site, function(value) draft.site = value end, { fill = true, inset = 20 }) end
    if draft.by ~= "Site" then UI.field("Event", draft.event, function(value) draft.event = value end, { fill = true, inset = 20 }) end
    UI.field("Player name", draft.player, function(value) draft.player = value end, { fill = true, inset = 20 })
    UI.field("Alternative names", draft.aliases, function(value) draft.aliases = value end, { fill = true, inset = 20 })
    UI.copy("Separate names with semicolons. A comma can be part of a name.", 14)
    local ready = valid(draft.player) and (draft.by == "Event" or valid(draft.site)) and (draft.by == "Site" or valid(draft.event))
    UI.command("Apply to draft", function()
        rows[if state.index > 0 then state.index else #rows + 1] = draft
        back()
    end, { enabled = ready, primary = true })
    if state.index > 0 then
        UI.link("Delete identity", function()
            table.remove(rows, state.index)
            back()
        end)
    end
end

function identities.choose(raw: string, fallback: boolean?): (number, () -> (), string)
    local fields = Pgn.headers(raw)
    local state = App.remember("identify", function()
        return { raw = "", side = 0, remember = false, manual = false }
    end)
    if state.raw ~= raw then
        state.raw, state.remember, state.manual = raw, false, false
        state.side = if fields.side == "WHITE" then 1 elseif fields.side == "BLACK" then 2
            elseif #identities.read() > 0 or fallback == nil then 0 elseif fallback then 1 else 2
    end
    if fields.white == "" or fields.black == "" then return 0, function() end, "" end
    UI.section("Your side")
    UI.choices({ "White", "Black", "Neither" }, if state.side == 0 then 3 else state.side, function(i)
        state.side, state.manual = i, true
    end)
    UI.copy(fields.white .. "  ·  " .. fields.black, 15)
    local site = if valid(fields.site) then fields.site:match("^https?://([^/]+)") or fields.site else ""
    local by = if site ~= "" then "Site" else "Event"
    local match = if site ~= "" then site else fields.event
    if valid(match) and state.side > 0 and state.side < 3 then
        UI.checkbox("Remember for " .. match, state.remember, function(value) state.remember = value end)
    end
    local selected = if state.side == 1 then "WHITE" elseif state.side == 2 then "BLACK" else "NEITHER"
    return state.side, function()
        if not state.remember or not valid(match) or state.side < 1 or state.side > 2 then return end
        local rows = identities.read()
        local player = if state.side == 1 then fields.white else fields.black
        for _, rule in rows do
            if rule.player == player and rule.by == by and (if by == "Site" then rule.site else rule.event) == match then return end
        end
        table.insert(rows, { by = by, site = site, event = fields.event, player = player, aliases = "" })
        identities.save(rows)
        state.remember = false
    end, if state.manual then selected else ""
end

return identities
