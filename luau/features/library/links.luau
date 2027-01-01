--!strict
local Browser = require("./browser")
local Catalog = require("./catalog")
local sort = require("./sort")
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
    rows: {Links.Row}, serial: number, loaded: boolean, managing: boolean, pending: boolean,
}

local function read(state: State, action: string)
    local request = state.request
    request.action = action
    state.pending = true
    state.serial += 1
    local ticket = state.serial
    Links.read(request, function(result)
        if state.serial ~= ticket then return end
        state.pending = false
        state.error = result.error or ""
        if result.error then return end
        state.entries, state.busy, state.rows, request.id = result.links, result.busy, result.rows, result.id
        if action == "create" then state.create = false end
        if action == "remove" then
            state.managing = false
            Browser.get().linked = false
        end
    end)
end

local function current(): State
    local state = App.persist("linked", function(): State
        return { request = initial(), entries = {}, create = false, error = "", busy = false,
            rows = {}, serial = 0, loaded = false, managing = false, pending = false }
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
    return item.kind .. " · " .. tostring(item.count) .. (if item.count == 1 then " game · " else " games · ") .. (if item.busy then "Refreshing…" else item.status)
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
    UI.dropdown("Refresh schedule", frequencies[table.find(hours, link.hours) or 3], frequencies, function(value)
        r.hours = hours[table.find(frequencies, value) or 3]
        read(state, "frequency")
    end)
    UI.pair("Clear cache", function()
        UI.confirm("Clear cached games?", "Refresh to download them again. Training and hidden choices are retained.",
            function() read(state, "clear") end, "Clear cache", true)
    end, "Unlink", function()
        UI.confirm("Unlink " .. link.name .. "?", "Remove the local link and cache. The source, copies and training stay intact.",
            function() read(state, "remove") end, "Unlink", true)
    end)
end

local function browse(state: State, browser: Browser.Browser)
    local r = state.request
    local function search(query: string, filter: string)
        r.query, r.filter, r.offset = query, filter, 0
        read(state, "read")
    end
    Catalog.search(r.query, r.filter, search)
    UI.section(if r.hidden then "Hidden games" elseif r.order == "Name" then "By name" else "Latest games", function()
        UI.link(if r.hidden then "Show all" else "Hidden", function()
            state.rows = {}
            r.hidden = not r.hidden
            search("", "")
        end)
        UI.link("Sort & view", function() browser.sorting = true end)
    end)
    local ids: {string} = {}
    local rows: {[string]: Links.Row} = {}
    for index, row in state.rows do
        if index > 24 then break end
        table.insert(ids, row.id)
        rows[row.id] = row
    end
    local layout = Browser.view(browser).layout
    UI.grid(Catalog.columns(layout), 20, ids, function(visible)
        for _, id in visible do
            Catalog.card(browser, rows[id], layout, function() Links.open(id, false) end)
        end
        UI.span(function()
            UI.column(function()
                if #ids == 0 then
                    if state.pending or state.busy then UI.progress()
                    elseif r.query ~= "" or r.filter ~= "" then
                        Catalog.noMatches(function() search("", "") end)
                    else
                        UI.copy(if r.hidden then "No hidden games" else "No games available. Check the source in Manage.", 15)
                    end
                end
                if not state.pending and r.offset > 0 then UI.link("Previous games", function()
                    r.offset -= 24
                    read(state, "read")
                end) end
                if not state.pending and #state.rows > 24 then UI.command("Next games", function()
                    r.offset += 24
                    read(state, "read")
                end) end
            end, 8, 0, { fill = true, center = true })
        end)
    end, ids[1])
end

local function actions(item: string, close: () -> ())
    local state = current()
    local r = state.request
    local id = string.sub(item, 2)
    UI.menu("Copy to Library", function() Links.open(id, true) end, { detail = "Save an independent, editable copy" })
    UI.menu(if r.hidden then "Restore game" else "Hide game", function()
        r.game = id
        if #state.rows == 1 then r.offset = math.max(0, r.offset - 24) end
        read(state, "hide")
        close()
    end)
end

local function open(state: State, id: string)
    state.managing = false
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
        if state.managing then
            state.managing = false
            return
        end
        local nested = state.create or state.request.id ~= "0"
        state.create = false
        state.request = initial()
        if settings and nested then read(state, "read") else close() end
    end
    local selected: Links.Link? = nil
    for _, link in state.entries do if link.id == state.request.id then selected = link end end
    local browser = Browser.get()
    if not settings and browser.sorting then
        UI.scroll(function()
            sort(browser, { rows = state.rows, order = state.request.order, apply = function(order)
                state.request.order, state.request.offset = order, 0
                read(state, "read")
            end })
        end)
        return
    end
    App.onBack(back)
    if selected and not settings and not state.managing then
        UI.bar(selected.name, back, function()
            UI.link("Manage", function() state.managing = true end)
        end)
        if state.error ~= "" then UI.copy(state.error, 15, "error") end
        browse(state, browser)
        return
    end
    local function form()
        UI.bar(if state.create then "Link collection" elseif selected then selected.name else "Linked collections", back)
        if state.error ~= "" then UI.copy(state.error, 15, "error") end
        if state.create then create(state)
        elseif selected then controls(state, selected)
        elseif settings then list(function() end)
        else UI.command("Back to collections", back) end
    end
    if settings then form() else UI.scroll(form) end
end

return { actions = actions, list = list, view = view }
