--!strict
local App = require("@minnow/app")
local UI = require("@minnow/ui")
local Board = require("@minnow/board")
local Openings = require("@minnow/openings")
local Storage = require("@minnow/storage")

type Line = Openings.Line
type Pins = {[string]: boolean}
type Options = {
    title: string, early: boolean, close: () -> (), select: (Line?) -> (),
    header: (() -> ())?, action: string,
}

return function(options: Options)
    local state = App.remember("catalog/" .. options.title, function()
        return { query = "", family = "", offset = 0, selected = nil :: Line?,
            pins = Storage.load("openingPins", {} :: Pins) }
    end)
    local function filter(query: string, family: string)
        state.query, state.family, state.offset = query, family, 0
        state.selected = nil
    end
    local function back()
        if state.selected then
            state.selected = nil
        elseif state.family ~= "" then
            filter("", "")
        else
            options.close()
        end
    end
    App.onBack(back)
    UI.bar(options.title, back)
    if options.header then options.header() end
    local line = state.selected
    if line then
        UI.title(line.eco .. " · " .. line.name)
        UI.preview(Board.still(line.fen), 248)
        UI.copy(line.moves)
        UI.command(options.action, function() options.select(line) end, { primary = true })
        UI.command(if state.pins[line.name] then "Unpin" else "Pin opening", function()
            state.pins[line.name] = if state.pins[line.name] then nil else true
            Storage.save("openingPins", state.pins)
            state.offset = 0
        end)
        UI.link("Browse " .. line.family, function() filter("", line.family) end)
        return
    end
    UI.command("Standard starting position", function() options.select(nil) end, { primary = true })
    UI.field("Search openings, ECO or moves", state.query, function(text)
        filter(text, state.family)
    end, { fill = true, inset = 20 })
    if state.family ~= "" then UI.title(state.family) end
    if state.query ~= "" or state.family ~= "" then UI.link("Show all", function() filter("", "") end) end
    local rows = Openings.search(state.query, state.family, options.early, state.offset, state.pins)
    if #rows == 0 then UI.copy("No matching openings.") end
    if state.offset > 0 then UI.link("Previous", function() state.offset -= 24 end) end
    local heading = ""
    for index, entry in rows do
        if index > 24 then break end
        local section = if state.pins[entry.name] then "Pinned" else "Opening catalog"
        if heading ~= section then
            UI.section(section)
            heading = section
        end
        UI.menu(entry.name, function() state.selected = entry end, { detail = entry.eco .. " · " .. entry.moves })
    end
    if #rows > 24 then UI.command("Next openings", function() state.offset += 24 end) end
end
