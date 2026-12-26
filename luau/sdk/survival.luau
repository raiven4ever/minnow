--!strict
local bind = require("./bridge").bind

type Players = { saved: string?, white: string, black: string }
type Progress = { player: string, done: number, total: number }
type Action = "restart" | "next" | "library" | "home" | "retryAnalysis" | "retryMaia"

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
    action: Action?,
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
    perform = bind("survival.perform") :: (Action) -> (),
    leave = bind("survival.leave") :: () -> (),
}
