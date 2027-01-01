--!strict
local bridge = require("./bridge")
local frame = require("./frame")

export type Page = "home" | "shortcuts" | "library" | "choose" | "importing" | "survival" | "study"
    | "modes" | "openings" | "favorites" | "custom" | "material" | "weakest" | "line" | "editor"
    | "bots" | "match" | "game" | "add" | "prepare" | "deck" | "review" | "history" | "stats"
    | "loading" | "failure" | "settings" | "modeSettings" | "queue" | "training" | "pool"

export type Home = {
    paused: string?,
    positions: number,
    nextDue: number,
    message: string,
    recent: { skill: string, title: string, start: string, white: boolean, rated: boolean }?,
}

export type Score = { key: number, primary: number, secondary: number }

type Action = () -> ()
type File = (string) -> ()
local app = {
    sampleMinimum = bridge.bind("sampleMinimum") :: ({Score}) -> {
        key: number, primaryTies: number, finalTies: number,
    },
    desktop = bridge.call("desktop") :: boolean,
    initialFen = bridge.call("initialFen") :: string,
    status = frame.status,
    sessions = bridge.bind("sessions") :: () -> {
        study: boolean, suspended: boolean, item: string?,
        library: boolean, playing: boolean, saved: boolean,
    },
    page = function(): Page return frame.status().page :: Page end,
    go = frame.navigate :: (Page) -> (),
    home = bridge.bind("home") :: () -> Home,
    refresh = bridge.bind("refresh") :: Action,
    refreshWithMessage = bridge.bind("refresh") :: (string) -> (),
    launch = bridge.bind("launch") :: () -> { restored: boolean, playing: boolean, shared: boolean },
    onSync = function(action: Action)
        frame.set("synced", frame.register(action))
    end,
    share = bridge.bind("share") :: ({string}) -> (),
    copy = bridge.bind("copy") :: (string) -> (),
    remember = frame.remember,
    persist = frame.persist,
    back = frame.back,
    onBack = frame.onBack,
    run = frame.run,
}

function app.wake(time: number)
    frame.set("wake", time)
end

function app.tick(interval: number)
    frame.set("tick", interval)
end

function app.prepare(ready: Action, scope: "play" | "library"?)
    bridge.call("prepare", frame.register(ready, true), scope ~= "play")
end

function app.after(key: string, delay: number, callback: Action)
    frame.set("after", { key = key, delay = delay, event = frame.register(callback) })
end

function app.shortcut(key: "open" | "left" | "right" | "up" | "down", action: Action)
    frame.set(key, frame.register(action))
end

function app.onDrop(callback: File)
    frame.set("drop", frame.register(callback))
end

function app.pickDirectory(callback: File)
    bridge.call("directory", frame.register(callback, true))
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
