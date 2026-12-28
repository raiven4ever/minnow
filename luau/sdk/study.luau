--!strict
local Surface = require("./board")
local bind = require("./bridge").bind

export type Role = {
    id: string,
    name: string,
    depth: number,
    manual: boolean,
    details: string?,
}
export type Options = {
    analyst: Role,
    white: Role,
    black: Role,
    linkWhite: boolean,
    linkBlack: boolean,
}
export type State = {
    position: Surface.Position,
    bottom: boolean,
    white: boolean,
    options: Options,
    evaluation: string,
    notation: string,
    previous: boolean,
    next: boolean,
    error: string,
    blocked: boolean,
    returnLabel: string,
    promoting: boolean,
    survival: boolean,
}

type Action = () -> ()

return {
    fen = bind("study.fen") :: () -> string,
    state = bind("study.state") :: () -> State,
    start = bind("study.start") :: Action,
    inspect = bind("study.inspect") :: Action,
    suspend = bind("study.suspend") :: Action,
    resume = bind("study.resume") :: Action,
    close = bind("study.close") :: Action,
    previous = bind("study.previous") :: Action,
    next = bind("study.next") :: Action,
    first = bind("study.first") :: Action,
    last = bind("study.last") :: Action,
    restore = bind("study.restore") :: Action,
    retry = bind("study.retry") :: Action,
    switchTurn = bind("study.switchTurn") :: Action,
    stopReplies = bind("study.stopReplies") :: Action,
    tap = bind("study.tap") :: (number) -> (),
    promote = bind("study.promote") :: (number) -> (),
    configure = bind("study.configure") :: (Options) -> (),
    change = bind("study.change") :: (Options, boolean, Role, boolean) -> Options,
    changeAnalyst = bind("study.changeAnalyst") :: (Options, Role) -> Options,
    stockfish = bind("study.stockfish") :: (number) -> Role,
    roles = bind("study.roles") :: (boolean, number) -> {Role},
    profile = bind("study.profile") :: (string) -> Role,
}
