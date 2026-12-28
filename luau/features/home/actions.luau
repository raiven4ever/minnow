--!strict
local App = require("@minnow/app")
local Play = require("@minnow/play")
local Library = require("@minnow/library")
local Survival = require("@minnow/survival")
local Study = require("@minnow/study")

local function current(): App.Home
    local home = App.home()
    if home.paused or (home.recent and not Library.preferences().recent) then
        home.recent = nil
    end
    return home
end

local function replay()
    local recent = App.home().recent
    App.prepare(function()
        if Play.paused() then
            Play.resume()
        elseif recent then
            local fen = if recent.skill == "Fischer Random" then Play.shuffle() else recent.start
            Play.setup(recent.skill, recent.title, fen, if recent.white then "white" else "black", recent.rated)
        end
    end, "play")
end

local function play()
    local home = App.home()
    if home.paused then
        App.prepare(Play.resume, "play")
    elseif home.recent and Library.preferences().recent and home.recent.skill == "Standard" then
        replay()
    else
        App.prepare(function()
            Play.setup("Standard", "Standard", App.initialFen, "white", true)
        end, "play")
    end
end

local function show(page: App.Page)
    App.prepare(function()
        App.go(page)
    end, if page == "modes" then "play" else "library")
end

local function train()
    if App.home().positions > 0 then
        Survival.start()
    else
        App.pickFile(Survival.import)
    end
end

local function open(link: Library.Bookmark)
    if link.opening then
        App.prepare(function()
            Play.source(link.item, true, link.ply, link.line)
        end)
    else
        Library.open(link.item)
    end
end

local function explore(square: number)
    Study.start()
    Study.tap(square)
end

return { current = current, show = show, replay = replay, play = play, train = train, open = open, explore = explore }
