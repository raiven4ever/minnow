--!strict
local Surface = require("./board")
local bridge = require("./bridge")
local bind = bridge.bind
local frame = require("./frame")

type Players = { raw: string, identified: boolean?, saved: string?, white: string, black: string }
type Progress = { player: string, done: number, total: number }
export type Entry = { id: string, title: string, white: boolean, pending: number, target: string }
export type Session = {
    coaching: { label: string, text: string }?,
    id: string,
    lastInGame: boolean,
    objective: string?,
    recall: string,
    success: boolean,
    loop: boolean,
    position: Surface.Position,
    status: string,
    history: string,
    phase: string,
    streak: number,
    target: string,
    left: string,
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

export type Config = {
    source: string, color: string, advantage: string, white: string, black: string,
    position: string, specific: string, preference: string, collection: string, link: string, method: string,
    strategy: string, inherit: boolean, grades: {[string]: boolean}, half: string, exclude: string,
    generate: boolean, charging: boolean,
}

return {
    configured = function(phase: string, values: Config, accepted: () -> ())
        bridge.call("training.configured", phase, values, frame.register(accepted, true))
    end,
    open = bind("training.open") :: () -> (),
    menu = bind("training.menu") :: () -> { saved: {string}, pending: number },
    opening = bind("training.opening") :: (string, string) -> (),
    startPhase = bind("training.start") :: (string, string) -> (),
    resumePhase = bind("training.resume") :: (string) -> (),
    repeatPhase = bind("training.repeat") :: (boolean) -> (),
    discard = bind("training.discard") :: (string) -> (),
    pool = bind("training.pool") :: (string, string, string) -> (),
    collection = bind("training.collection") :: () -> {
        name: string, locked: boolean, message: string, generating: boolean,
        entries: {{ key: string, fen: string, origin: string, wins: number, failures: number, score: number }},
    },
    restoreLaunch = bind("survival.restoreLaunch") :: () -> (),
    readShare = bind("survival.readShare") :: () -> (),
    queue = bind("survival.queue") :: () -> (),
    remove = bind("survival.remove") :: (string) -> (),
    savedPhases = bind("survival.savedPhases") :: () -> {string},
    entries = bind("survival.entries") :: () -> {Entry},
    replay = bind("survival.replay") :: (boolean) -> (),
    done = bind("survival.done") :: () -> (),
    start = bind("survival.start") :: () -> (),
    import = bind("survival.import") :: (string) -> (),
    players = bind("survival.players") :: () -> Players,
    progress = bind("survival.progress") :: () -> Progress,
    analyze = bind("survival.analyze") :: (boolean, string) -> (),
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
