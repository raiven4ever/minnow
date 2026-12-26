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
    items = bind("library.items") :: () -> {Item},
    folders = bind("library.folders") :: () -> {{ name: string, count: number }},
    trashCount = bind("library.trashCount") :: () -> number,
    description = bind("library.description") :: (string) -> string,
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
    save = bind("library.save") :: (boolean, string, string, string, boolean) -> (),
    duplicate = bind("library.duplicate") :: () -> Item?,
    reuse = bind("library.reuse") :: (string, string) -> (),
    skip = bind("library.skip") :: Action,
    create = bind("library.create") :: (string) -> (),
    rename = bind("library.rename") :: (string, string) -> (),
    copy = bind("library.copy") :: (Ids, string) -> (),
    move = bind("library.move") :: (Ids, string, string) -> (),
    remove = bind("library.remove") :: (Ids, string) -> (),
    trash = bind("library.trash") :: (Ids) -> (),
    restore = bind("library.restore") :: (Ids) -> (),
    analyze = bind("library.analyze") :: (string) -> (),
    survive = bind("library.survive") :: (string, boolean) -> (),
}

function library.sort(items: {Item}, order: string): {Item}
    local sorted = table.clone(items)
    if order == "Name" then
        table.sort(sorted, function(a: Item, b: Item)
            return a.title:lower() < b.title:lower()
        end)
    else
        table.sort(sorted, function(a: Item, b: Item)
            if #a.id ~= #b.id then
                return #a.id > #b.id
            end
            return a.id > b.id
        end)
    end
    return sorted
end

function library.query(kind: "trash" | "games" | "positions" | "folder", order: string?, name: string?): {Item}
    local items = {}
    for _, item in library.items() do
        if item.deleted then
            if kind == "trash" then
                table.insert(items, item)
            end
        elseif kind == "folder" and name and table.find(item.collections, name) then
            table.insert(items, item)
        elseif kind == (if item.game then "games" else "positions") then
            table.insert(items, item)
        end
    end
    return if order then library.sort(items, order) else items
end

return library
