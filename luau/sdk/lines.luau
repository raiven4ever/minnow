--!strict
local bridge = require("./bridge")
local frame = require("./frame")
export type Board = { fen: string, move: string }
export type Choice = { name: string?, fen: string?, line: string?, error: string? }
type Result = { keys: {[string]: string}?, names: {string}?, boards: {Board}?, error: string? }
type Callback = (Result) -> ()
return {
    catalog = function(callback: Callback)
        bridge.call("lines.catalog", frame.register(callback, true))
    end,
    read = function(file: string, pick: boolean, callback: Callback)
        bridge.call("lines.read", frame.register(callback, true), file, pick)
    end,
    game = function(index: number, callback: Callback)
        bridge.call("lines.game", frame.register(callback, true), index)
    end,
    start = bridge.bind("lines.start") :: (string, string) -> Choice,
    opening = bridge.bind("lines.opening") :: (string) -> string,
}
