--!strict
local App = require("@minnow/app")
local UI = require("@minnow/ui")
local Bots = require("@minnow/bots")

local function family(draft: Bots.Draft, use: Bots.Use)
    local engines: {Bots.Engine} = { "STOCKFISH", "PATRICIA" }
    local labels = { "Stockfish", "Patricia" }
    if use == "EVALUATION" then
        UI.menu("Engine", nil, { value = "Stockfish 19" })
        return
    end
    if use ~= "RANDOM" and use ~= "RECALL" then
        engines[3] = "MAIA"
        table.insert(labels, "Maia 3")
    end
    UI.section("Engine")
    UI.choices(labels, table.find(engines, draft.engine) or 1, function(index)
        if engines[index] == draft.engine then
            return
        end
        local nextDraft = Bots.defaults(engines[index])
        draft.engine, draft.level, draft.budget = nextDraft.engine, nextDraft.level, nextDraft.budget
        draft.kind, draft.threads, draft.hash = nextDraft.kind, nextDraft.threads, nextDraft.hash
        draft.limits = nextDraft.limits
    end)
end

local function parameters(draft: Bots.Draft, use: Bots.Use)
    UI.column(function()
        if draft.engine == "MAIA" then
            UI.field("Maia Elo (800 to 2400)", draft.level, function(value)
                draft.level = value
            end, { fill = true, inset = 20 })
            UI.field("Temperature (above 0 to 2)", draft.budget, function(value)
                draft.budget = value
            end, { fill = true, inset = 20 })
            return
        end
        local patricia = draft.engine == "PATRICIA"
        if use == "EVALUATION" then
            UI.text("Full strength required for scoring")
        else
            UI.field(if patricia then "Skill (1 to 21)" else "Skill (0 to 20)", draft.level, function(value)
                draft.level = value
            end, { fill = true, inset = 20 })
        end
        do
            local kinds = { "DEPTH", "TIME", "NODES" }
            UI.choices({ "Depth", "Time", "Nodes" }, table.find(kinds, draft.kind) or 1, function(index)
                draft.limits[draft.kind] = draft.budget
                draft.kind = kinds[index]
                draft.budget = draft.limits[draft.kind]
            end)
        end
        local label = if draft.kind == "TIME" then "Time (ms)" elseif draft.kind == "NODES" then "Nodes" else "Depth"
        UI.field(label, draft.budget, function(value)
            draft.budget = value
        end, { fill = true, inset = 20 })
        UI.field("Threads (1 to 8)", draft.threads, function(value)
            draft.threads = value
        end, { fill = true, inset = 20 })
        UI.field("Hash (1 to 256 MB)", draft.hash, function(value)
            draft.hash = value
        end, { fill = true, inset = 20 })
    end, 10)
end

return function(draft: Bots.Draft, use: Bots.Use, back: () -> (), saved: (string) -> (), protected: boolean, refs: {[string]: string})
    App.onBack(back)
    local issue = Bots.error(draft, use, refs)
    local function save()
        saved(Bots.save(draft, use, refs))
    end
    UI.bar(if draft.id == "" then "New configuration" else "Edit configuration", back)
    UI.field("Name", draft.name, function(value)
        draft.name = value
    end, { inset = 20, fill = true })
    family(draft, use)
    parameters(draft, use)
    if issue and draft.name ~= "" then
        UI.copy(issue, 15, "error")
    end
    UI.command("Save configuration", save, { primary = true, enabled = issue == nil })
    if draft.id == "" then
        UI.copy("Custom configurations are unrated.", 15)
        return
    end
    UI.notice("Saving updates this configuration everywhere it is used. Duplicate it for independent settings.")
    UI.command("Duplicate configuration", function()
        draft.id = ""
        draft.name ..= " copy"
    end)
    local warning = Bots.deleteError(draft.id)
    if protected and not warning then
        warning = "Select another configuration first."
    end
    if warning then
        UI.copy(warning, 15)
    end
    local dialog = App.remember("deleteEngine", function()
        return { open = false }
    end)
    UI.command("Delete configuration", function()
        dialog.open = true
    end, { enabled = warning == nil })
    if dialog.open then
        local function close()
            dialog.open = false
        end
        UI.dialog("Delete configuration?", close, function()
            UI.text(draft.name)
        end, {
            confirm = "Delete", cancel = "Cancel",
            submit = function()
                Bots.delete(draft.id)
                close()
                back()
            end,
        })
    end
end
