"""Capture real Analysis square semantics and the native board on a disposable AVD."""
import json
import hashlib
from benchmark.builds import JDK
from pathlib import Path
import re
import subprocess
import time
import xml.etree.ElementTree as ET

import baseline
from benchmark import device
import parity_android as ui

ROOT = baseline.ROOT


def squares(expected):
    for _ in range(10):
        time.sleep(.5)
        xml = ui.adb("exec-out", "uiautomator dump /data/local/tmp/board.xml >/dev/null && cat /data/local/tmp/board.xml")
        nodes = {}
        for node in ET.fromstring(xml).iter("node"):
            label = node.get("content-desc", "")
            if re.match(r"^[a-h][1-8] ", label):
                nodes[label[:2]] = dict(label=label, selected=node.get("selected"),
                                        bounds=list(map(int, re.findall(r"\d+", node.get("bounds")))))
        if len(nodes) == 64 and expected(nodes):
            return nodes
    raise RuntimeError(str(nodes))


def center(nodes, key):
    l, t, r, b = nodes[key]["bounds"]
    return str((l+r)//2), str((t+b)//2)


def click(label):
    x, y, r, b = map(int, re.findall(r"\d+", ui.screen(label)[label]))
    ui.adb("shell", "input", "tap", str((x + r) // 2), str((y + b) // 2))


def capture(folder, drag=False):
    folder.mkdir(parents=True, exist_ok=False)
    ui.SERIAL = device.SERIAL
    with device.device(folder, ROOT / baseline.APK):
        ui.adb("shell", "am", "start", "-W", "-n", ui.PACKAGE + "/.MainActivity")
        click("Analysis")
        nodes = squares(lambda n: "white pawn" in n["e2"]["label"])
        for name in ("initial", "selected", "moved"):
            if name == "selected":
                ui.adb("shell", "input", "tap", *center(nodes, "e2"))
                nodes = squares(lambda n: all("legal move" in n[k]["label"] for k in ("e3", "e4")))
            if name == "moved":
                ui.adb("shell", "input", "tap", *center(nodes, "e4"))
                nodes = squares(lambda n: "white pawn" in n["e4"]["label"])
            (folder / (name+".json")).write_text(json.dumps(nodes, sort_keys=True, indent=2))
            png = folder / (name+".png")
            png.write_bytes(ui.adb("exec-out", "screencap", "-p"))
            print(name, nodes["a8"], nodes["h1"], flush=True)
        if drag:
            ui.adb("shell", "input", "swipe", *center(nodes, "e7"), *center(nodes, "e5"), "480")
            squares(lambda n: "black pawn" in n["e5"]["label"])
            print("Drag e7 to e5 passed", flush=True)
            nodes = squares(lambda n: "black pawn" in n["e5"]["label"])
            bounds = nodes["a8"]["bounds"][:2] + nodes["h1"]["bounds"][2:]
            args = []
            for phase in ("plain", "arrow", "erased", "ring", "cleared"):
                if phase != "plain":
                    dest = "f3" if phase in ("arrow", "erased") else "g1"
                    ui.adb("shell", "input", "draganddrop", *center(nodes, "g1"), *center(nodes, dest), "650")
                    squares(lambda n: n == nodes)
                png = folder / (phase + ".png")
                png.write_bytes(ui.adb("exec-out", "screencap", "-p"))
                args.extend([png, *map(str, bounds)])
            hashes = subprocess.check_output([JDK / "java.exe", ROOT / "tools/BoardPixels.java", *args], text=True)
            plain, arrow, erased, ring, cleared = hashes.splitlines()
            if plain != erased or plain != cleared or len({plain, arrow, ring}) != 3:
                raise RuntimeError("Drawing did not toggle cleanly on the live board")
            print("Direct arrow and circle drawing and erasing preserved the live position")


def fingerprints(folder):
    args, result = [], {}
    for name in ("initial", "selected", "moved"):
        nodes = json.loads((folder / (name + ".json")).read_text())
        if len(nodes) != 64:
            raise ValueError("Expected 64 squares")
        trace = json.dumps(nodes, sort_keys=True).encode()
        result[name] = {"semantics": hashlib.sha256(trace).hexdigest()}
        bounds = nodes["a8"]["bounds"][:2] + nodes["h1"]["bounds"][2:]
        args.extend([folder / (name + ".png"), *map(str, bounds)])
    pixels = subprocess.check_output([JDK / "java.exe", ROOT / "tools/BoardPixels.java", *args], text=True)
    for name, digest in zip(result, pixels.splitlines(), strict=True):
        result[name]["pixels"] = digest
    return result


if __name__ == "__main__":
    import sys
    folder = Path(sys.argv[1])
    if "--compare-only" not in sys.argv:
        capture(folder, "--drag" in sys.argv)
    actual = fingerprints(folder)
    expected = json.loads((ROOT / "verification/board-v070.json").read_text())
    if actual != expected:
        raise SystemExit(f"Board differs from v0.7.0 {actual}")
    print("Exact board pixels and all 192 square descriptions and bounds match v0.7.0")
