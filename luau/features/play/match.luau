--!strict
local Board = require("@minnow/board")
local UI = require("@minnow/ui")
local App = require("@minnow/app")
local Play = require("@minnow/play")
local seat = require("./seat")

local function bots()
    App.go("bots")
end

local function opponent(option: Play.Option)
    local bot = option.opponent
    local engine = if bot.maia then "Maia 3" else "Stockfish 19"
    UI.menu(if option.automatic then "Automatic opponent" else "Opponent", bots, {
        detail = `{engine}  ·  {bot.name}`,
        value = if bot.estimate then `Est. {math.round(bot.estimate)}` else "Unrated",
    })
    if bot.estimate then
        UI.notice("Estimates are for Minnow. Your Chess.com Rapid rating may differ substantially.")
        UI.link(if option.rated then "Play unrated" else "Play rated", function()
            Play.configure(bot.id, option.side, not option.rated)
        end)
    else
        UI.notice("This bot has no current strength estimate. Games against it won’t affect your rating.", "Unrated")
    end
end

return function()
    local option = Play.option()
    UI.bar(option.title, App.back, function()
        UI.link("Bots", bots)
    end)
    UI.preview(Board.still(option.fen, option.side ~= "black"), 220)
    UI.title(`{math.round(option.rating)} Minnow Elo`)
    UI.copy(if option.established then "Established" else `Provisional · {option.games}/10`, 15)
    seat(option.side, function(side)
        Play.configure(option.opponent.id, side, option.rated)
    end)
    if option.side == "random" then
        UI.copy("Your color is drawn when the game starts.", 14)
    elseif (option.side == "white") ~= option.white then
        UI.copy("The bot moves first.", 14)
    end
    opponent(option)
    UI.space()
    if Play.paused() then
        UI.copy("Finish the paused game before starting another.", 15)
        UI.command("Resume game", Play.resume, { primary = true })
    else
        UI.command(if option.rated then "Start rated game" else "Start unrated game", Play.start, {
            primary = true,
        })
    end
end
