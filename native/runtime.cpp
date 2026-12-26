#include <jni.h>
#include <lua.h>
#include <lualib.h>
#include <Luau/Compiler.h>
#include <chrono>
#include <cstdlib>
#include <memory>
#include <stdexcept>
#include <string>

namespace {
using Clock = std::chrono::steady_clock;
struct Machine {
    size_t remaining = 64 * 1024 * 1024;
    Clock::time_point deadline;
    lua_State* state = nullptr;
    JNIEnv* env = nullptr;
    jobject endpoint = nullptr;
    jmethodID invoke = nullptr;
    bool started = false;
    ~Machine() { if (state) lua_close(state); }
};

void* allocate(void* data, void* ptr, size_t before, size_t after) {
    auto& remaining = static_cast<Machine*>(data)->remaining;
    if (after > before + remaining) return nullptr;
    if (!after) {
        free(ptr);
        remaining += before;
        return nullptr;
    }
    auto* result = realloc(ptr, after);
    if (result) remaining = remaining + before - after;
    return result;
}

void interrupt(lua_State* L, int gc) {
    if (gc < 0 && Clock::now() > static_cast<Machine*>(lua_callbacks(L)->userdata)->deadline)
        luaL_error(L, "script time limit exceeded");
}

std::string input(JNIEnv* env, jbyteArray bytes) {
    std::string result(env->GetArrayLength(bytes), '\0');
    env->GetByteArrayRegion(bytes, 0, result.size(), reinterpret_cast<jbyte*>(result.data()));
    return result;
}

jbyteArray output(JNIEnv* env, lua_State* L, int index) {
    size_t length;
    auto* data = luaL_checklstring(L, index, &length);
    auto bytes = env->NewByteArray(length);
    if (bytes) env->SetByteArrayRegion(bytes, 0, length, reinterpret_cast<const jbyte*>(data));
    return bytes;
}

int invoke(lua_State* L) {
    auto& vm = *static_cast<Machine*>(lua_callbacks(L)->userdata);
    auto env = vm.env;
    auto name = env->NewStringUTF(luaL_checkstring(L, 1));
    auto args = output(env, L, 2);
    auto value = static_cast<jbyteArray>(env->CallObjectMethod(vm.endpoint, vm.invoke, name, args));
    env->DeleteLocalRef(name);
    env->DeleteLocalRef(args);
    if (env->ExceptionCheck() || !value) luaL_error(L, "SDK call failed");
    auto result = input(env, value);
    env->DeleteLocalRef(value);
    lua_pushlstring(L, result.data(), result.size());
    return 1;
}

void check(lua_State* L, int status) {
    if (status) {
        auto message = lua_tostring(L, -1);
        throw std::runtime_error(message ? message : "Luau failed");
    }
}

void load(Machine& vm, JNIEnv* env, jobjectArray modules) {
    auto L = vm.state = lua_newstate(allocate, &vm);
    if (!L) throw std::bad_alloc();
    luaL_openlibs(L);
    lua_callbacks(L)->userdata = &vm;
    lua_callbacks(L)->interrupt = interrupt;
    lua_newtable(L);
    for (int i = 0; i < env->GetArrayLength(modules); i += 2) {
        auto key = static_cast<jbyteArray>(env->GetObjectArrayElement(modules, i));
        auto source = static_cast<jbyteArray>(env->GetObjectArrayElement(modules, i + 1));
        auto path = input(env, key);
        auto code = Luau::compile(input(env, source));
        env->DeleteLocalRef(key);
        env->DeleteLocalRef(source);
        check(L, luau_load(L, ("@" + path + ".luau").c_str(), code.data(), code.size(), 0));
        lua_setfield(L, 1, path.c_str());
    }
    vm.deadline = Clock::now() + std::chrono::milliseconds(500);
    lua_getfield(L, 1, "sdk/loader");
    lua_pushvalue(L, 1);
    lua_pushcfunction(L, invoke, "invoke");
    check(L, lua_pcall(L, 2, 1, 0));
    lua_setglobal(L, "require");
    lua_pop(L, 1);
    luaL_sandbox(L);
    lua_getglobal(L, "require");
}

void fail(JNIEnv* env, const std::exception& e) {
    if (!env->ExceptionCheck()) env->ThrowNew(env->FindClass("java/lang/IllegalArgumentException"), e.what());
}
}

extern "C" JNIEXPORT jlong JNICALL
Java_io_github_raiven4ever_minnow_sdk_Interpreter_create(JNIEnv* env, jclass, jobjectArray modules) {
    try {
        auto vm = std::make_unique<Machine>();
        load(*vm, env, modules);
        return reinterpret_cast<jlong>(vm.release());
    } catch (const std::exception& e) {
        fail(env, e);
        return 0;
    }
}

extern "C" JNIEXPORT jbyteArray JNICALL
Java_io_github_raiven4ever_minnow_sdk_Interpreter_dispatch(
        JNIEnv* env, jclass, jlong handle, jobject endpoint, jint event, jbyteArray bytes) {
    auto& vm = *reinterpret_cast<Machine*>(handle);
    auto L = vm.state;
    jbyteArray result = nullptr;
    vm.env = env;
    vm.endpoint = endpoint;
    vm.invoke = env->GetMethodID(env->GetObjectClass(endpoint), "invoke", "(Ljava/lang/String;[B)[B");
    try {
        vm.deadline = Clock::now() + std::chrono::milliseconds(750);
        if (!vm.started) {
            lua_pushstring(L, "./main");
            check(L, lua_pcall(L, 1, 1, 0));
            if (!lua_isfunction(L, 1)) throw std::runtime_error("main must return an application");
            vm.started = true;
        }
        auto value = input(env, bytes);
        lua_pushvalue(L, 1);
        lua_pushinteger(L, event);
        lua_pushlstring(L, value.data(), value.size());
        check(L, lua_pcall(L, 2, 1, 0));
        if (!lua_isstring(L, -1)) throw std::runtime_error("Invalid response");
        result = output(env, L, -1);
    } catch (const std::exception& e) {
        fail(env, e);
    }
    lua_settop(L, 1);
    vm.endpoint = nullptr;
    vm.env = nullptr;
    return result;
}

extern "C" JNIEXPORT void JNICALL
Java_io_github_raiven4ever_minnow_sdk_Interpreter_destroy(JNIEnv*, jclass, jlong handle) {
    delete reinterpret_cast<Machine*>(handle);
}
