--!strict
local UI = require("@minnow/ui")
local Study = require("@minnow/study")
local selector = require("../bots/selector")

return function(name: string, current: Study.Role, options: Study.Options, random: boolean,
        close: () -> (), save: (Study.Role) -> ())
    local analyst = name == "Analyst"
    local function human()
        UI.menu("Human", function()
            save({ id = "", name = "Human", manual = true })
        end, { value = if current.manual then "Selected" else "" })
    end
    selector(name, if random then "RANDOM" elseif analyst then "ANALYST" else "PLAYER",
        current.id, close, function(id)
            save(Study.profile(id))
        end, if analyst then nil else human,
        { analyst = options.analyst.id, white = options.white.id, black = options.black.id })
end
