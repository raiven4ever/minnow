--!strict
local Board = require("@minnow/board")
local Navigation = require("../navigation")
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
    local ids = Library.query(if opening then "games" else "all")
    local function rows(visible: {string})
        for _, item in Library.fetch(visible) do
            UI.menu(item.title, function()
                Play.source(item.id, opening, -1, "")
            end, {
                detail = if item.game then "Game" else "Position",
                board = Board.still(item.fen),
                size = 62,
            })
        end
    end
    if #ids == 0 then
        UI.menu("Open library", Navigation.browse, { detail = "Save a game to get started." })
    elseif #ids <= 24 then
        rows(ids)
    else
        UI.layout("fixed")
        UI.grid(1, 0, ids, rows)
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
        UI.pair("Library", Navigation.browse, "Set up", function()
            Editor.fresh(nil)
        end)
    end
    if filter.favorites then
        favorites()
    else
        sources(opening)
    end
end
