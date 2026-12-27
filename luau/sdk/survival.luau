--!strict
local bind = require("./bridge").bind

type Players = { saved: string?, white: string, black: string }
type Progress = { player: string, done: number, total: number }
export type Session = {
    status: string,
    history: string,
    phase: string,
    streak: number,
    target: number,
    limit: string,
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
    retry = bind("survival.retry") :: () -> (),
}
