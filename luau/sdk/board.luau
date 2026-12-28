--!strict
local bridge = require("./bridge")
local frame = require("./frame")

export type Path = { from: number, to: number, uci: string? }
export type Position = {
    pieces: string?,
    fen: string?,
    bottom: boolean?,
    selected: number?,
    targets: {number}?,
    last: Path?,
    check: number?,
    arrow: Path?,
}
export type Analysis = {
    fen: string, pieces: string, white: boolean, check: number?, last: Path?, moves: {Path},
}
export type Brush = { color: number, width: number?, opacity: number? }
export type Mark = {
    kind: "arrow" | "ring" | "square" | "dot" | "label" | "piece" | "line" | "explode",
    from: number, to: number?, text: string?, brush: Brush?, scale: number?, token: string?,
}
export type Layer = { plane: "under" | "over", marks: {Mark} }
export type Theme = {
    light: number?, dark: number?, selected: number?, legal: number?, last: number?, check: number?,
    whitePiece: number?, blackPiece: number?, rim: number?, pieceScale: number?,
    coordinates: "none" | "edges" | "all"?, ranksRight: boolean?,
}
export type Input = {
    from: number, to: number, piece: string, captured: string, holdMs: number,
    control: boolean, shift: boolean, secondary: boolean,
}
export type Options = {
    theme: Theme?, layers: {Layer}?, slideMs: number?, showTargets: boolean?, showLast: boolean?,
    ghost: boolean?, dragDistance: number?, snap: boolean?, movable: "white" | "black" | "both"?,
    destinations: {[string]: {number}}?, dropPiece: string?, draw: boolean?,
    onTap: ((number) -> ())?, onMove: ((Input) -> ())?, onDraw: ((Input) -> ())?,
    onDrop: ((Input) -> ())?, onDelete: ((Input) -> ())?, onCancel: (() -> ())?,
    replay: string?, interval: number?, paused: boolean?,
}
export type Spec = {
    id: string, position: Position, theme: Theme?, layers: {Layer}?, slideMs: number?,
    ghost: boolean?, dragDistance: number?, snap: boolean?, showTargets: boolean?, showLast: boolean?,
    movable: string?, destinations: {[string]: {number}}?, dropPiece: string?, draw: boolean?,
    tap: number?, move: number?, annotate: number?, drop: number?, delete: number?, cancel: number?,
    replay: string?, interval: number?, paused: boolean?,
}

local board = {
    index = bridge.bind("board.index") :: (string) -> number,
    name = bridge.bind("board.name") :: (number) -> string,
    pieces = bridge.bind("board.pieces") :: (string) -> string,
    replace = bridge.bind("board.replace") :: (string, number, string) -> string,
    inspect = bridge.bind("board.inspect") :: (string) -> Analysis,
    play = bridge.bind("board.play") :: (string, string) -> Analysis?,
}

function board.new(id: string, position: Position, options: Options?): Spec
    local o: Options = options or {}
    return {
        id = id, position = position, theme = o.theme, layers = o.layers,
        slideMs = o.slideMs, ghost = o.ghost, dragDistance = o.dragDistance, snap = o.snap,
        showLast = o.showLast, showTargets = o.showTargets, movable = o.movable,
        destinations = o.destinations, dropPiece = o.dropPiece, draw = o.draw,
        replay = o.replay, interval = o.interval, paused = o.paused,
        tap = frame.register(o.onTap), move = frame.register(o.onMove),
        annotate = frame.register(o.onDraw), drop = frame.register(o.onDrop),
        delete = frame.register(o.onDelete), cancel = frame.register(o.onCancel),
    }
end

function board.still(fen: string, bottom: boolean?, options: Options?): Spec
    return board.new(fen, { fen = fen, bottom = bottom }, options)
end

-- Adapt a session that already supports selection followed by a destination.
function board.interactive(id: string, position: Position, tap: (number) -> (), options: Options?): Spec
    local o: Options = if options then table.clone(options) else {}
    o.onTap = tap
    if not o.onMove then
        o.onMove = function(input: Input)
            if position.selected ~= input.from then
                if position.selected and position.selected >= 0 then
                    tap(position.selected)
                end
                tap(input.from)
            end
            tap(input.to)
        end
    end
    return board.new(id, position, o)
end

-- Queued input belongs to the caller. Revalidate against the current position on its turn.
export type Queue = { pending: Input? }
function board.queue(): Queue
    return { pending = nil }
end
function board.consume(queue: Queue, allow: (Input) -> boolean, apply: (Input) -> ()): boolean
    local pending = queue.pending
    queue.pending = nil
    if pending and allow(pending) then
        apply(pending)
        return true
    end
    return false
end

return board
