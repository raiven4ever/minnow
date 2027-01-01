--!strict
local App = require("@minnow/app")
local Links = require("@minnow/links")
local UI = require("@minnow/ui")

local function initial(): Links.Request
    return { id = "0", action = "read", game = "", kind = "Directory", name = "", address = "",
        branch = "", folder = "", recursive = true, hours = 24, hidden = false, query = "",
        order = "Latest", filter = "", offset = 0 }
end

type State = {
    request: Links.Request, entries: {Links.Link}, create: boolean, error: string, busy: boolean,
    rows: {Links.Row}, serial: number, loaded: boolean,
}

local function read(state: State, action: string)
    local request = state.request
    request.action = action
    state.serial += 1
    local ticket = state.serial
    Links.read(request, function(result)
        if state.serial ~= ticket then return end
        state.error = result.error or ""
        if result.error then return end
        state.entries, state.busy, state.rows, request.id = result.links, result.busy, result.rows, result.id
        if action == "create" then state.create = false end
    end)
end

local function current(): State
    local state = App.persist("linked", function(): State
        return { request = initial(), entries = {}, create = false, error = "", busy = false,
            rows = {}, serial = 0, loaded = false }
    end)
    if not state.loaded then
        state.loaded = true
        read(state, "auto")
    end
    if state.busy then App.after("links" .. tostring(state.serial), 1500, function() read(state, "auto") end) end
    return state
end

local function create(state: State)
    local r = state.request
    UI.field("Collection name", r.name, function(value) r.name = value end, { fill = true, inset = 20 })
    UI.dropdown("Source", r.kind, { "Directory", "GitHub", "Chess.com", "Lichess" }, function(value)
        r.kind, r.address = value, ""
    end)
    if r.kind == "Directory" then
        UI.menu("Choose directory", function()
            App.pickDirectory(function(path)
                r.address = path
                if path == "" then state.error = "Choose a directory that permits read access." end
            end)
        end, { detail = r.address })
        UI.checkbox("Include subdirectories", r.recursive, function(value) r.recursive = value end)
    elseif r.kind == "GitHub" then
        UI.field("Public repository URL", r.address, function(value) r.address = value end, { fill = true, inset = 20 })
        UI.field("Branch (blank for default)", r.branch, function(value) r.branch = value end, { fill = true, inset = 20 })
        UI.field("Subdirectory (optional)", r.folder, function(value) r.folder = value end, { fill = true, inset = 20 })
    else
        UI.field("Public username", r.address, function(value) r.address = value end, { fill = true, inset = 20 })
        UI.copy("This link does not change your player identities.", 14)
    end
    UI.notice("Read-only. Minnow caches games locally and checks for updates daily.")
    UI.command("Link collection", function() read(state, "create") end,
        { primary = true, enabled = r.address ~= "" and r.name ~= "" and not state.busy })
end

local function info(item: Links.Link): string
    return item.kind .. " · " .. tostring(item.count) .. " games · " .. (if item.busy then "Refreshing…" else item.status)
end

local function controls(state: State, link: Links.Link)
    local r = state.request
    UI.copy(info(link), 15)
    UI.copy(link.address, 14)
    UI.pair(if link.busy then "Cancel refresh" else "Refresh", function()
        read(state, if link.busy then "cancel" else "refresh")
    end, "Rename", function()
        UI.prompt("Collection name", link.name, function(name)
            r.name = name
            read(state, "rename")
        end)
    end)
    local frequencies = { "Manual", "Hourly", "Daily", "Weekly" }
    local hours = { 0, 1, 24, 168 }
    UI.dropdown("Refresh", frequencies[table.find(hours, link.hours) or 3], frequencies, function(value)
        r.hours = hours[table.find(frequencies, value) or 3]
        read(state, "frequency")
    end)
    UI.pair("Clear cache", function()
        UI.confirm("Clear cached games?", "Refresh to download them again. Training and hidden choices are retained.",
            function() read(state, "clear") end)
    end, "Unlink", function()
        UI.confirm("Unlink " .. link.name .. "?", "Remove the local link and cache. The source, copies and training stay intact.",
            function() read(state, "remove") end)
    end)
end

local function browse(state: State)
    local r = state.request
    local function reload()
        r.offset = 0
        read(state, "read")
    end
    UI.field("Search games", r.query, function(text)
        r.query = text
        reload()
    end, { fill = true, inset = 20 })
    UI.dropdown("Sort", r.order, { "Latest", "Name" }, function(value)
        r.order = value
        reload()
    end)
    UI.dropdown("My games", if r.filter == "" then "All" else r.filter, { "All", "Win", "Loss", "Draw", "WHITE", "BLACK" }, function(value)
        r.filter = if value == "All" then "" else value
        reload()
    end)
    UI.checkbox("Show hidden games only", r.hidden, function(value)
        r.hidden = value
        reload()
    end)
    if r.offset > 0 then UI.link("Previous", function()
        r.offset -= 24
        read(state, "read")
    end) end
    for index, row in state.rows do
        if index > 24 then break end
        UI.menu(row.title, function() Links.open(row.id, false) end, { detail = row.description })
        UI.pair(if r.hidden then "Restore" else "Hide", function()
            r.game = row.id
            read(state, "hide")
        end, "Copy to Library", function() Links.open(row.id, true) end)
    end
    if #state.rows > 24 then UI.command("Next games", function()
        r.offset += 24
        read(state, "read")
    end) end
end

local function open(state: State, id: string)
    state.request, state.rows, state.error = initial(), {}, ""
    state.request.id = id
    state.create = id == "0"
    if not state.create then read(state, "read") end
end

local function list(enter: () -> ())
    local state = current()
    UI.section("Linked collections", function()
        UI.link("Link collection", function()
            open(state, "0")
            enter()
        end)
    end)
    for _, link in state.entries do
        UI.menu(link.name, function()
            open(state, link.id)
            enter()
        end, { detail = info(link) })
    end
end

local function view(close: () -> (), settings: boolean)
    local state = current()
    local function back()
        if settings and state.request.id ~= "0" then
            state.request = initial()
            read(state, "read")
        else
            state.create = false
            state.request = initial()
            close()
        end
    end
    local selected: Links.Link? = nil
    for _, link in state.entries do if link.id == state.request.id then selected = link end end
    App.onBack(back)
    UI.bar(if selected then selected.name else "Linked collections", back)
    if state.error ~= "" then UI.copy(state.error, 15, "error") end
    if state.create then
        create(state)
    elseif selected then
        controls(state, selected)
        if not settings then browse(state) end
    elseif settings then
        list(function() end)
    else
        UI.command("Back to collections", close)
    end
end

return { list = list, view = view }
