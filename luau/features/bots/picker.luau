--!strict
local App = require("@minnow/app")
local UI = require("@minnow/ui")
local Play = require("@minnow/play")
local selector = require("./selector")

return function()
    local option = Play.option()
    local function choose(id: string?)
        Play.configure(id, option.side, true)
    end
    selector("Opponent", if option.random then "RANDOM" else "PLAYER",
        if option.automatic then nil else option.opponent.id, function() App.go("match") end, choose, function()
            UI.section(`{option.title}  /  {math.round(option.rating)} Minnow Elo`)
            UI.menu("Automatic", function()
                choose(nil)
            end, { detail = "Nearest compatible estimate", value = if option.automatic then "Selected" else "" })
        end, { selected = option.opponent.id })
end
