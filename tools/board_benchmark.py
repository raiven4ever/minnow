"""Compare native board response against v0.7.0 using the production release probes."""
import argparse
import ctypes
import json
import math
import os
from pathlib import Path
import random
import shutil
import subprocess
import tempfile
import zipfile

import baseline
from benchmark import builds, device, report, windows
from benchmark_runtime import prepare_fixture, resources

REFERENCE = "07a25bf9d6f78baab4e273409d3f17f871fa6ac6"
ROOT = baseline.ROOT


def release(folder):
    root = folder / "reference"
    archive = folder / "reference.zip"
    subprocess.run(["git", "archive", "-o", archive, REFERENCE], cwd=ROOT, check=True)
    with zipfile.ZipFile(archive) as files:
        files.extractall(root)
    if builds.sha(ROOT / baseline.ENGINE) != baseline.load()["android"]["stockfish"]:
        raise ValueError("Unverified engine")
    for asset in (baseline.ENGINE, "app/src/main/assets/maia3_5m.onnx",
                  "app/src/main/jniLibs/arm64-v8a/libstockfish.so"):
        if (ROOT / asset).is_file():
            shutil.copyfile(ROOT / asset, root / asset)
    # The release build validates these archives against its own pinned digests.
    cache = root / "build/luau"
    cache.mkdir(parents=True, exist_ok=True)
    for name in ("src.zip", "windows.zip", "lute.zip"):
        archive = ROOT / "build/luau" / name
        if archive.exists():
            shutil.copyfile(archive, cache / name)
    return root


def measure(folder, data, target, paths, sample):
    artifacts = {k: builds.artifact(p) for k, p in paths.items()}
    group = data[target] = dict(packages=artifacts, pairs=[])
    observations = []
    for i in range(data["pairs"]):
        pair = {}
        group["pairs"].append(pair)
        for key in ("reference", "candidate")[::1 if i % 2 == 0 else -1]:
            label = f"{target}-{i+1:02}-{key}"
            print(label, flush=True)
            try:
                run = sample(key, label)
                resources(run)
                timings = run.get("board_ms", [])
                if (not run.get("done") or "error" in run or len(timings) != report.MIN_EVENTS
                        or not all(t > 0 and math.isfinite(t) for t in timings)):
                    print("Incomplete", run.get("error"), flush=True)
                else:
                    run["board_p95_ms"] = report.percentile(timings, .95)
                    print(run["board_p95_ms"], "ms", flush=True)
            except (OSError, RuntimeError, ValueError, subprocess.SubprocessError) as error:
                run = {"error": str(error)}
                print(error, flush=True)
            pair[key] = run
            save(folder, data)
        if all("board_p95_ms" in run for run in pair.values()):
            observations.append(tuple(pair[k]["board_p95_ms"] for k in ("reference", "candidate")))
        elif all("error" in run for run in pair.values()):
            break
    group["verified"] = (all(builds.artifact(p) == artifacts[k] for k, p in paths.items())
                         and builds.sha(folder / "data/minnow.db") == data["fixture"]["sha256"])
    group["board_p95_ms"] = report.assess(observations, group["verified"]
                                         and len(observations) == data["pairs"], random.Random(701))
    print(target, group["board_p95_ms"], flush=True)
    save(folder, data)


def save(folder, data):
    tmp = folder / "board.tmp"
    tmp.write_text(json.dumps(data, indent=2, allow_nan=False), encoding="utf8")
    tmp.replace(folder / "board.json")


def main():
    ndk = ROOT / ".gradle/android-ndk-r28c"
    if ndk.is_dir():
        os.environ.setdefault("ANDROID_NDK_HOME", str(ndk))
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--pairs", type=int, default=report.MIN_PAIRS)
    parser.add_argument("--platform", choices=["both", "windows", "android"], default="both")
    opts = parser.parse_args()
    if opts.pairs < 2:
        parser.error("At least two paired runs required")
    base = ROOT / "build/board-runs"
    base.mkdir(parents=True, exist_ok=True)
    folder = Path(tempfile.mkdtemp(dir=base))
    print("Evidence", folder, flush=True)
    reference = release(folder)
    lib = builds.build(reference, "windows")
    data = dict(reference=REFERENCE, pairs=opts.pairs, events=report.MIN_EVENTS,
                fixture=prepare_fixture(folder, lib))
    save(folder, data)
    targets = ("windows", "android") if opts.platform == "both" else (opts.platform,)
    for target in targets:
        paths = dict(reference=lib if target == "windows" else builds.build(reference, target),
                     candidate=builds.build(ROOT, target))
        if target == "windows":
            engines = builds.engines()
            with windows.visible_desktop():
                # Ask the monitor to power on. This cannot unlock the user session.
                ctypes.windll.user32.SendMessageTimeoutW(0xffff, 0x112, 0xf170, -1, 2, 1500, None)
                measure(folder, data, target, paths, lambda key, label:
                        windows.measure(folder, paths[key], engines, report.MIN_EVENTS, 10, label, True))
        else:
            signed = builds.android_packages(folder, paths)
            with device.device(folder, signed["driver"]) as info:
                data["device"] = info
                measure(folder, data, target, paths, lambda key, label:
                        device.measure(signed[key], report.MIN_EVENTS, 10, folder / (label + ".txt"),
                                       data["fixture"]["sha256"]))
    return 0 if all(data[t]["verified"] and data[t]["board_p95_ms"].get("reference", {}).get("n")
                    == opts.pairs for t in targets) else 2


if __name__ == "__main__":
    with windows.awake():
        raise SystemExit(main())
