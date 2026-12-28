--!strict
local Surface = require("./board")
local Library = require("./library")
local Play = require("./play")
local bridge = require("./bridge")
local frame = require("./frame")
local bind = bridge.bind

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
    position: Surface.Position,
    tool: string,
    fen: string,
    white: boolean,
    rights: string,
    problem: string,
}

type Action = () -> ()

return {
    source = bind("editor.source") :: () -> Source,
    board = bind("editor.board") :: () -> Board,
    fresh = bind("editor.fresh") :: (string?) -> (),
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
    play = bind("editor.play") :: (Play.Side) -> boolean,
    edit = bind("editor.edit") :: Action,
    analyze = bind("editor.analyze") :: Action,
    survive = bind("editor.survive") :: Action,
    save = function(title: string, replace: boolean, saved: (string) -> ())
        bridge.call("editor.save", title, replace, frame.register(saved, true))
    end,
}
