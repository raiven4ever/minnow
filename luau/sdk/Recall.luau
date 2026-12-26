--!strict
-- The SDK emits a bounded sequence of single-line tokens for the Java reader.
local function encode(tokens: {string}): string
    for _, token in tokens do
        assert(#token > 0 and not token:find("%c"), "expected nonempty single-line text")
    end
    return table.concat(tokens, "\n")
end

export type Field = "NEW" | "REVIEWS" | "IGNORE" | "NEW_TODAY" | "REVIEWS_TODAY"
    | "LEARN" | "RELEARN" | "LEECH" | "ACTION"
    | "RETENTION" | "MAX" | "MON" | "TUE" | "WED" | "THU" | "FRI" | "SAT" | "SUN"
    | "FRESH" | "MIX" | "INTERDAY" | "SORT"
    | "HOUR" | "AHEAD" | "CAP" | "TIMER" | "STOP" | "AUTO"
    | "PARAMS" | "RESCHEDULE" | "HISTORICAL" | "CUTOFF"

type Section = {
    id: "LIMITS" | "LEARNING" | "SCHEDULE" | "ORDER" | "STUDY" | "ADVANCED",
    hint: string,
    fields: {Field},
}

local function section(value: Section): string
    local tokens: {string} = { "section", value.id, value.hint }
    for _, field in value.fields do
        table.insert(tokens, field)
    end
    return encode(tokens)
end

type Overview = {
    title: string,
    statistics: string,
    heading: string,
    counts: {"NEW" | "LEARNING" | "DUE"},
    held: string,
    ready: {title: string, detail: string},
    waiting: {title: string, countdown: string},
    limited: {title: string, detail: string},
    empty: {title: string, detail: string},
    actions: {"BROWSE" | "UNDO" | "PRIMARY"},
    browse: {title: string, detail: string},
    undo: string,
    study: string,
    library: string,
}

local function overview(value: Overview): string
    assert(#value.counts == 3 and #value.actions == 3, "expected three counts and three actions")
    return encode({
        "overview", value.title, value.statistics, value.heading,
        value.counts[1], value.counts[2], value.counts[3], value.held,
        value.ready.title, value.ready.detail, value.waiting.title, value.waiting.countdown,
        value.limited.title, value.limited.detail, value.empty.title, value.empty.detail,
        value.actions[1], value.actions[2], value.actions[3],
        value.browse.title, value.browse.detail, value.undo, value.study, value.library,
    })
end

return table.freeze({section = section, overview = overview})
