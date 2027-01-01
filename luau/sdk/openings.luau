--!strict
local bridge = require("./bridge")
export type Line = { eco: string, name: string, family: string, moves: string, fen: string, phase: string }
return {
    search = bridge.bind("openings.search") :: (string, string, boolean, number, {[string]: boolean}) -> {Line},
}
