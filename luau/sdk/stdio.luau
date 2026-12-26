--!strict
-- Desktop transport. Only the runner has access to standard streams and the compiler.
local import: (string) -> any = require
local io = import("@lute/io")
local compiler = import("@lute/luau")
local pending = ""

local function take(n: number): string
    while #pending < n do
        local block = io.read()
        assert(block and #block > 0, "closed input")
        pending ..= block
    end
    local value = pending:sub(1, n)
    pending = pending:sub(n + 1)
    return value
end

local function integer(): number
    return (string.unpack(">i4", take(4))) :: number
end

local function packet(data: string): string
    return string.pack(">i4", #data) .. data
end

local function invoke(name: string, data: string): string
    io.write(packet(name) .. packet(data))
    return take(integer())
end

local environment: {[string]: any} = {
    assert = assert, error = error, type = type, tostring = tostring, tonumber = tonumber,
    math = math, string = string, table = table, next = next, pairs = pairs, ipairs = ipairs,
    utf8 = utf8, select = select, bit32 = bit32,
}

local modules: {[string]: (...any) -> any} = {}
for _ = 1, integer() do
    local path = take(integer())
    local source = take(integer())
    modules[path] = compiler.load(compiler.compile(source), "@" .. path .. ".luau", environment)
end

environment.require = modules["sdk/loader"](modules, invoke)
table.freeze(environment)
local step: ((number, string) -> string)? = nil
while true do
    local event = integer()
    local payload = take(integer())
    local dispatch = step or environment.require("./main")
    step = dispatch
    local result = dispatch(event, payload)
    io.write(packet("") .. packet(result))
end
