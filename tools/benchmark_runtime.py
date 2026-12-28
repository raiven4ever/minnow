"""Compare unmodified Minnow application builds. See verification/BENCHMARK.md."""
import argparse
import contextlib
import csv
import json
import os
from pathlib import Path
import platform
import shutil
import sqlite3
import subprocess
import tempfile
import time

import baseline
from benchmark import builds, device, report, windows
from benchmark.builds import ROOT, HERE, JDK, run, sha

VERSIONS = ("reference", "rewrite")


def resources(sample):
    if "resource_error" in sample:
        return
    try:
        start, end = sample["before"], sample["after"]
        elapsed = sample["idle_seconds"]
        if not start or elapsed <= 0 or any(p["rss"] <= 0 for p in start + end):
            raise ValueError("Missing resource counters")
        if {p["pid"] for p in start} != {p["pid"] for p in end}:
            raise ValueError("Process tree changed or missing")
        first = {p["pid"]: p["cpu"] for p in start}
        cpu = [p["cpu"] - first[p["pid"]] for p in end]
        if min(cpu) < 0:
            raise ValueError("Counter reset")
        sample["idle_cpu_pct"] = sum(cpu) * 100 / elapsed
        sample["rss_mib"] = sum(p["rss"] for p in end) / 2**20
    except (KeyError, ValueError) as error:
        sample["resource_error"] = str(error)


def prepare_fixture(folder, reference):
    windows.compile_probe(folder, reference)
    windows.seed(folder, reference, 1000, folder / "data")
    db = folder / "data/minnow.db"
    with contextlib.closing(sqlite3.connect(db.as_uri() + "?mode=ro", uri=True)) as connection:
        count = connection.execute("SELECT count(*) FROM library WHERE game=1 AND deleted=0").fetchone()[0]
        if count != 1000:
            raise ValueError("Incomplete library")
    return {"sha256": sha(db), "games": count}


def diagnostic(folder, lib):
    run(JDK / "javac.exe", "-cp", lib / "*", "-d", folder, HERE / "RoundTrips.java")
    copy = folder / "diagnostic"
    copy.mkdir()
    shutil.copyfile(folder / "data/minnow.db", copy / "minnow.db")
    result = run(JDK / "java.exe", "-cp", f"{folder};{lib}/*",
                 "io.github.raiven4ever.minnow.session.RoundTrips", copy, timeout=90)
    fields = ("items", "round_trips", "library.description", "frame_bytes")
    rows = [dict(zip(fields, map(int, row), strict=True)) for row in csv.reader(result.splitlines())]
    if [row["items"] for row in rows] != [0, 1, 10, 100, 500, 1000]:
        raise ValueError("Incomplete Library diagnostic")
    return rows


def save(folder, data):
    for name, value in (("raw", data), ("summary", report.analyze(data))):
        path = folder / (name + ".json")
        tmp = path.with_suffix(".tmp")
        tmp.write_text(json.dumps(value, indent=2, allow_nan=False), encoding="utf8")
        tmp.replace(path)


def trials(folder, data, target, sample):
    group = data[target]
    for index in range(data["requested_pairs"]):
        pair = {}
        group["pairs"].append(pair)
        for key in VERSIONS[::1 if index % 2 == 0 else -1]:
            label = f"{target}-{index+1:02d}-{key}"
            print(label, flush=True)
            try:
                observation = sample(key, label)
                resources(observation)
                for field in ("error", "resource_error"):
                    if field in observation:
                        print(field, observation[field], flush=True)
            except (OSError, RuntimeError, ValueError, subprocess.SubprocessError) as e:
                observation = {"error": str(e)}
                print("Unavailable", e, flush=True)
            pair[key] = observation
            save(folder, data)
        if all("error" in x for x in pair.values()):
            break


def compare(folder, data, target, roots, reference, options):
    group = data[target] = {"pairs": [], "verified": False}
    paths = {}
    for key, root in roots.items():
        paths[key] = reference if target == "windows" and key == "reference" else builds.build(root, target)
    group["packages"] = {key: builds.artifact(path) for key, path in paths.items()}
    if target == "windows":
        engines = options.engines.resolve() if options.engines else builds.engines()
        group["engine_files"] = {n: sha(engines / n) for n in ("stockfish.exe", "patricia.exe", "maia3_5m.onnx")}
        try:
            group["sdk_scaling"] = diagnostic(folder, paths["rewrite"])
        except (OSError, RuntimeError, ValueError, subprocess.SubprocessError) as e:
            group["diagnostic_error"] = str(e)
            print("SDK call counts unavailable", e, flush=True)
        with windows.visible_desktop():
            trials(folder, data, target, lambda key, label:
                   windows.measure(folder, paths[key], engines, options.events, options.idle, label, key == "rewrite"))
    else:
        signed = builds.android_packages(folder, paths)
        with device.device(folder, signed["driver"]) as info:
            group["device"] = info
            trials(folder, data, target, lambda key, label:
                   device.measure(signed[key], options.events, options.idle, folder / (label + ".txt"),
                                  data["fixture"]["sha256"]))
    group["verified"] = (all(builds.artifact(paths[k]) == group["packages"][k] for k in VERSIONS)
                         and sha(folder / "data/minnow.db") == data["fixture"]["sha256"])


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--platform", choices=("both", "windows", "android"), default="both")
    parser.add_argument("--pairs", type=int, default=10)
    parser.add_argument("--events", type=int, default=20)
    parser.add_argument("--idle", type=int, default=15, help="idle seconds per launch")
    parser.add_argument("--engines", type=Path)
    parser.add_argument("--report", type=Path, help="reassess a saved raw.json without launching apps")
    opts = parser.parse_args()
    if opts.pairs < 1 or opts.events < 2 or opts.events % 2 or opts.idle < 1:
        parser.error("Use positive pairs, an even number of events and a positive idle interval")
    if opts.report:
        summary = report.analyze(json.loads(opts.report.read_text(encoding="utf8")))
    else:
        base = ROOT / "build/runtime-benchmarks"
        base.mkdir(parents=True, exist_ok=True)
        folder = Path(tempfile.mkdtemp(dir=base))
        print("Evidence", folder, flush=True)
        data = {"reference_commit": baseline.COMMIT, "requested_pairs": opts.pairs, "events": opts.events,
                "idle": opts.idle, "started": time.time(), "os": platform.platform(), "cpu": platform.processor(),
                "cores": os.cpu_count(), "target": opts.platform}
        try:
            data["head"] = run("git", "rev-parse", "HEAD")
            data["java"] = run(JDK / "java.exe", "--version")
            roots = dict(reference=builds.release(folder), rewrite=ROOT)
            reference = builds.build(roots["reference"], "windows")
            data["fixture"] = prepare_fixture(folder, reference)
            for target in ("windows", "android") if opts.platform == "both" else (opts.platform,):
                try:
                    compare(folder, data, target, roots, reference, opts)
                except (OSError, RuntimeError, ValueError, subprocess.SubprocessError) as e:
                    data[target]["error"] = str(e)
                    print(target, "unavailable", e)
                save(folder, data)
        except (OSError, RuntimeError, ValueError, subprocess.SubprocessError) as e:
            data["error"] = str(e)
            print("Unavailable", e)
        save(folder, data)
        summary = report.analyze(data)
    report.show(summary)
    return assessment_exit(summary, opts.platform)


def assessment_exit(summary, target):
    """Require measurement coverage. Statistical direction is advisory."""
    platforms = ("windows", "android") if target == "both" else (target,)
    for platform_name in platforms:
        result = summary["platforms"][platform_name]
        if ("unavailable" in result or "package_size" not in result
                or any("delta" not in result["metrics"][metric] for metric in report.METRICS)):
            return 2
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
