--!strict
local App = require("@minnow/app")
local UI = require("@minnow/ui")
local Play = require("@minnow/play")
local Bots = require("@minnow/bots")
local edit = require("./edit")

type Picker = {
    draft: Bots.Draft?,
    search: boolean,
    query: string,
}

local function initial(): Picker
    return { search = false, query = "" }
end

local function search(picker: Picker, random: boolean, choose: (string?) -> ())
    UI.field("Search bots", picker.query, function(text)
        picker.query = text
    end)
    UI.list("bots", function()
        for _, bot in Bots.find(random, picker.query) do
            local prefix = if bot.preset > 0 then `Level {bot.preset} · ` else ""
            UI.menu(prefix .. bot.name, function()
                choose(bot.id)
            end, {
                detail = bot.details,
                value = if bot.estimate then tostring(math.round(bot.estimate)) else "Unrated",
            })
        end
    end, 320)
end

local function saved(picker: Picker, option: Play.Option, choose: (string?) -> ())
    for _, bot in Bots.saved(option.random) do
        UI.menu(bot.name, function()
            choose(bot.id)
        end, { detail = bot.details .. " · Unrated" })
        UI.link(`Edit {bot.name}`, function()
            picker.draft = Bots.draft(bot.id)
        end)
    end
    local bot = option.opponent
    if bot.estimate then
        local engine = if bot.maia then "Maia 3" else "Stockfish 19"
        UI.menu(bot.name, function()
            choose(bot.id)
        end, { detail = engine .. " · Estimated strength", value = tostring(math.round(bot.estimate)) })
    end
end

return function()
    local option = Play.option()
    local picker = App.remember("picker", initial)
    local function dismiss()
        picker.draft = nil
    end
    local function choose(id: string?)
        Play.configure(id, option.side, true)
    end
    local function automatic()
        choose(nil)
    end
    if picker.draft then
        App.onBack(dismiss)
        edit(picker.draft, option.random, dismiss, choose)
        return
    end
    if picker.search then
        App.onBack(function()
            picker.search = false
            picker.query = ""
        end)
    end
    UI.bar("Choose a bot", App.back, function()
        UI.link("New bot", function()
            picker.draft = Bots.defaults(not option.random)
        end)
    end)
    UI.section(`{option.title}  ·  {math.round(option.rating)} Minnow Elo`)
    UI.menu("Automatic", automatic, {
        detail = "Nearest compatible estimate",
        value = if option.automatic then "Selected" else "",
    })
    UI.section("Saved", function()
        UI.link(if picker.search then "Hide" else "All bots", function()
            picker.search = not picker.search
            picker.query = ""
        end)
    end)
    if picker.search then
        search(picker, option.random, choose)
    else
        saved(picker, option, choose)
    end
    UI.space()
    UI.notice("Changing your opponent keeps the starting position and your color.")
    UI.space()
    UI.command("Use automatic matching", automatic, { primary = true })
end
