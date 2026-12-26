--!strict
local UI = require("@minnow/ui")
local App = require("@minnow/app")
local Library = require("@minnow/library")
local Editor = require("@minnow/editor")
local Play = require("@minnow/play")

local function favorites()
    local empty = true
    for _, link in Library.bookmarks() do
        if link.favorite and link.opening then
            empty = false
            UI.menu(link.title, function()
                Play.source(link.item, true, link.ply, link.line)
            end, { detail = link.label })
        end
    end
    if empty then
        UI.copy("Star a variation to see it here.")
    end
end

local function sources(opening: boolean)
    local items = Library.items()
    local empty = true
    for _, item in items do
        if not item.deleted and (item.game or not opening) then
            empty = false
            UI.menu(item.title, function()
                Play.source(item.id, opening, -1, "")
            end, {
                detail = if item.game then "Game" else "Position",
                fen = item.fen,
                size = 62,
            })
        end
    end
    if empty then
        UI.menu("Open library", Library.browse, { detail = "Save a game to get started." })
    end
end

return function()
    local opening = App.page() ~= "custom"
    local filter = App.remember("filter", function()
        return { favorites = App.page() == "favorites" }
    end)
    UI.bar(if opening then "Openings" else "Custom Positions", App.back, function()
        if opening then
            UI.link(if filter.favorites then "All" else "Favorites", function()
                filter.favorites = not filter.favorites
            end)
        end
    end)
    if not opening then
        UI.pair("Library", Library.browse, "Set up", Editor.fresh)
    end
    if filter.favorites then
        favorites()
    else
        sources(opening)
    end
end
