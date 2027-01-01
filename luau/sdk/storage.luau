--!strict
local bridge = require("./bridge")
local read = bridge.bind("storage.read") :: (string) -> unknown
local write = bridge.bind("storage.write") :: (string, unknown) -> ()

local function load<T>(key: string, fallback: T): T
    local value = read(key)
    if value == nil then return fallback end
    return value :: T
end

return { load = load, save = write }
