--!strict
local UI = require("@minnow/ui")
local Play = require("@minnow/play")

local sides: {Play.Side} = { "white", "black", "random" }

return function(side: Play.Side, choose: (Play.Side) -> ())
    UI.choices({ "Play White", "Play Black", "Random" }, table.find(sides, side) or 3, function(index)
        choose(sides[index])
    end)
end
