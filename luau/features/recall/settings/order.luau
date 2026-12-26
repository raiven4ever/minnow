--!strict
local Recall = require("@minnow/Recall")

return Recall.section({
    id = "ORDER",
    hint = "Due learning steps come first. These options apply to the rest of your queue.",
    fields = { "FRESH", "MIX", "INTERDAY", "SORT" },
})
