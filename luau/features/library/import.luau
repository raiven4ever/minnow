--!strict
local Board = require("@minnow/board")
local App = require("@minnow/app")
local UI = require("@minnow/ui")
local Library = require("@minnow/library")
local Identities = require("./identities")
local Browser = require("./browser")

type Draft = {
    game: boolean,
    title: string,
    folder: string,
    raw: string,
    expanded: boolean,
    override: string,
}

local function duplicate(item: Library.Item, draft: Draft, cancel: () -> ())
    local kind = if item.game then "game" else "position"
    UI.bar(`Duplicate {kind}`, cancel)
    UI.preview(Board.still(item.fen), 190)
    UI.title("Already in your library")
    UI.copy(item.title .. "  ·  " .. item.description, 15)
    UI.flex()
    UI.notice(if item.game then "Both games start alike and have the same moves. Notes and variations may differ."
        else "Both positions match, even if the move number differs.")
    UI.flex()
    UI.copy("Reuse keeps the original sources and your progress. Keep both starts a new record.", 16)
    UI.flex()
    UI.command(`Reuse existing {kind}`, function()
        Library.save(draft.game, draft.raw, draft.title, draft.folder, "reuse", draft.override)
    end, { primary = true, enabled = not App.status().busy })
    UI.command("Keep both", function()
        Library.save(draft.game, draft.raw, draft.title, draft.folder, "copy", draft.override)
    end, { enabled = not App.status().busy })
    UI.link("Skip import", cancel, not App.status().busy)
end

local function collections(draft: Draft)
    UI.menu("Save in", function()
        draft.expanded = not draft.expanded
    end, { detail = "Collection", value = if draft.folder == "" then "Library" else draft.folder })
    if not draft.expanded then
        return
    end
    UI.field("Name (optional)", draft.title, function(title)
        draft.title = title
    end, { fill = true, inset = 20 })
    local function choose(name: string)
        draft.folder = name
        draft.expanded = false
    end
    UI.link("Library only", function()
        choose("")
    end)
    for _, folder in Library.folders() do
        UI.link(folder.name, function()
            choose(folder.name)
        end)
    end
    UI.link("New collection", function()
        UI.prompt("New collection", "", function(name)
            Library.create(name)
            choose(name)
        end)
    end)
end

local function file(draft: Draft, incomplete: boolean)
    local format = if draft.game then "PGN" else "FEN"
    UI.section(`Paste {format}`, function()
        UI.link("Choose file", function()
            App.pickFile(Library.read)
        end)
    end)
    UI.field(format, draft.raw, function(text)
        draft.raw = text
        if App.status().message ~= "" then
            Library.clearInput()
        end
    end, { error = incomplete, fill = true, multiline = true, inset = 20, minLines = 3, maxLines = 6 })
    local preview = Library.preview(draft.game, draft.raw)
    if preview then
        UI.preview(Board.still(preview.fen), 192)
        UI.copy(if preview.white then "White to move" else "Black to move", 15)
    end
end

return function(browser: Browser.Browser)
    local draft = App.remember("import", function(): Draft
        return { game = browser.tab ~= "Positions", folder = browser.folder, raw = "", title = "", expanded = false, override = "" }
    end)
    local function cancel()
        if not App.status().busy then
            browser.importing = false
            Library.closeItem()
        end
    end
    App.onBack(cancel)
    local match = Library.duplicate()
    if match then
        duplicate(match, draft, cancel)
        return
    end
    local incoming = Library.input()
    if incoming then
        draft.raw = incoming
        Library.clearInput()
    end
    local incomplete = not draft.game and draft.raw:find("%S") ~= nil and Library.incomplete(draft.raw)
    UI.bar(if incomplete then "Import position" else "Import", cancel)
    UI.choices({ "Game · PGN", "Position · FEN" }, if draft.game then 1 else 2, function(index)
        draft.game = index == 1
        if App.status().message ~= "" then
            Library.clearInput()
        end
    end)
    file(draft, incomplete)
    local remember: () -> () = function() end
    if draft.game and draft.raw ~= "" then
        local _, apply, chosen = Identities.choose(draft.raw, nil)
        draft.override = chosen
        remember = apply
    end
    if incomplete then
        UI.notice("Include the side to move, castling rights, en passant target and both counters.",
            "Incomplete FEN", true)
    else
        if App.status().message ~= "" then
            UI.notice(App.status().message, nil, true)
        end
        collections(draft)
    end
    UI.flex()
    if not incomplete then
        UI.copy("Saving leaves your review queue unchanged.", 14)
    end
    UI.command(if draft.game then "Save game" else "Save position", function()
        remember()
        Library.save(draft.game, draft.raw, draft.title, draft.folder, "check", if draft.game then draft.override else "")
    end, { primary = true, enabled = not incomplete and not App.status().busy and draft.raw:find("%S") ~= nil })
end
