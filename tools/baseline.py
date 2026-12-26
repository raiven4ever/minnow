"""Validate the pinned release by default. Explicitly capture into a NEW directory only."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile
import xml.etree.ElementTree as ET
import zipfile

from architecture import duplicate_features
from luau_share import ROOT, measure
import parity_android

TAG = "v0.6.0"
COMMIT = "1ae3c2fbbbc0bef470440d1bd585c74e57aab9f6"
REPO = "raiven4ever/minnow"
REFERENCE = ROOT / "verification" / TAG
LOCK = "3c3a904bbf98e7cef6ad81d33369407eadd40a1d9dd3758cd9955e324832630f"
APK = "app/build/outputs/apk/debug/app-x86_64-debug.apk"
WINDOWS = [f"{state}-{width}.png" for state in ("Home", "Playing") for width in (1024, 1440)]
ENGINE = "app/src/main/jniLibs/x86_64/libstockfish.so"


def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def load():
    path = REFERENCE / "manifest.json"
    if digest(path) != LOCK:
        raise ValueError("Release manifest changed. Restore the pinned baseline.")
    data = json.loads(path.read_bytes())
    if data["commit"] != COMMIT or data["release"] != TAG:
        raise ValueError("Release mismatch")
    for name, value in data["screens"].items():
        if digest(REFERENCE / name) != value:
            raise ValueError(f"Reference image changed: {name}")
    return data


def passed_tests(root):
    names = []
    for module in ("core", "desktop"):
        results = root / module / "build/test-results/test"
        cases = []
        for file in sorted(results.glob("TEST-*.xml")):
            for case in ET.parse(file).iter("testcase"):
                if any(case.find(tag) is not None for tag in ("skipped", "failure", "error")):
                    raise ValueError(f"Test did not pass: {case.get('name')}")
                cases.append(case.attrib["classname"] + "." + case.attrib["name"])
        if not cases:
            raise ValueError(f"Missing {module} test results")
        names.extend(cases)
    return sorted(names)


def build(root):
    if not (root / ENGINE).is_file():
        raise FileNotFoundError("The x86_64 Stockfish fixture is required: " + ENGINE)
    common = ["--max-workers=2", f"-PpythonExecutable={sys.executable}"]
    env = os.environ.copy()
    subprocess.run([root / "gradlew.bat", *common, ":app:assembleDebug", ":core:test", "--rerun"],
                   check=True, cwd=root, env=env)
    subprocess.run([root / "desktop/gradlew.bat", "-p", "desktop", *common, "test", "--rerun", "jar"],
                   check=True, cwd=root, env=env)


def collect(root, folder, trace):
    images = folder / "windows"
    images.mkdir()
    for name in WINDOWS:
        shutil.copyfile(root / "desktop/build/screens" / name, images / name)
    expected = ["windows/" + name for name in WINDOWS]
    expected.extend("android/" + name + ".png" for _, _, name in parity_android.FLOW if name)
    return {"release": TAG, "commit": COMMIT, "repository": REPO, "lines": dict(sorted(measure(root).items())),
            "duplicates": len(duplicate_features(root)), "tests": passed_tests(root),
            "android": {"avd": parity_android.AVD, "trace": trace, "stockfish": digest(root / ENGINE)},
            "screens": {name: digest(folder / name) for name in sorted(expected)}}


def export(root):
    archive = root.parent / "source.zip"
    subprocess.run(["git", "archive", "-o", archive, COMMIT], cwd=ROOT, check=True)
    with zipfile.ZipFile(archive) as z:
        z.extractall(root)
    for asset in (ENGINE, "app/src/main/assets/maia3_5m.onnx",
                  "app/src/main/jniLibs/arm64-v8a/libstockfish.so"):
        if (ROOT / asset).is_file():
            shutil.copyfile(ROOT / asset, root / asset)


def capture(destination):
    if destination.exists():
        raise FileExistsError("Choose a new directory. Reference replacement is disabled.")
    (ROOT / "build").mkdir(exist_ok=True)
    with tempfile.TemporaryDirectory(dir=ROOT / "build") as tmp:
        root = Path(tmp) / "src"
        export(root)
        build(root)
        evidence = Path(tmp) / "evidence"
        trace = parity_android.capture(root / APK, evidence / "android")
        manifest = collect(root, evidence, trace)
        (evidence / "manifest.json").write_text(json.dumps(manifest, indent=2) + "\n", encoding="utf8", newline="\n")
        shutil.copytree(evidence, destination, ignore=shutil.ignore_patterns("*.log"))


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--capture", type=Path, help="Rebuild the pinned Git commit and capture separately")
    args = parser.parse_args()
    if args.capture:
        capture(args.capture)
    else:
        ref = load()
        print(TAG, COMMIT, ref["lines"], len(ref["screens"]), "screens,", len(ref["tests"]), "tests")
