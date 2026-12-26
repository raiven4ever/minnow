"""Run fresh Windows and Android checks, or recompare a saved run for diagnosis."""
from io import BytesIO
import hashlib
import json
import os
from pathlib import Path
import subprocess
import sys
import tempfile
from zipfile import ZipFile

import baseline
import parity_android
from architecture import ROOT, report, scripts


def package(path, entry):
    with ZipFile(path) as artifact:
        if artifact.namelist().count(entry) != 1:
            raise ValueError(f"Expected one {entry} in {path.name}")
        with ZipFile(BytesIO(artifact.read(entry))) as bundle:
            if len(bundle.namelist()) != len(set(bundle.namelist())):
                raise ValueError("Duplicate workspace modules")
            return {name: hashlib.sha256(bundle.read(name)).hexdigest() for name in bundle.namelist()}


def workspace(root):
    source = {p.relative_to(root / "luau").as_posix(): baseline.digest(p) for p in scripts(root)}
    if not source:
        return False
    mobile = package(root / baseline.APK, "assets/features.zip")
    desktop = package(root / "desktop/build/libs/Minnow.jar", "features.zip")
    return source == mobile == desktop


def pictures(folder, ref):
    java = Path(os.environ["JAVA_HOME"]) / "bin/java.exe" if os.environ.get("JAVA_HOME") else "java"
    return subprocess.run([java, ROOT / "tools/CompareScreens.java", baseline.REFERENCE,
                           folder, *ref["screens"]]).returncode == 0


def compare(folder, ref):
    results = json.loads((folder / "results.json").read_bytes())
    missing = sorted(set(ref["tests"]) - set(results["tests"]))
    yield not missing, "Release test coverage", f"{len(ref['tests']) - len(missing)}/{len(ref['tests'])}"
    if missing:
        print("Missing tests:", *missing, sep="\n")
    yield results["trace"] == ref["android"]["trace"], "Android navigation", f"{len(results['trace'])} steps"
    yield pictures(folder, ref), "Visual parity", f"{len(ref['screens'])} screens"


def verify(ref):
    runs = ROOT / "build" / "verification"
    runs.mkdir(parents=True, exist_ok=True)
    folder = Path(tempfile.mkdtemp(dir=runs))
    print("Evidence:", folder, flush=True)
    if baseline.digest(ROOT / baseline.ENGINE) != ref["android"]["stockfish"]:
        raise ValueError("Use the same x86_64 Stockfish fixture as the reference")
    baseline.build(ROOT)
    shared = workspace(ROOT)
    print("[PASS]" if shared else "[FAIL]", "Identical source, APK and Windows feature modules")
    trace = parity_android.capture(ROOT / baseline.APK, folder / "android")
    data = baseline.collect(ROOT, folder, trace)
    (folder / "results.json").write_text(json.dumps({"tests": data["tests"], "trace": trace}, indent=2),
                                         encoding="utf-8")
    return report(compare(folder, ref)) and shared


if __name__ == "__main__":
    import argparse
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--compare", type=Path, help="Recheck saved evidence only, without certifying the checkout")
    args = parser.parse_args()
    reference = baseline.load()
    if args.compare:
        print("Saved evidence only")
        sys.exit(0 if report(compare(args.compare, reference)) else 1)
    sys.exit(0 if verify(reference) else 1)
