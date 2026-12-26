--!strict
local App = require("@minnow/app")
local Play = require("@minnow/play")
local Library = require("@minnow/library")
local Survival = require("@minnow/survival")
local Study = require("@minnow/study")

local function play()
    local home = App.home()
    if home.paused then
        Play.resume()
    elseif home.recent and home.recent.standard then
        Play.replay()
    else
        Play.standard(false)
    end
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
        Play.source(link.item, true, link.ply, link.line)
    else
        Library.open(link.item)
    end
end

local function explore(square: number)
    Study.start()
    Study.tap(square)
end

return { play = play, train = train, open = open, explore = explore }
