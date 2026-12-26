--!strict
local Recall = require("@minnow/recall")

export type Section = {
    title: string,
    hint: string,
    keys: {Recall.Key},
    lab: boolean?,
}

local sections: {Section} = {
    {
        title = "Daily limits",
        hint = "New puzzles count toward reviews by default. Leave today’s fields blank to use daily limits.",
        keys = { "NEW", "REVIEWS", "IGNORE", "NEW_TODAY", "REVIEWS_TODAY" },
    },
    {
        title = "Learning",
        hint = "Separate steps with spaces, e.g. 1m 10m. Use s, m, h or d. Leave blank for FSRS timing.",
        keys = { "LEARN", "RELEARN", "LEECH", "ACTION" },
    },
    {
        title = "Scheduling",
        hint = "Choose lighter days for future reviews. Some puzzles may still fall on those days.",
        keys = { "RETENTION", "MAX", "MON", "TUE", "WED", "THU", "FRI", "SAT", "SUN" },
    },
    {
        title = "Puzzle order",
        hint = "Due learning steps come first. These options apply to the rest of your queue.",
        keys = { "FRESH", "MIX", "INTERDAY", "SORT" },
    },
    {
        title = "Study preferences",
        hint = "The time limit caps statistics. You can always take longer to solve.",
        keys = { "HOUR", "AHEAD", "CAP", "TIMER", "STOP", "AUTO" },
    },
    {
        title = "Advanced FSRS",
        hint = "FSRS-6 uses 21 weights. Leave blank for defaults. "
            .. "Rescheduling changes saved review dates when you change the model.",
        keys = { "PARAMS", "RESCHEDULE", "HISTORICAL", "CUTOFF" },
        lab = true,
    },
}

return sections
