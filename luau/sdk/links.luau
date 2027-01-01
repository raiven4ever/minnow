--!strict
local bridge = require("./bridge")
local frame = require("./frame")
export type Link = {
    id: string, name: string, kind: string, address: string, updated: number, status: string, hours: number,
    count: number, busy: boolean,
}
export type Request = {
    id: string, action: string, game: string, kind: string, name: string, address: string, branch: string, folder: string,
    recursive: boolean, hours: number, hidden: boolean, query: string, order: string, filter: string, offset: number,
}
export type Row = { id: string, title: string, description: string, game: boolean, fen: string, raw: string }
type Result = { links: {Link}, id: string, rows: {Row}, busy: boolean, error: string? }
return {
    open = bridge.bind("links.open") :: (string, boolean) -> (),
    read = function(request: Request, callback: (Result) -> ())
        bridge.call("links.read", request, frame.register(callback, true))
    end,
}
