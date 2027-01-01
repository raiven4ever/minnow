--!strict
local Surface = require("./board")
local Library = require("./library")
local bridge = require("./bridge")
local frame = require("./frame")
local bind = bridge.bind

export type Key = "NEW" | "REVIEWS" | "IGNORE" | "NEW_TODAY" | "REVIEWS_TODAY"
    | "LEARN" | "RELEARN" | "LEECH" | "ACTION"
    | "RETENTION" | "MAX" | "MON" | "TUE" | "WED" | "THU" | "FRI" | "SAT" | "SUN"
    | "FRESH" | "MIX" | "INTERDAY" | "SORT"
    | "HOUR" | "AHEAD" | "CAP" | "TIMER" | "STOP" | "AUTO"
    | "PARAMS" | "RESCHEDULE" | "HISTORICAL" | "CUTOFF"
export type Settings = {[Key]: string}
export type Grade = "Again" | "Hard" | "Good" | "Easy"
export type Task = "evaluate" | "optimize" | "simulate"
export type Status = {
    title: string,
    fen: string,
    white: boolean,
    progress: string,
}
export type Card = {
    id: string,
    white: boolean,
    bottom: boolean,
    fen: string,
    title: string,
    new: boolean,
    suspended: boolean,
    leech: boolean,
}
export type Queue = {
    fresh: number,
    due: number,
    learning: number,
    hidden: number,
    first: { fen: string, bottom: boolean }?,
    undo: boolean,
    nextDue: number,
}
export type Review = {
    quality: string, explanation: string,
    unavailable: boolean, pending: boolean, submitted: boolean,
    position: Surface.Position,
    card: string,
    white: boolean,
    bottom: boolean,
    undo: boolean,
    graded: boolean,
    correct: boolean,
    response: string,
    best: string,
    promoting: boolean,
    timer: boolean,
    advance: number,
}

type Field = { label: string, initial: string, choices: {string} }
type Selection = { items: {Library.Item}, bottom: boolean }
type Session = { attempts: number, reviews: number, correct: number, millis: number }
type Event = { date: string, elapsed: number, grade: string }
type Report = { report: string, parameters: string }
type Action = () -> ()

local recall = {
    open = bind("recall.open") :: Action,
    due = bind("recall.due") :: () -> number,
    refresh = bind("recall.refresh") :: Action,
    queue = bind("recall.queue") :: ({string}?) -> Queue,
    members = bind("recall.members") :: () -> {{id: string, origin: string, state: string}},
    cards = bind("recall.cards") :: ({string}?) -> {Card},
    events = bind("recall.events") :: (string) -> {Event},
    sessions = bind("recall.sessions") :: (number) -> {Session},
    caption = bind("recall.caption") :: (string) -> string,
    suspend = bind("recall.suspend") :: (string, boolean) -> (),
    delete = bind("recall.delete") :: (string) -> (),
    review = bind("recall.review") :: () -> Review,
    scope = bind("recall.scope") :: ({string}?) -> (),
    retrySearch = bind("recall.retrySearch") :: Action,
    next = bind("recall.next") :: Action,
    undo = bind("recall.undo") :: Action,
    giveUp = bind("recall.giveUp") :: Action,
    grade = bind("recall.grade") :: (Grade) -> (),
    elapsed = bind("recall.elapsed") :: () -> number,
    tap = bind("recall.tap") :: (number) -> (),
    promote = bind("recall.promote") :: (number) -> (),
    selection = bind("recall.selection") :: () -> Selection,
    position = bind("recall.position") :: ("survival" | "study") -> (),
    prepare = bind("recall.prepare") :: ({string}, boolean) -> (),
    create = bind("recall.create") :: (string, {string}) -> (),
    retry = bind("recall.retry") :: Action,
    status = bind("recall.status") :: () -> Status,
    cancel = bind("recall.cancel") :: Action,
    settings = bind("recall.settings") :: () -> Settings,
    save = bind("recall.save") :: (Settings) -> (),
    field = bind("recall.field") :: (Key) -> Field,
    valid = bind("recall.valid") :: (Settings) -> boolean,
    error = bind("recall.error") :: (Key, string) -> string,
    weights = bind("recall.weights") :: () -> string,
}

function recall.analyze(task: Task, draft: Settings, done: (Report) -> ())
    bridge.call("recall.analyze", task, draft, frame.register(done, true))
end

return recall
