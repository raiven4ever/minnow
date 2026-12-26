// The VM exists only during one module load. No Java references cross the call.
#include <jni.h>
#include <lua.h>
#include <lualib.h>
#include <Luau/Compiler.h>
#include <chrono>
#include <cstdlib>
#include <memory>
#include <stdexcept>
#include <string>
#include <string_view>

namespace {
using Clock = std::chrono::steady_clock;
struct Budget {
    size_t remaining = 8 * 1024 * 1024;
    Clock::time_point deadline;
};

void* allocate(void* data, void* ptr, size_t before, size_t after) {
    auto& budget = *static_cast<Budget*>(data);
    if (after > before + budget.remaining) return nullptr;
    if (!after) {
        free(ptr);
        budget.remaining += before;
        return nullptr;
    }
    auto* result = realloc(ptr, after);
    if (result) budget.remaining = budget.remaining + before - after;
    return result;
}

void interrupt(lua_State* L, int gc) {
    if (gc < 0 && Clock::now() > static_cast<Budget*>(lua_callbacks(L)->userdata)->deadline)
        luaL_error(L, "module time limit exceeded");
}

int importSdk(lua_State* L) {
    size_t size;
    auto* name = luaL_checklstring(L, 1, &size);
    if (std::string_view(name, size) != "@minnow/Recall")
        luaL_error(L, "only @minnow/Recall is available");
    lua_pushvalue(L, lua_upvalueindex(1));
    return 1;
}

std::string input(JNIEnv* env, jbyteArray array) {
    auto size = env->GetArrayLength(array);
    if (size > 65536) throw std::runtime_error("module exceeds 64 KiB");
    std::string value(size, '\0');
    env->GetByteArrayRegion(array, 0, size, reinterpret_cast<jbyte*>(value.data()));
    return value;
}

void run(lua_State* L, Budget& budget, const std::string& source, const char* name) {
    auto code = Luau::compile(source);
    budget.deadline = Clock::now() + std::chrono::milliseconds(250);
    if (luau_load(L, name, code.data(), code.size(), 0) || lua_pcall(L, 0, 1, 0)) {
        auto* error = lua_tostring(L, -1);
        throw std::runtime_error(error ? error : "script failed");
    }
}

std::string evaluate(const std::string& sdk, const std::string& feature) {
    Budget budget;
    std::unique_ptr<lua_State, decltype(&lua_close)> vm(lua_newstate(allocate, &budget), lua_close);
    auto* L = vm.get();
    if (!L) throw std::bad_alloc();
    luaL_openlibs(L);
    lua_callbacks(L)->userdata = &budget;
    lua_callbacks(L)->interrupt = interrupt;
    run(L, budget, sdk, "@sdk/Recall.luau");
    if (!lua_istable(L, -1)) throw std::runtime_error("invalid Recall SDK");
    lua_pushcclosure(L, importSdk, "require", 1);
    lua_setglobal(L, "require");
    luaL_sandbox(L);
    luaL_sandboxthread(L);
    run(L, budget, feature, "@feature");
    if (lua_type(L, -1) != LUA_TSTRING || lua_objlen(L, -1) > 16384)
        throw std::runtime_error("expected SDK description up to 16 KiB");
    size_t size;
    auto* result = lua_tolstring(L, -1, &size);
    return std::string(result, size);
}
}

// Carry UTF-8 as bytes, including supplementary characters. Byte zero is status.
extern "C" JNIEXPORT jbyteArray JNICALL
Java_io_github_raiven4ever_minnow_android_LuauRuntime_evaluate(
    JNIEnv* env, jclass, jbyteArray sdk, jbyteArray feature) {
    std::string result;
    try {
        result = "0" + evaluate(input(env, sdk), input(env, feature));
    } catch (const std::exception& e) {
        result = "1" + std::string(e.what()).substr(0, 2048);
    } catch (...) {
        result = "1native evaluation failed";
    }
    auto bytes = env->NewByteArray(result.size());
    if (bytes) env->SetByteArrayRegion(bytes, 0, result.size(), reinterpret_cast<const jbyte*>(result.data()));
    return bytes;
}
