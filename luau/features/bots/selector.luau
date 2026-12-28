--!strict
local App = require("@minnow/app")
local UI = require("@minnow/ui")
local Bots = require("@minnow/bots")
local edit = require("./edit")

type Picker = { draft: Bots.Draft?, query: string, calibrated: boolean, page: number }
local function initial(): Picker
    return { query = "", calibrated = false, page = 1 }
end

local function inUse(id: string, refs: {[string]: string}): boolean
    if refs then
        for _, current in refs do
            if id == current then
                return true
            end
        end
    end
    return false
end

local hints: {[string]: string} = {
    EVALUATION = "Survival scoring requires Stockfish at skill 20.",
    RECALL = "New solutions require full-strength Patricia with a depth limit.",
    RANDOM = "Only engines supporting Chess960 are shown.",
    ANALYST = "Full-strength Stockfish gives scores. Other profiles suggest moves.",
}

return function(title: string, use: Bots.Use, current: string?, close: () -> (), choose: (string) -> (),
        extra: (() -> ())?, refs: {[string]: string})
    local picker = App.remember("enginePicker", initial)
    local function finish()
        picker.draft = nil
    end
    local manage = use == "ALL"
    local draft = picker.draft
    if draft then
        edit(draft, use, finish, function(id)
            finish()
            if not manage then
                choose(id)
            end
        end, inUse(draft.id, refs), refs)
        return
    end
    local function add()
        picker.draft = Bots.defaults(if use == "RECALL" then "PATRICIA" else "STOCKFISH")
    end
    App.onBack(close)
    UI.bar(title, close, function()
        UI.link("Add", add)
    end)
    if extra then
        extra()
    end
    if hints[use] then
        UI.copy(hints[use], 15)
    end
    UI.section("Configurations", function()
        if use ~= "RECALL" then
            UI.link(if picker.calibrated then "Saved only" else "Show presets", function()
                picker.calibrated = not picker.calibrated
                picker.page = 1
            end)
        end
    end)
    UI.field("Search configurations", picker.query, function(text)
        picker.query = text
        picker.page = 1
    end, { fill = true, inset = 20 })
    local entries = Bots.list(use, picker.query, picker.calibrated)
    local count = 12
    local pages = math.max(1, math.ceil(#entries / count))
    picker.page = math.min(pages, picker.page)
    for i = 1 + (picker.page - 1) * count, math.min(picker.page * count, #entries) do
        local bot = entries[i]
        local function open()
            local nextDraft = Bots.draft(bot.id)
            if bot.estimate then
                nextDraft.id = ""
                nextDraft.name ..= " copy"
            end
            picker.draft = nextDraft
        end
        local prefix = if bot.preset > 0 then `Level {bot.preset} / ` else ""
        local rating = if bot.estimate then ` / Est. {math.round(bot.estimate)}` else ""
        UI.menu(prefix .. bot.name, function()
            if manage then open() else choose(bot.id) end
        end, {
            detail = bot.details .. rating,
            value = if manage then (if bot.estimate then "Copy" else "Edit")
                elseif current == bot.id then "Selected" else "",
        })
        if not manage then
            UI.link((if bot.estimate then "Duplicate " else "Edit ") .. bot.name, open)
        end
    end
    if #entries == 0 then
        UI.copy("No compatible configurations found.", 15)
    elseif pages > 1 then
        UI.steps({ "Previous", `{picker.page} / {pages}`, "Next" },
            { picker.page > 1, false, picker.page < pages }, function(index)
                picker.page += index - 2
            end)
    end
    UI.command("Add configuration", add)
end
