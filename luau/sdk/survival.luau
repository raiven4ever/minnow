--!strict
local Surface = require("./board")
local bind = require("./bridge").bind

type Players = { identified: boolean?, saved: string?, white: string, black: string }
type Progress = { player: string, done: number, total: number }
export type Entry = { id: string, title: string, white: boolean, pending: number }
export type Session = {
    id: string,
    lastInGame: boolean,
    loop: boolean,
    position: Surface.Position,
    status: string,
    history: string,
    phase: string,
    streak: number,
    target: number,
    limit: string,
    opponent: string,
    grading: boolean,
    promoting: boolean,
    grade: string?,
    attempted: string?,
    accuracy: number,
    recommendation: string?,
    outcome: string?,
    white: boolean,
    check: boolean,
    checking: boolean,
    retry: boolean,
    remaining: number,
    source: string?,
}

return {
    restoreLaunch = bind("survival.restoreLaunch") :: () -> (),
    readShare = bind("survival.readShare") :: () -> (),
    queue = bind("survival.queue") :: () -> (),
    remove = bind("survival.remove") :: (string) -> (),
    entries = bind("survival.entries") :: () -> {Entry},
    replay = bind("survival.replay") :: (boolean) -> (),
    done = bind("survival.done") :: () -> (),
    start = bind("survival.start") :: () -> (),
    import = bind("survival.import") :: (string) -> (),
    players = bind("survival.players") :: () -> Players,
    progress = bind("survival.progress") :: () -> Progress,
    analyze = bind("survival.analyze") :: (boolean, boolean) -> (),
    session = bind("survival.session") :: () -> Session,
    tap = bind("survival.tap") :: (number) -> (),
    promote = bind("survival.promote") :: (number) -> (),
    restart = bind("survival.restart") :: () -> (),
    next = bind("survival.next") :: () -> (),
    suspend = bind("survival.suspend") :: () -> (),
    restore = bind("survival.restore") :: () -> (),
    resume = bind("survival.resume") :: () -> (),
    retry = bind("survival.retry") :: () -> (),
}
