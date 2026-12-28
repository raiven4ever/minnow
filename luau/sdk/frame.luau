--!strict
local wire = require("./wire")
local bridge = require("./bridge")

type Action = (...any) -> ()
type Node = { [string]: any }
type Slots = { [string]: any }
type Screen = () -> ()

local handlers: { [number]: Action } = {}
local waiting: { [number]: Action } = {}
local state: Slots = {}
local persistent: Slots = {}
local active: Slots = {}
local page = ""
local requested: string? = nil
local status: {tag: string, page: string, busy: boolean, practice: boolean, title: string, message: string}
local nodes: {Node} = {}
local frame: Node = {}
local ticket = 0
local back: Screen? = nil
local modal: Screen? = nil

local function register<A...>(callback: ((A...) -> ())?, async: boolean?): number?
    if not callback then
        return nil
    end
    ticket += 1
    local registry = if async then waiting else handlers
    registry[ticket] = callback :: any
    return ticket
end

local function group(body: Screen): {Node}
    local parent = nodes
    nodes = {}
    body()
    local children = nodes
    nodes = parent
    return children
end

local function emit(kind: string, attributes: Node?, body: Screen?)
    local node: Node = attributes or {}
    node.kind = kind
    if body then
        node.children = group(body)
    end
    table.insert(nodes, node)
end

local function remember<T>(key: string, create: () -> T): T
    local value = state[key]
    if value == nil then
        value = create()
    end
    active[key] = value
    return value
end

local function persist<T>(key: string, create: () -> T): T
    if persistent[key] == nil then
        persistent[key] = create()
    end
    return persistent[key]
end

local function dialog(body: Screen?)
    modal = body
end

local function onBack(handler: Screen)
    back = handler
    frame.back = register(handler)
end

local function goBack()
    if back then
        back()
    end
end

local function set(key: string, value: any)
    frame[key] = value
end

type Resolve = (string, string) -> string
type Transition = (string) -> boolean

local function navigate(target: string)
    bridge.call("acknowledge")
    requested = target
end

local function render(transition: Transition, resolve: Resolve, view: Screen): string
    status = bridge.call("status")
    if transition(status.tag) then
        status = bridge.call("status")
    end
    status.page = requested or resolve(status.tag, page)
    requested = nil
    if page ~= status.page then
        state = {}
        modal = nil
        page = status.page
    end
    frame = { page = page }
    back = nil
    handlers = {}
    active = {}
    frame.children = group(view)
    if modal then
        frame.overlay = group(modal)
    end
    state = active
    return wire.encode(frame)
end

local function run(transition: Transition, resolve: Resolve, view: Screen)
    return function(event: number, bytes: string): string
        if event == -1 then
            return wire.encode({ page = page, state = state, persistent = persistent })
        elseif event == -2 then
            local saved = wire.decode(bytes)
            page, state, persistent = saved.page, saved.state, saved.persistent
        elseif event > 0 then
            local callback = handlers[event] or waiting[event]
            waiting[event] = nil
            if callback then
                callback(wire.decode(bytes))
            end
        end
        return render(transition, resolve, view)
    end
end

return {
    register = register,
    remember = remember,
    persist = persist,
    dialog = dialog,
    back = goBack,
    onBack = onBack,
    set = set,
    emit = emit,
    run = run,
    navigate = navigate,
    status = function() return status end,
}
