--!strict
local App = require("@minnow/app")
local UI = require("@minnow/ui")
local Recall = require("@minnow/recall")
local sections = require("./sections")
local lab = require("./lab")

type Dialog = {
    draft: Recall.Settings,
    before: Recall.Settings,
    section: sections.Section?,
}

local function field(key: Recall.Key, draft: Recall.Settings)
    local option = Recall.field(key)
    local value = draft[key]
    local function change(nextValue: string)
        draft[key] = nextValue
    end
    if #option.choices > 0 then
        UI.dropdown(option.label, value, option.choices, change, 0)
    else
        local issue = Recall.error(key, value)
        UI.field(option.label, value, change, { fill = true, multiline = key == "PARAMS", error = issue ~= "" })
        if issue ~= "" then
            UI.text(issue, { color = "error" })
        end
    end
end

local function fields(section: sections.Section, draft: Recall.Settings)
    UI.text(section.hint, { style = "bodyMedium" })
    for _, key in section.keys do
        field(key, draft)
    end
    if section.lab then
        lab(draft)
    end
    UI.link("Reset section", function()
        for _, key in section.keys do
            draft[key] = Recall.field(key).initial
        end
    end)
end

local function categories(dialog: Dialog)
    for _, section in sections do
        UI.disclosure(section.title, function()
            dialog.before = table.clone(dialog.draft)
            dialog.section = section
        end)
        UI.divider()
    end
end

return function()
    local state = App.remember("settings", function()
        return { dialog = nil :: Dialog? }
    end)
    UI.link("Settings", function()
        local draft = Recall.settings()
        state.dialog = { draft = draft, before = draft }
    end, not App.status().busy)
    local dialog = state.dialog
    if not dialog then
        return
    end
    local section = dialog.section
    local function back()
        if App.status().busy then
            return
        end
        if section then
            dialog.draft = dialog.before
            dialog.section = nil
        else
            state.dialog = nil
        end
    end
    local function submit()
        if section then
            dialog.section = nil
        else
            Recall.save(dialog.draft)
            state.dialog = nil
        end
    end
    UI.dialog(if section then section.title else "Recall settings", back, function()
        if section then
            fields(section, dialog.draft)
        else
            categories(dialog)
        end
    end, {
        spacing = 8,
        cancel = if section then "Back" else "Cancel",
        confirm = if section then "Done" else "Save",
        enabled = not App.status().busy and Recall.valid(dialog.draft),
        dismissible = not App.status().busy,
        submit = submit,
    })
end
