"""Windows process-tree counters and Compose driver lifecycle."""
from contextlib import contextmanager
import ctypes as c
from ctypes import wintypes as w
import os
import shutil
import subprocess
import threading
import time
from .builds import JDK, HERE, run


def execution_state():
    kernel = c.WinDLL("kernel32", use_last_error=True)
    request = kernel.SetThreadExecutionState
    request.argtypes = [w.DWORD]
    request.restype = w.DWORD
    return request


@contextmanager
def awake(display=False):
    """Keep the system awake and retain existing continuous requests on this thread."""
    request = execution_state()
    continuous, system, monitor = 0x80000000, 1, 2
    flags = system | (monitor if display else 0)
    # A non-continuous call resets the timer and reads the previous flags without replacing them.
    previous = request(flags)
    if not previous:
        raise c.WinError(c.get_last_error())
    if not request(continuous | previous | flags):
        raise c.WinError(c.get_last_error())
    try:
        yield
    finally:
        if not request(continuous | previous):
            raise c.WinError(c.get_last_error())


def visible_desktop():
    return awake(display=True)


class Entry(c.Structure):
    _fields_ = [("size", w.DWORD), ("use", w.DWORD), ("pid", w.DWORD), ("heap", c.c_size_t),
                ("module", w.DWORD), ("threads", w.DWORD), ("parent", w.DWORD), ("priority", w.LONG),
                ("flags", w.DWORD), ("image", w.WCHAR * 260)]


class Memory(c.Structure):
    _fields_ = [("size", w.DWORD), ("faults", w.DWORD), ("peak", c.c_size_t), ("rss", c.c_size_t),
                ("rest", c.c_size_t * 6)]


def tree(root):
    kernel, ps = c.WinDLL("kernel32", use_last_error=True), c.WinDLL("psapi", use_last_error=True)
    kernel.CreateToolhelp32Snapshot.restype = w.HANDLE
    kernel.OpenProcess.restype = w.HANDLE
    handle = kernel.CreateToolhelp32Snapshot(2, 0)
    if handle == w.HANDLE(-1).value:
        raise c.WinError(c.get_last_error())
    rows = {}
    try:
        row = Entry()
        row.size = c.sizeof(row)
        more = kernel.Process32FirstW(w.HANDLE(handle), c.byref(row))
        while more:
            rows[row.pid] = (row.parent, row.image)
            more = kernel.Process32NextW(w.HANDLE(handle), c.byref(row))
        if c.get_last_error() != 18:
            raise c.WinError(c.get_last_error())
    finally:
        kernel.CloseHandle(w.HANDLE(handle))
    pending, result = [root], []
    while pending:
        pid = pending.pop()
        parent, image = rows[pid]
        pending.extend(child for child, info in rows.items() if info[0] == pid)
        h = w.HANDLE(kernel.OpenProcess(0x410, False, pid))
        if not h:
            raise c.WinError(c.get_last_error())
        try:
            times = [c.c_uint64() for _ in range(4)]
            memory = Memory()
            memory.size = c.sizeof(memory)
            if not kernel.GetProcessTimes(h, *(c.byref(t) for t in times)):
                raise c.WinError(c.get_last_error())
            if not ps.GetProcessMemoryInfo(h, c.byref(memory), memory.size):
                raise c.WinError(c.get_last_error())
            result.append(dict(pid=pid, parent=parent, name=image, rss=memory.rss,
                               cpu=(times[2].value + times[3].value)/1e7))
        finally:
            kernel.CloseHandle(h)
    return result


def compile_probe(folder, reference):
    run(JDK / "javac.exe", "-encoding", "UTF-8", "-cp", reference / "*", "-d", folder,
        HERE / "WindowProbe.java", HERE / "Fixture.java")


def seed(folder, reference, count, destination):
    run(JDK / "java.exe", "-cp", f"{folder};{reference}/*",
        "io.github.raiven4ever.minnow.session.Fixture", destination, count)


def measure(folder, lib, engines, events, idle, label, require_lute):
    profile = folder / label
    db = profile / "Minnow/minnow.db"
    db.parent.mkdir(parents=True)
    shutil.copyfile(folder / "data/minnow.db", db)
    env = {**os.environ, "LOCALAPPDATA": str(profile)}
    for key in ("JAVA_TOOL_OPTIONS", "JDK_JAVA_OPTIONS", "_JAVA_OPTIONS"):
        env.pop(key, None)
    values = {}
    with (profile / "stderr.txt").open("w") as err, (profile / "events.txt").open("w") as log:
        start = time.time_ns()/1e6
        proc = subprocess.Popen([JDK / "java.exe", f"-Dminnow.engines={engines}", "-cp", f"{folder};{lib}/*",
                                 "WindowProbe", str(events)], env=env, stdin=subprocess.PIPE, stdout=subprocess.PIPE,
                                stderr=err, text=True, encoding="utf8", errors="replace")
        timeout = threading.Timer(150 + idle + 3*events, proc.kill)
        timeout.start()
        try:
            for line in proc.stdout:
                log.write(line)
                log.flush()
                if line.startswith("OBS "):
                    _, metric, value = line.split()
                    if metric == "ready_epoch_ms":
                        values["startup_ms"] = float(value)-start
                    elif metric in ("navigation_ms", "board_ms"):
                        values.setdefault(metric, []).append(float(value))
                    else:
                        values[metric] = float(value)
                if line.strip() == "IDLE":
                    try:
                        values["before"] = tree(proc.pid)
                        t = time.monotonic()
                        time.sleep(idle)
                        values["after"] = tree(proc.pid)
                        values["idle_seconds"] = time.monotonic()-t
                        if require_lute and not any(p["name"].lower() == "lute.exe" for p in values["after"]):
                            values["resource_error"] = "Expected lute.exe was not found"
                    except (OSError, KeyError) as problem:
                        values["resource_error"] = str(problem)
                    proc.stdin.write("g")
                    proc.stdin.flush()
                if line.strip() == "DONE":
                    values["done"] = True
            if proc.wait(timeout=10) or not values.get("done"):
                values["error"] = (profile / "stderr.txt").read_text(errors="replace")[-800:]
        finally:
            timeout.cancel()
            if proc.poll() is None:
                proc.kill()
            proc.wait()
            proc.stdout.close()
            proc.stdin.close()
    return values
