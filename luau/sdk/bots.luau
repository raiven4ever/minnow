--!strict
local bind = require("./bridge").bind

export type Use = "ALL" | "EVALUATION" | "OPPONENT" | "RECALL" | "ANALYST" | "PLAYER" | "RANDOM"
export type Engine = "STOCKFISH" | "MAIA" | "PATRICIA"
export type Bot = {
    id: string, name: string, engine: string, details: string, preset: number, estimate: number?,
}
export type Draft = {
    id: string, name: string, engine: Engine, level: string, kind: string, budget: string,
    threads: string, hash: string, limits: {[string]: string},
}

local bots = {
    list = bind("bots.list") :: (Use, string, boolean) -> {Bot},
    exists = bind("bots.exists") :: (string) -> boolean,
    get = bind("bots.get") :: (string) -> Bot,
    draft = bind("bots.draft") :: (string) -> Draft,
    error = bind("bots.error") :: (Draft, Use, {[string]: string}) -> string?,
    save = bind("bots.save") :: (Draft, Use, {[string]: string}) -> string,
    deleteError = bind("bots.deleteError") :: (string) -> string?,
    delete = bind("bots.delete") :: (string) -> (),
}

function bots.defaults(engine: Engine): Draft
    local patricia = engine == "PATRICIA"
    local maia = engine == "MAIA"
    return {
        id = "", name = "", engine = engine, kind = "DEPTH",
        level = if maia then "1600" elseif patricia then "21" else "20",
        budget = if maia then "1.0" elseif patricia then "6" else "16",
        threads = "1", hash = if patricia then "32" else "16",
        limits = { DEPTH = if patricia then "6" else "16", TIME = "1000", NODES = "40000" },
    }
end

return bots
