--!strict
local UI = require("@minnow/ui")
local Editor = require("@minnow/editor")

return function(source: Editor.Source)
    local prev = source.ply > 0
    local more = source.ply < source.last
    local targets = { 0, source.ply - 1, source.ply + 1, source.last }
    UI.steps({ "First", "Prev", "Next", "Last" }, { prev, prev, more, more }, function(index)
        Editor.jump(targets[index])
    end)
end
