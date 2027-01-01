--!strict
local bridge = require("./bridge")
local bind = bridge.bind
local frame = require("./frame")

export type Item = {
    side: string, result: string,
    id: string,
    title: string,
    deleted: boolean,
    game: boolean,
    collections: {string},
    raw: string,
    description: string,
    fen: string,
}

export type Bookmark = {
    item: string,
    ply: number,
    line: string,
    opening: boolean,
    favorite: boolean,
    pinned: boolean,
    title: string,
    fen: string,
    game: boolean,
    label: string,
}

type Preferences = { manual: boolean, recent: boolean }
type Action = () -> ()
type Ids = {string}

local library = {
    open = bind("library.open") :: (string) -> (),
    load = bind("library.load") :: Action,
    resume = bind("library.resume") :: Action,
    close = bind("library.close") :: Action,
    closeItem = bind("library.closeItem") :: Action,
    show = bind("library.show") :: (string) -> (),
    current = bind("library.current") :: () -> Item?,
    query = function(kind: "all" | "trash" | "games" | "positions" | "folder", order: string?, folder: string?, filter: string?, text: string?): Ids
        local ids: string = bridge.call("library.query", kind, order, folder, filter, text)
        return if ids == "" then {} else string.split(ids, ",")
    end,
    fetch = bind("library.fetch") :: (Ids) -> {Item},
    folders = bind("library.folders") :: () -> {{ name: string, count: number }},
    trashCount = bind("library.trashCount") :: () -> number,
    preferences = bind("library.preferences") :: () -> Preferences,
    bookmarks = bind("library.bookmarks") :: () -> {Bookmark},
    available = bind("library.available") :: () -> {Bookmark},
    mark = bind("library.mark") :: (Bookmark, boolean, boolean) -> (),
    saveBookmarks = function(preferences: Preferences, links: {Bookmark}, saved: Action)
        bridge.call("library.saveBookmarks", preferences, links, frame.register(saved, true))
    end,
    queueImport = bind("library.queueImport") :: (string?) -> (),
    importRequested = bind("library.importRequested") :: () -> boolean,
    input = bind("library.input") :: () -> string?,
    read = bind("library.read") :: (string) -> (),
    clearInput = bind("library.clearInput") :: Action,
    incomplete = bind("library.incomplete") :: (string) -> boolean,
    preview = bind("library.preview") :: (boolean, string) -> { fen: string, white: boolean }?,
    save = bind("library.save") :: (boolean, string, string, string, "check" | "reuse" | "copy", string) -> (),
    duplicate = bind("library.duplicate") :: () -> Item?,
    create = bind("library.create") :: (string) -> (),
    rename = bind("library.rename") :: (string, string) -> (),
    move = bind("library.move") :: (Ids, string?, string) -> (),
    remove = bind("library.remove") :: (Ids, string) -> (),
    trash = bind("library.trash") :: (Ids) -> (),
    restore = bind("library.restore") :: (Ids) -> (),
    analyze = bind("library.analyze") :: (string) -> (),
    setup = bind("library.setup") :: (string) -> {[string]: string},
    survive = bind("library.survive") :: (string, string, string) -> (),
}

return library
