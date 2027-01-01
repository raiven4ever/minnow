--!strict
local bridge = require("./bridge")
export type Headers = { white: string, black: string, event: string, site: string, side: string }
return { headers = bridge.bind("pgn.headers") :: (string) -> Headers }
