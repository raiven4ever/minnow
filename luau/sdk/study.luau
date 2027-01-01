--!strict
local Surface = require("./board")
local bind = require("./bridge").bind

export type Role = {
    id: string,
    name: string,
    manual: boolean,
    details: string?,
    evaluator: boolean?,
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
    random: boolean,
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

export type Row = {
    id: number, text: string, san: string, white: boolean, fork: boolean, noted: boolean,
    glyph: number, label: string, critical: boolean, value: number?,
}
export type Report = {
    label: string, glyph: string, error: boolean, score: string, text: string, fen: string,
    best: {Surface.Path}, played: {Surface.Path}, targets: {number}, critical: boolean,
}
export type Timeline = {
    rows: {Row}, index: number, id: number, root: number, branches: {{ id: number, text: string }},
    threat: string, threatMove: Surface.Path?,
    marks: {{ from: number, to: number, color: string }},
    comment: string, warning: string, engine: boolean, count: number, depth: number,
    lines: {{score: string, text: string, move: Surface.Path}}, running: boolean, progress: number, report: Report?,
}
type SummarySide = { counts: {[string]: number}, done: number, total: number, accuracy: string }
export type Summary = { white: SummarySide, black: SummarySide, whiteName: string, blackName: string }
type Action = () -> ()

return {
    threats = bind("study.threats") :: Action,
    paste = bind("study.paste") :: (string) -> (),
    book = bind("study.book") :: () -> {{name: string, san: string, uci: string}},
    bookMove = bind("study.bookMove") :: (string) -> (),
    draw = bind("study.draw") :: (number, number, string) -> (),
    tree = bind("study.tree") :: () -> {{depth: number, collapsed: boolean, moves: {{id: number, text: string, comment: string}}}},
    collapse = bind("study.collapse") :: (number) -> (),
    timeline = bind("study.timeline") :: () -> Timeline,
    summary = bind("study.summary") :: () -> Summary,
    jump = bind("study.jump") :: (number) -> (),
    branch = bind("study.branch") :: (boolean) -> (),
    main = bind("study.main") :: Action,
    promoteLine = bind("study.promoteLine") :: (boolean) -> (),
    deleteLine = bind("study.deleteLine") :: Action,
    comment = bind("study.comment") :: (string) -> (),
    glyph = bind("study.glyph") :: (number) -> (),
    flip = bind("study.flip") :: Action,
    engine = bind("study.engine") :: (boolean) -> (),
    lineCount = bind("study.lineCount") :: (number) -> (),
    review = bind("study.review") :: Action,
    stopReview = bind("study.stopReview") :: Action,
    pgn = bind("study.pgn") :: (boolean) -> string,
    addLine = bind("study.addLine") :: (number) -> (),
    fen = bind("study.fen") :: () -> string,
    state = bind("study.state") :: () -> State,
    match = bind("study.match") :: Action,
    answer = bind("study.answer") :: Action,
    origin = bind("study.origin") :: () -> string,
    returnMatch = bind("study.returnMatch") :: Action,
    returnRecall = bind("study.returnRecall") :: Action,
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
    resolve = bind("study.resolve") :: (Options) -> Options,
    profile = bind("study.profile") :: (string) -> Role,
}
