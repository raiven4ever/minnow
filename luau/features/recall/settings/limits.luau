--!strict
local Recall = require("@minnow/Recall")

return Recall.section({
    id = "LIMITS",
    hint = "New puzzles count toward reviews by default. Leave today’s fields blank to use daily limits.",
    fields = { "NEW", "REVIEWS", "IGNORE", "NEW_TODAY", "REVIEWS_TODAY" },
})
