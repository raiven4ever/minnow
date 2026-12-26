--!strict
local Library = require("./library")
local Play = require("./play")
local bind = require("./bridge").bind

export type Source = {
    opening: boolean,
    name: string,
    last: number,
    ply: number,
    move: string,
    moves: string,
    link: Library.Bookmark,
    variation: string,
    choices: {{ name: string, key: string }},
}

export type Board = {
    tool: string,
    fen: string,
    white: boolean,
    rights: string,
    problem: string,
}

type Action = () -> ()
type Destination = "save" | "replace" | "analyze" | "survive" | "edit"

return {
    source = bind("editor.source") :: () -> Source,
    board = bind("editor.board") :: () -> Board,
    fresh = bind("editor.fresh") :: Action,
    fromStudy = bind("editor.fromStudy") :: Action,
    load = bind("editor.load") :: (string) -> (),
    tap = bind("editor.tap") :: (number) -> (),
    tool = bind("editor.tool") :: (string) -> (),
    flip = bind("editor.flip") :: Action,
    clear = bind("editor.clear") :: Action,
    reset = bind("editor.reset") :: Action,
    turn = bind("editor.turn") :: Action,
    toggle = bind("editor.toggle") :: (string) -> (),
    jump = bind("editor.jump") :: (number) -> (),
    select = bind("editor.select") :: (string) -> (),
    play = bind("editor.play") :: (Play.Side, boolean) -> (),
    use = bind("editor.use") :: (Destination, string?) -> (),
}
