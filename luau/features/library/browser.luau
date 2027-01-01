--!strict
local Navigation = require("../navigation")
local App = require("@minnow/app")
local Library = require("@minnow/library")

export type View = {
    layout: string,
    order: string,
}

export type Browser = {
    linked: boolean,
    filter: string, query: string,
    tab: string,
    folder: string,
    trash: boolean,
    selecting: boolean, actions: boolean,
    selected: {string},
    clip: {string},
    source: string,
    replay: string,
    preview: string,
    views: {[string]: View},
    importing: boolean,
    sorting: boolean,
}

local function initial(): Browser
    return {
        linked = false, filter = "", query = "",
        tab = "Games",
        folder = "",
        trash = false,
        selecting = false, actions = false,
        selected = {},
        clip = {},
        source = "",
        replay = "All visible",
        preview = "",
        views = {},
        importing = false,
        sorting = false,
    }
end

local function get(): Browser
    return App.persist("library", initial)
end

local function view(browser: Browser): View
    return browser.views[browser.folder] or { layout = "Details", order = "Added" }
end

local function root(browser: Browser): boolean
    return not browser.trash and browser.folder == ""
end

local function clear(browser: Browser)
    browser.actions = false
    browser.selected = {}
    browser.selecting = false
end

local function leave(browser: Browser)
    if browser.selecting then
        clear(browser)
    elseif not root(browser) then
        browser.folder = ""
        browser.trash = false
    else
        Navigation.leaveLibrary()
    end
end

local function toggle(browser: Browser, id: string)
    browser.selecting = true
    local index = table.find(browser.selected, id)
    if index then
        table.remove(browser.selected, index)
    else
        table.insert(browser.selected, id)
    end
end

local function copy(browser: Browser, cut: boolean)
    browser.clip = browser.selected
    browser.source = if cut then browser.folder else ""
    clear(browser)
    browser.folder = ""
    browser.tab = "Collections"
end

local function entries(browser: Browser, sort: string?): {string}
    if browser.trash then
        return Library.query("trash")
    end
    local order = sort or view(browser).order
    if browser.folder ~= "" then
        return Library.query("folder", order, browser.folder, browser.filter, browser.query)
    elseif browser.tab == "Collections" then
        return {}
    end
    if browser.tab == "Games" then return Library.query("games", order, nil, browser.filter, browser.query) end
    return Library.query("positions", order)
end

return {
    get = get,
    view = view,
    root = root,
    leave = leave,
    clear = clear,
    toggle = toggle,
    copy = copy,
    entries = entries,
}
