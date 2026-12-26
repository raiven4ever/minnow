--!strict
-- All imports are resolved within the supplied archive. No filesystem or package search paths.
type Factory = (...any) -> any
local modules: {[string]: Factory}, invoke: (string, string) -> string = ...
local cache: {[string]: any} = {}
local loading: {[string]: boolean} = {}
local stack: {string} = {}

local function resolve(request: string): string
    if string.sub(request, 1, 8) == "@minnow/" then
        return "sdk/" .. string.sub(request, 9)
    end
    assert(request:sub(1, 1) == ".", "expected relative path or @minnow import")
    local parent = stack[#stack] or "main"
    local parts = string.split(parent, "/")
    table.remove(parts)
    for _, segment in string.split(request, "/") do
        if segment == ".." then
            assert(#parts > 0, "import escaped workspace")
            table.remove(parts)
        elseif segment ~= "." then
            table.insert(parts, segment)
        end
    end
    return table.concat(parts, "/")
end

return function(request: string)
    local name = resolve(request)
    local cached = cache[name]
    if cached ~= nil then
        return cached
    end
    local factory = modules[name]
    assert(factory, "missing module " .. name)
    assert(not loading[name], "circular import " .. name)
    loading[name] = true
    table.insert(stack, name)
    local result = if name == "sdk/bridge" then factory(invoke) else factory()
    table.remove(stack)
    loading[name] = nil
    assert(result ~= nil, "no export from " .. name)
    cache[name] = result
    return result
end
