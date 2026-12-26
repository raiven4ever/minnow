--!strict
local Recall = require("@minnow/Recall")

return Recall.overview({
    title = "Recall",
    statistics = "Statistics",
    heading = "Your review queue",
    counts = { "NEW", "LEARNING", "DUE" },
    held = "held by daily limits",

    ready = { title = "Find one move", detail = "Practise both colors from your side." },
    waiting = { title = "Learning", countdown = "Next puzzle in" },
    limited = { title = "Daily limit reached", detail = "Adjust today’s limits in Settings to study more." },
    empty = { title = "Nothing due", detail = "Choose a game or position to add puzzles." },

    actions = { "BROWSE", "UNDO", "PRIMARY" },
    browse = { title = "Browse puzzles", detail = "History, suspension and deletion" },
    undo = "Undo last grade",
    study = "Study now",
    library = "Open library",
})
