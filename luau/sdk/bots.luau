--!strict
local bind = require("./bridge").bind

export type Bot = {
    id: string,
    name: string,
    maia: boolean,
    details: string,
    preset: number,
    estimate: number?,
}

export type Draft = {
    name: string,
    maia: boolean,
    level: string,
    budget: string,
}

local bots = {
    saved = bind("bots.saved") :: (boolean) -> {Bot},
    find = bind("bots.find") :: (boolean, string) -> {Bot},
    draft = bind("bots.draft") :: (string) -> Draft,
    valid = bind("bots.valid") :: (Draft) -> boolean,
    save = bind("bots.save") :: (Draft) -> string,
}

function bots.defaults(maia: boolean): Draft
    return {
        name = "",
        maia = maia,
        level = if maia then "1600" else "4",
        budget = if maia then "1.0" else "2500",
    }
end

return bots
