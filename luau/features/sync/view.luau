--!strict
local App = require("@minnow/app")
local UI = require("@minnow/ui")
local Sync = require("@minnow/sync")

type Panel = { open: boolean, denied: boolean }

local function connect(panel: Panel, camera: boolean)
    App.networkPermission(function(allowed)
        panel.denied = not allowed
        if allowed and panel.open then
            if camera then
                App.scan("Scan the code on your PC", Sync.pair)
            else
                Sync.pair("")
            end
        end
    end)
end

local function discover(panel: Panel, status: Sync.Status)
    if App.desktop then
        if status.qr ~= "" then
            UI.qr(status.qr, 244)
            UI.text("Open Sync on your phone and scan this code or choose Find nearby PC.")
        else
            UI.text("Pairing shares your games and training history over the local network.")
            UI.link("Pair phone", function()
                Sync.pair("")
            end)
        end
    elseif not status.pairing then
        UI.text("Open Sync on your PC. Pairing shares your games and training history.")
        if panel.denied then
            UI.text("Allow local network access to find your PC.")
        end
        UI.link("Scan QR code", function()
            connect(panel, true)
        end)
        UI.link("Find nearby PC", function()
            connect(panel, false)
        end)
    end
end

local function content(panel: Panel)
    local status = Sync.status()
    UI.text(status.message)
    if status.last ~= "" then
        UI.text("Last sync " .. status.last)
    end
    if status.paired then
        UI.text(if App.desktop then "Keep both apps open on the same network to sync automatically."
            else "Chess data syncs while both apps are open on this network.")
        UI.link("Sync now", Sync.now)
        UI.link(if App.desktop then "Unpair phone" else "Unpair PC", Sync.revoke)
    elseif status.code ~= "" then
        UI.text("Confirm only if both devices show this code.")
        UI.text(status.code, { size = if App.desktop then 32 else 30 })
        UI.link("Codes match", Sync.confirm)
    else
        discover(panel, status)
    end
    if not App.desktop and not status.paired and status.pairing then
        UI.link("Cancel pairing", Sync.cancel)
    end
end

return function()
    local panel = App.remember("sync", function(): Panel
        return { open = false, denied = false }
    end)
    UI.link("Sync", function()
        panel.open = true
        panel.denied = false
    end)
    if not panel.open then
        return
    end
    App.tick(500)
    local function close()
        if not Sync.status().paired then
            Sync.cancel()
        end
        panel.open = false
    end
    UI.dialog(if App.desktop then "Sync with Android" else "Sync with Windows", close, function()
        content(panel)
    end, { confirm = "Close", submit = close, spacing = 8, scroll = false })
end
