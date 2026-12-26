--!strict
local wire = require("./wire")
local invoke: (string, string) -> string = ...

-- This module is the only untyped boundary. Domain adapters provide the public signatures.
local function call(name: string, ...: any): any
    local params = table.pack(...)
    local args = {}
    for i = 1, params.n do
        args[tostring(i)] = params[i]
    end
    return wire.decode(invoke(name, wire.encode(args)))
end

local function bind(name: string): any
    return function(...: any)
        return call(name, ...)
    end
end

return { call = call, bind = bind }
