"""Capture a clean navigation run on a disposable Android emulator."""
import os
from pathlib import Path
import re
import subprocess
import time
import xml.etree.ElementTree as ET

PACKAGE = "io.github.raiven4ever.minnow"
AVD = "Medium_Phone_API_37.0"
PORT = 5586
SDK = Path(os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT", ""))
ADB = SDK / "platform-tools/adb.exe"
SERIAL = f"emulator-{PORT}"
# Action, required destination text, optional screenshot.
FLOW = [
    (None, "Play Standard", "Home"),
    ("Play modes", "Fischer Random", "Modes"),
    ("Reduced Material", "Play weakest combination", "Material"),
    ("Back", "Fischer Random", None),
    ("Back", "Play Standard", None),
    ("Recall", "YOUR REVIEW QUEUE", "Recall"),
    ("Settings", "Daily limits", "RecallSettings"),
    ("Daily limits", "New puzzles per day", "Limits"),
    ("Back", "Daily limits", None),
    ("Cancel", "YOUR REVIEW QUEUE", None),
    ("Statistics", "RETENTION", "Statistics"),
    ("Back", "YOUR REVIEW QUEUE", None),
    ("Open library", "Collections", "Library"),
]


def adb(*args):
    return subprocess.check_output([ADB, "-s", SERIAL, *args], timeout=60)


def screen(label):
    last = {}
    for _ in range(10):
        time.sleep(.45)
        try:
            data = adb("exec-out", "uiautomator dump /data/local/tmp/minnow.xml >/dev/null "
                       "&& cat /data/local/tmp/minnow.xml")
            nodes = ET.fromstring(data).iter("node")
            last = {n.get("text"): n.get("bounds") for n in nodes
                    if n.get("package") == PACKAGE and n.get("text")}
            if label in last:
                return last
        except (ET.ParseError, subprocess.CalledProcessError):
            continue
    raise RuntimeError(f"Expected {label!r}, saw {list(last)}")


def navigate(folder):
    folder.mkdir(parents=True, exist_ok=True)
    adb("shell", "am", "start", "-S", "-W", "-n", PACKAGE + "/.MainActivity")
    trace = []
    current = {}
    for action, label, name in FLOW:
        if action == "Back":
            adb("shell", "input", "keyevent", "4")
        elif action:
            if action not in current:
                raise RuntimeError(f"Missing {action!r} in {list(current)}")
            x, y, right, bottom = map(int, re.findall(r"\d+", current[action]))
            adb("shell", "input", "tap", str((x + right) // 2), str((y + bottom) // 2))
        current = screen(label)
        print(f"Android {action or 'Launch'} -> {label}", flush=True)
        trace.append([action, label])
        if name:
            (folder / (name + ".png")).write_bytes(adb("exec-out", "screencap", "-p"))
    return trace


def capture(apk, folder):
    if SERIAL in subprocess.check_output([ADB, "devices"]).decode():
        raise RuntimeError(f"{SERIAL} is occupied. Refusing to touch a running emulator.")
    folder.mkdir(parents=True, exist_ok=True)
    with (folder / "emulator.log").open("wb") as log:
        process = subprocess.Popen([SDK / "emulator/emulator.exe", "-avd", AVD, "-port", str(PORT),
                                    "-read-only", "-no-snapshot", "-no-window", "-no-audio",
                                    "-wipe-data", "-gpu", "swiftshader_indirect"],
                                   stdout=log, stderr=subprocess.STDOUT)
        try:
            deadline = time.monotonic() + 360
            while time.monotonic() < deadline:
                if process.poll() is not None:
                    raise RuntimeError(f"Emulator exited. See {log.name}")
                if subprocess.run([ADB, "-s", SERIAL, "shell", "getprop", "sys.boot_completed"],
                                  capture_output=True, timeout=30).stdout.strip() == b"1":
                    break
                time.sleep(3)
            else:
                raise RuntimeError("Emulator did not boot")
            adb("shell", "input", "keyevent", "82")
            adb("install", str(apk))
            return navigate(folder)
        finally:
            if process.poll() is None:
                subprocess.run([ADB, "-s", SERIAL, "emu", "kill"], timeout=15, capture_output=True)
                try:
                    process.wait(timeout=30)
                except subprocess.TimeoutExpired:
                    process.terminate()
