--!strict
local Board = require("@minnow/board")
local Navigation = require("../navigation")
local UI = require("@minnow/ui")
local App = require("@minnow/app")
local Library = require("@minnow/library")

local function group(links: {Library.Bookmark}, manual: boolean, active: boolean)
    local entries: {Library.Bookmark} = {}
    for _, link in links do
        local selected = if manual then link.pinned else link.favorite
        if active == selected then
            table.insert(entries, link)
        end
    end
    if #entries == 0 then
        return
    end
    local title = if manual then "Pinned" else "Favorites"
    UI.section(if active then title else "Available")
    UI.column(function()
        for _, link in entries do
            local hint = if manual then (if active then "Unpin" else "Pin")
                else (if active then "Remove favorite" else "Favorite")
            local kind = if link.opening then "Opening" elseif link.game then "Game" else "Position"
            UI.menu(link.title, function()
                if manual then
                    link.pinned = not link.pinned
                else
                    link.favorite = not link.favorite
                end
            end, { detail = `{kind}  ·  {hint}`, board = Board.still(link.fen), size = 62 })
        end
    end)
end

return function()
    local draft = App.remember("preferences", Library.preferences)
    local links = App.remember("links", Library.available)
    UI.bar("Home shortcuts", App.back)
    UI.switch("Show last played mode", draft.recent, function(value)
        draft.recent = value
    end)
    UI.choices({ "Favorites", "Manual pins" }, if draft.manual then 2 else 1, function(index)
        draft.manual = index == 2
    end)
    UI.notice(if draft.manual then "Only pinned library items appear on Home. Your favorites stay in the library."
        else "Favorite games, positions and opening lines appear on Home automatically.")
    group(links, draft.manual, true)
    group(links, draft.manual, false)
    if #links == 0 then
        UI.menu("Open library", Navigation.browse, { detail = "Save a game or position to get started." })
    end
    UI.space()
    UI.command("Save shortcuts", function()
        Library.saveBookmarks(draft, links, App.refresh)
    end, { primary = true })
end
