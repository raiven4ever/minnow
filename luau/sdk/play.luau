--!strict
local Surface = require("./board")
local Bots = require("./bots")
local Library = require("./library")
local bridge = require("./bridge")
local bind = bridge.bind

export type Side = "white" | "black" | "random"
export type Pool = {[string]: string}
export type Training = {
    generate: boolean, charging: boolean, autoRecall: boolean,
    enroll: {[string]: boolean}, middle: Pool, ending: Pool,
}
export type Settings = {
    training: Training,
    automatic: boolean,
    version: string,
    roles: {[string]: string},
    shuffle: boolean,
    loop: boolean,
    frozen: boolean,
    target: string,
    grades: {[string]: boolean},
}
export type Option = {
    title: string,
    fen: string,
    white: boolean,
    random: boolean,
    established: boolean,
    games: number,
    rating: number,
    pieces: number,
    opponent: Bots.Bot,
    automatic: boolean,
    side: Side,
    rated: boolean,
}
export type RatingChange = {
    before: number,
    after: number,
    established: boolean,
    games: number,
}
export type Result = {
    hasMoves: boolean,
    outcome: string,
    move: string,
    archive: Library.Item,
    rating: RatingChange?,
}
export type Game = {
    position: Surface.Position,
    title: string,
    bot: Bots.Bot,
    white: boolean,
    myTurn: boolean,
    bottom: boolean,
    notation: string,
    rated: boolean,
    promoting: boolean,
    castles: {{ square: number, name: string, hint: string }},
    result: Result?,
}
export type Combination = { group: string, rating: number, pieces: number, rank: string, fen: string }
type Action = () -> ()

local play = {
    grades = bridge.call("grades") :: {string},
    validTarget = bind("training.validTarget") :: (string) -> boolean,
    defaults = bind("training.defaults") :: () -> Pool,
    validate = bind("training.validate") :: (Training) -> string,
    settings = bind("play.settings") :: () -> Settings,
    defaultGrades = bind("play.defaultGrades") :: () -> {[string]: boolean},
    target = bind("play.target") :: (string) -> number?,
    saveSettings = bind("play.saveSettings") :: (Settings) -> (),
    resume = bind("play.resume") :: Action,
    setup = bind("play.setup") :: (string, string, string, Side, boolean) -> (),
    shuffle = bind("play.shuffle") :: () -> string,
    source = bind("play.source") :: (string, boolean, number, string) -> (),
    paused = bind("play.paused") :: () -> boolean,
    combinations = bind("play.combinations") :: () -> {Combination},
    option = bind("play.option") :: () -> Option,
    configure = bind("play.configure") :: (string?, Side, boolean) -> (),
    game = bind("play.game") :: () -> Game,
    start = bind("play.start") :: Action,
    tap = bind("play.tap") :: (number) -> (),
    promote = bind("play.promote") :: (number) -> (),
    resign = bind("play.resign") :: Action,
    save = bind("play.save") :: Action,
}

return play
