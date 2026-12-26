--!strict
local bridge = require("./bridge")
local frame = require("./frame")

export type Page = "home" | "shortcuts" | "library" | "choose" | "importing" | "survival" | "study"
    | "modes" | "openings" | "favorites" | "custom" | "material" | "weakest" | "line" | "editor"
    | "bots" | "match" | "game" | "add" | "prepare" | "deck" | "review" | "history" | "stats"
    | "loading" | "failure"

export type Home = {
    paused: string?,
    positions: number,
    message: string,
    recent: { standard: boolean, title: string, detail: string, start: string }?,
}

type Action = () -> ()
type File = (string) -> ()
local app = {
    desktop = bridge.call("desktop") :: boolean,
    initialFen = bridge.call("initialFen") :: string,
    title = bridge.bind("title") :: () -> string,
    page = bridge.bind("page") :: () -> Page,
    go = bridge.bind("go") :: (Page) -> (),
    practice = bridge.bind("practice") :: () -> boolean,
    busy = bridge.bind("busy") :: () -> boolean,
    message = bridge.bind("message") :: () -> string,
    home = bridge.bind("home") :: () -> Home,
    refresh = bridge.bind("refresh") :: Action,
    share = bridge.bind("share") :: ({string}) -> (),
    copy = bridge.bind("copy") :: (string) -> (),
    remember = frame.remember,
    persist = frame.persist,
    back = frame.back,
    onBack = frame.onBack,
    run = frame.run,
}

function app.tick(interval: number)
    frame.set("tick", interval)
end

function app.after(key: string, delay: number, callback: Action)
    frame.set("after", { key = key, delay = delay, event = frame.register(callback) })
end

function app.shortcut(key: "open" | "left" | "right", action: Action)
    frame.set(key, frame.register(action))
end

function app.onDrop(callback: File)
    frame.set("drop", frame.register(callback))
end

function app.pickFile(callback: File)
    bridge.call("pick", frame.register(callback, true))
end

function app.networkPermission(callback: (boolean) -> ())
    bridge.call("network", frame.register(callback, true))
end

function app.scan(prompt: string, callback: File)
    bridge.call("scan", prompt, frame.register(callback, true))
end

return app
