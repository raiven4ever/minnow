"""Run only on a dedicated, disposable AVD. Never install to a connected phone."""
from contextlib import contextmanager
import re
import subprocess
import time
import parity_android
from .builds import PKG, SDK, run

SERIAL = "emulator-5588"
ADB = SDK / "platform-tools/adb.exe"
DRIVER = "dev.minnow.benchmark"


def adb(*args):
    return run(ADB, "-s", SERIAL, *args, timeout=300)


@contextmanager
def device(folder, driver):
    if SERIAL in run(ADB, "devices"):
        raise RuntimeError(f"{SERIAL} is occupied")
    with (folder / "emulator.log").open("wb") as log:
        process = subprocess.Popen([SDK / "emulator/emulator.exe", "-avd", parity_android.AVD,
                                    "-port", "5588", "-read-only", "-no-snapshot", "-no-window",
                                    "-no-audio", "-wipe-data", "-gpu", "swiftshader_indirect"],
                                   stdout=log, stderr=subprocess.STDOUT)
        try:
            deadline = time.monotonic() + 420
            while time.monotonic() < deadline:
                if process.poll() is not None:
                    raise RuntimeError("AVD exited, see emulator.log")
                try:
                    if subprocess.run([ADB, "-s", SERIAL, "shell", "getprop", "sys.boot_completed"],
                                      capture_output=True, timeout=20).stdout.strip() == b"1":
                        if adb("emu", "avd", "name").splitlines()[0] != parity_android.AVD:
                            raise ValueError("Unexpected AVD")
                        adb("shell", "input", "keyevent", "82")
                        adb("install", driver)
                        break
                except (RuntimeError, subprocess.TimeoutExpired) as error:
                    # ADB can briefly reconnect after boot. Only retry setup, never timed input.
                    if isinstance(error, RuntimeError) and "device offline" not in str(error):
                        raise
                time.sleep(3)
            else:
                raise RuntimeError("AVD did not boot")
            yield {"avd": parity_android.AVD, "serial": SERIAL,
                   "fingerprint": adb("shell", "getprop", "ro.build.fingerprint"),
                   "display": adb("shell", "wm", "size")}
        finally:
            if process.poll() is None:
                subprocess.run([ADB, "-s", SERIAL, "emu", "kill"], timeout=20, capture_output=True)
                try:
                    process.wait(timeout=30)
                except subprocess.TimeoutExpired:
                    process.terminate()


def parse_time(value):
    total = 0
    if "." not in value:
        raise ValueError("No subsecond CPU counter")
    for part in value.split(":"):
        total = total * 60 + float(part)
    return total


def sample(line):
    pid, parent, rss, cpu, name = line.split(None, 4)
    return dict(pid=int(pid), parent=int(parent), name=name, rss=int(rss)*1024, cpu=parse_time(cpu))


def seeded(output, expected):
    return (re.findall(r"(?m)^INSTRUMENTATION_RESULT: fixture_sha256=([0-9a-f]{64})\s*$", output) == [expected]
            and output.splitlines()[-1].strip() == "INSTRUMENTATION_CODE: -1")


def measure(apk, events, idle, log, expected):
    if SERIAL not in run(ADB, "devices"):
        raise RuntimeError("AVD stopped")
    adb("install", "-r", apk)
    # No timed launch starts until the app-private copy matches the verified host fixture.
    for attempt in range(3):
        if "Success" not in adb("shell", "pm", "clear", PKG):
            raise RuntimeError("App data reset failed")
        result = adb("shell", "am", "instrument", "-w", DRIVER + "/.Seed")
        log.with_suffix(f".seed-{attempt}.txt").write_text(result, encoding="utf8")
        adb("shell", "am", "force-stop", PKG)
        if seeded(result, expected):
            break
        time.sleep(1)
    else:
        raise RuntimeError("Database seed could not be verified. " + result)
    time.sleep(2)
    result = adb("shell", "am", "instrument", "-w", "-e", "events", events,
                 "-e", "idle", int(idle * 1000), DRIVER + "/.Probe")
    log.write_text(result, encoding="utf8")
    run_data = {"fixture_sha256": expected, "seed_attempts": attempt + 1}
    raw = {}
    for name, v in re.findall(r"INSTRUMENTATION_STATUS: obs=(\w+) (.+)", result):
        v = v.strip()
        if name in ("board_ms", "navigation_ms"):
            run_data.setdefault(name, []).append(float(v))
        elif name in ("startup_ms", "library_ms"):
            run_data[name] = float(v)
        elif name in ("before", "after"):
            raw.setdefault(name, []).append(v)
        else:
            raw[name] = v
    run_data["done"] = raw.get("done") == "1" and "INSTRUMENTATION_CODE: 0" in result
    if not run_data["done"]:
        run_data["error"] = raw.get("failure", "Incomplete Android probe")
        log.with_suffix(".log").write_text(adb("logcat", "-d", "-t", "60", "-s", "MinnowLuau", "AndroidRuntime:E"), encoding="utf8")
    try:
        for k in ("before", "after"):
            run_data[k] = [sample(row) for row in raw[k]]
            if int(raw[k+"_root"]) not in {p["pid"] for p in run_data[k]}:
                raise ValueError("Missing application process")
        run_data["idle_seconds"] = (int(raw["after_time"]) - int(raw["before_time"])) / 1e9
    except (KeyError, ValueError) as error:
        run_data["resource_error"] = str(error)
    return run_data
