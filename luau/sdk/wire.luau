--!strict
-- Scalars, arrays and string-keyed dictionaries. IDs stay strings to preserve all 64 bits.
local function encode(value: any): string
    local chunks = {}
    local seen = {}
    local function write(item: any)
        local kind = type(item)
        if item == nil then
            table.insert(chunks, "0")
        elseif kind == "boolean" then
            table.insert(chunks, if item then "T" else "F")
        elseif kind == "number" then
            assert(math.abs(item) < math.huge, "number must be finite")
            table.insert(chunks, "N" .. string.pack(">d", item))
        elseif kind == "string" then
            table.insert(chunks, "S" .. string.pack(">I4", #item) .. item)
        else
            assert(kind == "table" and not seen[item], "expected acyclic data")
            seen[item] = true
            local length = #item
            if length > 0 then
                table.insert(chunks, "A" .. string.pack(">I4", length))
                for i = 1, length do
                    write(item[i])
                end
            else
                table.insert(chunks, "{")
                for key, child in item do
                    assert(type(key) == "string", "expected dictionary keys")
                    write(key)
                    write(child)
                end
                table.insert(chunks, "}")
            end
            seen[item] = nil
        end
    end
    write(value)
    return table.concat(chunks)
end

local function decode(bytes: string): any
    local pos = 1
    local function length(): number
        local n, after = string.unpack(">I4", bytes, pos)
        pos = after :: number
        return n :: number
    end
    local function read(): any
        local tag = bytes:sub(pos, pos)
        pos += 1
        if tag == "S" then
            local size = length()
            local start = pos
            pos += size
            return bytes:sub(start, pos - 1)
        elseif tag == "N" then
            local n, after = string.unpack(">d", bytes, pos)
            pos = after :: number
            return n :: number
        elseif tag == "A" then
            local array = {}
            for i = 1, length() do
                array[i] = read()
            end
            return array
        elseif tag == "{" then
            local object = {}
            while bytes:sub(pos, pos) ~= "}" do
                local key = read()
                object[key] = read()
            end
            pos += 1
            return object
        elseif tag == "T" or tag == "F" then
            return tag == "T"
        end
        assert(tag == "0", "invalid wire data")
        return nil
    end
    local value = read()
    assert(pos == #bytes + 1, "invalid wire length")
    return value
end

return { encode = encode, decode = decode }
