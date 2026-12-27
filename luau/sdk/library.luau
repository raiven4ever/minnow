--!strict
local bridge = require("./bridge")
local bind = bridge.bind

export type Item = {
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
    browse = bind("library.browse") :: Action,
    open = bind("library.open") :: (string) -> (),
    leave = bind("library.leave") :: Action,
    closeItem = bind("library.closeItem") :: Action,
    show = bind("library.show") :: (string) -> (),
    current = bind("library.current") :: () -> Item?,
    query = bind("library.query") :: ("all" | "trash" | "games" | "positions" | "folder", string?, string?) -> Ids,
    fetch = bind("library.fetch") :: (Ids) -> {Item},
    folders = bind("library.folders") :: () -> {{ name: string, count: number }},
    trashCount = bind("library.trashCount") :: () -> number,
    preferences = bind("library.preferences") :: () -> Preferences,
    bookmarks = bind("library.bookmarks") :: () -> {Bookmark},
    available = bind("library.available") :: () -> {Bookmark},
    mark = bind("library.mark") :: (Bookmark, boolean, boolean) -> (),
    saveBookmarks = bind("library.saveBookmarks") :: (Preferences, {Bookmark}) -> (),
    newImport = bind("library.newImport") :: (string?) -> (),
    importRequested = bind("library.importRequested") :: () -> boolean,
    input = bind("library.input") :: () -> string?,
    read = bind("library.read") :: (string) -> (),
    clearInput = bind("library.clearInput") :: Action,
    incomplete = bind("library.incomplete") :: (string) -> boolean,
    preview = bind("library.preview") :: (boolean, string) -> { fen: string, white: boolean }?,
    save = bind("library.save") :: (boolean, string, string, string, "check" | "reuse" | "copy") -> (),
    duplicate = bind("library.duplicate") :: () -> Item?,
    create = bind("library.create") :: (string) -> (),
    rename = bind("library.rename") :: (string, string) -> (),
    move = bind("library.move") :: (Ids, string?, string) -> (),
    remove = bind("library.remove") :: (Ids, string) -> (),
    trash = bind("library.trash") :: (Ids) -> (),
    restore = bind("library.restore") :: (Ids) -> (),
    analyze = bind("library.analyze") :: (string) -> (),
    survive = bind("library.survive") :: (string, boolean) -> (),
}

return library
