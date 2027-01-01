--!strict
local Board = require("./board")
local frame = require("./frame")
local emit = frame.emit
local event = frame.register
local ui = {}

type Action = () -> ()
type Index = (number) -> ()
type Change = (string) -> ()
type Color = "green" | "muted" | "ink" | "error"
type Text = {
    size: number?,
    lineHeight: number?,
    weight: number?,
    inset: number?,
    top: number?,
    color: Color?,
    bold: boolean?,
    black: boolean?,
    live: boolean?,
    align: ("center" | "end")?,
    style: ("titleMedium" | "bodyMedium")?,
}
type Row = { inset: number?, spacing: number?, vertical: number?, evenly: boolean? }
type Column = { weight: number?, center: boolean?, fill: boolean?, vertical: number? }
type Command = { primary: boolean?, enabled: boolean?, icon: string? }
type Menu = { detail: string?, value: string?, piece: string?, board: Board.Spec?, size: number?, error: boolean? }
type Card = {
    key: string,
    detail: string,
    board: Board.Spec?,
    preview: Action?,
    longPress: Action?,
    selected: boolean?,
    tile: boolean,
}
type Field = {
    fill: boolean?,
    inset: number?,
    multiline: boolean?,
    minLines: number?,
    maxLines: number?,
    error: boolean?,
}
type Dialog = {
    confirm: string,
    submit: Action,
    cancel: string?,
    enabled: boolean?,
    dismissible: boolean?,
    spacing: number?,
    scroll: boolean?,
}

function ui.layout(mode: "full" | "fixed" | "scroll")
    frame.set("layout", mode)
end

function ui.column(body: Action, spacing: number?, inset: number?, style: Column?)
    emit("column", { spacing = spacing, inset = inset, style = style }, body)
end

function ui.row(body: Action, options: Row?)
    emit("row", { style = options }, body)
end

function ui.destination(key: string, reveal: boolean, body: Action)
    emit("destination", { key = key, reveal = reveal }, body)
end

function ui.scroll(body: Action)
    emit("scroll", nil, body)
end

function ui.selectable(body: Action)
    emit("selectable", nil, body)
end

function ui.span(body: Action)
    emit("span", nil, body)
end

function ui.grid(columns: number, inset: number, keys: {string}, body: ({string}) -> (), pageKey: string?)
    local viewport = frame.remember("grid", function()
        return { anchor = 0, count = 16, page = pageKey }
    end)
    if viewport.page ~= pageKey then
        viewport.anchor, viewport.page = 0, pageKey
    end
    local anchor = math.min(viewport.anchor, math.max(0, #keys - 1))
    local start = math.max(0, anchor - 12)
    local limit = math.min(#keys, anchor + (viewport.count or 16))
    -- Grid identities are decimal database IDs. Pack them once instead of encoding a field per ID.
    local identities = table.concat(keys, ",")
    local function scroll(range: {number})
        viewport.anchor = range[1]
        viewport.count = math.max(16, range[2] + 8)
    end
    emit("grid", { page = pageKey, columns = columns, inset = inset, keys = identities, start = start,
        limit = limit, event = event(scroll) }, function()
        body(table.move(keys, start + 1, limit, 1, {}))
    end)
end

function ui.list(key: string, body: Action, maxHeight: number?)
    emit("list", { key = key, maxHeight = maxHeight }, body)
end

export type Point = { text: string, value: number?, color: Color?, mark: boolean? }

function ui.timeline(points: {Point}, active: number, select: Index, chart: boolean, strip: boolean, label: string)
    emit("timeline", { points = points, active = active, event = event(select), chart = chart, strip = strip, text = label })
end

function ui.range(key: string, count: number)
    emit("range", { key = key, count = count })
end

function ui.space(height: number?)
    emit("space", { height = height })
end

function ui.flex()
    emit("flex")
end

function ui.divider(inset: number?)
    emit("divider", { inset = inset })
end

function ui.brand(name: string, actions: Action)
    emit("brand", { text = name }, actions)
end

function ui.bar(title: string, back: Action, actions: Action?)
    emit("bar", { text = title, event = event(back) }, actions)
end

function ui.section(title: string, actions: Action?)
    emit("section", { text = title }, actions)
end

function ui.title(text: string)
    emit("title", { text = text })
end

function ui.heading(text: string)
    emit("heading", { text = text })
end

function ui.text(text: string, style: Text?)
    emit("text", { text = text, style = style })
end

function ui.copy(text: string, size: number?, color: Color?)
    emit("copy", { text = text, size = size, color = color })
end

function ui.description(title: string, subtitle: string)
    emit("description", { text = title, detail = subtitle })
end

function ui.move(text: string)
    emit("move", { text = text })
end

function ui.notice(text: string, title: string?, error: boolean?)
    emit("notice", { text = text, title = title, error = error })
end

function ui.grade(grade: string, label: string)
    emit("grade", { text = label, value = grade })
end

function ui.rate(label: string, value: string, fraction: number, action: Action?)
    emit("rate", { text = label, value = value, fraction = fraction, event = event(action) })
end

function ui.progress(fraction: number?, inset: number?, color: Color?)
    emit("progress", { fraction = fraction, inset = inset, color = color })
end

function ui.spinner()
    emit("spinner")
end

function ui.countdown(prefix: string, due: number)
    emit("countdown", { text = prefix, due = due })
end

function ui.icon(name: string, color: Color, description: string?, action: Action?)
    emit("icon", { value = name, color = color, text = description, event = event(action) })
end

function ui.link(label: string, action: Action, enabled: boolean?)
    emit("link", { text = label, event = event(action), enabled = enabled })
end

function ui.command(label: string, action: Action, style: Command?)
    emit("command", { text = label, event = event(action), style = style })
end

function ui.pair(first: string, left: Action, second: string, right: Action)
    emit("pair", { text = first, event = event(left), second = second, other = event(right) })
end

function ui.disclosure(label: string, action: Action, detail: string?)
    emit("disclosure", { text = label, detail = detail, event = event(action) })
end

type Accessory = { text: string, description: string, action: Action }
function ui.menu(label: string, action: Action?, style: Menu?, accessory: Accessory?)
    local props = { text = label, event = event(action), style = style }
    if accessory then
        local button = accessory
        emit("menu", props, function()
            emit("link", { text = button.description, short = button.text, event = event(button.action) })
        end)
    else
        emit("menu", props)
    end
end

function ui.card(title: string, open: Action, options: Card)
    emit("card", {
        key = options.key,
        text = title,
        detail = options.detail,
        board = options.board,
        selected = options.selected,
        tile = options.tile,
        event = event(open),
        longPress = event(options.longPress),
        preview = event(options.preview),
    })
end

function ui.choices(options: {string}, active: number, select: Index)
    emit("choices", { options = options, active = active, event = event(select) })
end

function ui.steps<T>(options: {T}, enabled: {boolean}, select: Index)
    emit("steps", { options = options, enabled = enabled, event = event(select) })
end

function ui.dropdown(label: string, value: string, options: {string}, change: Change, inset: number?)
    emit("dropdown", { text = label, value = value, options = options, event = event(change), style = { inset = inset } })
end

function ui.slider(value: number, maximum: number, change: Index, minimum: number?, steps: number?)
    emit("slider", { value = value, max = maximum, min = minimum, steps = steps, event = event(change) })
end

function ui.switch(label: string, checked: boolean, change: (boolean) -> ())
    emit("switch", { text = label, checked = checked, event = event(change) })
end

function ui.checkbox(label: string, checked: boolean, change: (boolean) -> ())
    emit("checkbox", { text = label, checked = checked, event = event(change) })
end

function ui.field(label: string, value: string, change: Change, options: Field?)
    emit("field", { text = label, value = value, event = event(change), style = options })
end

function ui.radioField(label: string, checked: boolean, select: Action, value: string, change: Change, error: string?)
    emit("radioField", {
        text = label,
        checked = checked,
        event = event(select),
        value = value,
        other = event(change),
        error = error,
    })
end

-- A primary board occupies the desktop pane. Additional boards are inline on both hosts.
function ui.board(board: Board.Spec, reserve: number?, section: string?)
    frame.set("board", Board.withDrawing(board))
    if section then frame.set("scrollSection", section) end
    emit("board", { primary = true, reserve = reserve })
    local opening = board.position.opening
    if opening and opening ~= "" then ui.copy(opening, 14, "muted") end
end

function ui.preview(board: Board.Spec, size: number?)
    emit("board", { board = board, size = size })
end

function ui.piece(piece: string, hint: string, selected: boolean, action: Action)
    emit("piece", { value = piece, text = hint, selected = selected, event = event(action) })
end

function ui.export(pgn: string)
    emit("export", { text = pgn })
end

function ui.qr(value: string, size: number)
    emit("qr", { value = value, size = size })
end

function ui.dialog(title: string, dismiss: Action, content: Action, options: Dialog)
    emit("dialog", {
        text = title,
        cancel = options.cancel,
        confirm = options.confirm,
        enabled = options.enabled,
        dismissible = options.dismissible,
        spacing = options.spacing,
        scroll = options.scroll,
        event = event(options.submit),
        other = event(dismiss),
    }, content)
end

local function close()
    frame.dialog(nil)
end

function ui.confirm(title: string, message: string, accept: Action, label: string?, destructive: boolean?)
    frame.dialog(function()
        emit("confirm", {
            text = title,
            detail = message,
            confirm = label or "Confirm",
            error = destructive,
            other = event(close),
            event = event(function()
                close()
                accept()
            end),
        })
    end)
end

function ui.prompt(title: string, initial: string, submit: Change, style: { label: string, lines: number, confirm: string }?)
    frame.dialog(function()
        emit("prompt", {
            text = title,
            value = initial,
            style = style,
            other = event(close),
            event = event(function(text: string)
                close()
                submit(text)
            end),
        })
    end)
end

function ui.promote(select: Index)
    emit("promote", { event = event(select) })
end

return ui
