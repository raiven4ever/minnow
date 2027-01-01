--!strict
local App = require("@minnow/app")
local Editor = require("@minnow/editor")
local Recall = require("@minnow/recall")
local Library = require("@minnow/library")
local Study = require("@minnow/study")

local Survival = require("@minnow/survival")

local function browse()
    if App.sessions().study then
        Study.suspend()
    else
        Survival.suspend()
    end
    Library.load()
end

local function newImport(path: string?)
    Library.queueImport(path)
    browse()
end

local function leaveLibrary()
    local state = App.sessions()
    if state.suspended then
        Library.close()
        Study.resume()
    elseif state.saved then
        Survival.restore()
    else
        App.refresh()
    end
end

local function leaveStudy()
    local state = App.sessions()
    local origin = Study.origin()
    Study.close()
    if origin == "match" then
        Study.returnMatch()
    elseif origin == "recall" then
        Study.returnRecall()
    elseif state.item then
        Library.open(state.item)
    elseif state.playing then
        Survival.resume()
    else
        App.refresh()
    end
end

local function cancelBatch()
    Recall.cancel()
    local state = App.sessions()
    if state.study and not state.suspended then
        Study.resume()
    elseif state.library then
        Library.resume()
    elseif state.playing then
        Survival.resume()
    else
        App.refresh()
    end
end

local function transition(tag: string): boolean
    if tag == "launch" then
        local launch = App.launch()
        if launch.playing then
            Survival.restoreLaunch()
        elseif not launch.restored and launch.shared then
            Survival.readShare()
        else
            App.refresh()
        end
    elseif tag == "finished" then
        App.refreshWithMessage(App.status().message)
    else
        return false
    end
    return true
end

local destinations: {[string]: App.Page} = {
    dashboard = "home",
    catalog = "library",
    attempt = "survival",
    pgn = "choose",
    import_progress = "importing",
    analysis = "study",
    initializing = "modes",
    options_updated = "match",
    match_started = "game",
    draft_loaded = "editor",
    line_selected = "line",
    deck_loaded = "deck",
    card_drawn = "review",
    batch_selected = "add",
    enrollment_started = "prepare",
    card_changed = "history",
}

local function resolve(tag: string, previous: string): string
    if tag == "none" then
        return previous
    end
    return destinations[tag] or tag
end

local parents: {[string]: App.Page} = {
    modeSettings = "modes",
    weakest = "material",
    match = "modes",
    custom = "modes",
    material = "modes",
    openings = "modes",
    editor = "custom",
    bots = "match",
    favorites = "openings",
}

local function back()
    local page = App.page()
    local parent = parents[page]
    if parent then
        App.go(parent)
    elseif page == "line" then
        App.go(if Editor.source().opening then "openings" else "custom")
    elseif page == "history" or page == "review" or page == "stats" then
        Recall.refresh()
    elseif page == "add" or page == "prepare" then
        cancelBatch()
    elseif page == "study" then
        leaveStudy()
    elseif page == "library" then
        leaveLibrary()
    else
        App.refresh()
    end
end

local function shortcuts()
    if App.page() == "home" then
        App.onSync(App.refresh)
        App.shortcut("open", function()
            App.pickFile(newImport)
        end)
        App.onDrop(newImport)
    elseif App.page() == "study" then
        App.shortcut("left", Study.previous)
        App.shortcut("right", Study.next)
        App.shortcut("up", Study.first)
        App.shortcut("down", Study.last)
    end
end

return {
    transition = transition,
    resolve = resolve,
    back = back,
    shortcuts = shortcuts,
    browse = browse,
    leaveLibrary = leaveLibrary,
    newImport = newImport,
}
