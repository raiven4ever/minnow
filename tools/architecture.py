"""Fast source checks. Packaging and runtime checks live in parity.py."""
import re
import subprocess

import boundaries
from luau_share import ROOT, TEST, JVM, measure

FEATURES = {"analysis", "home", "importing", "library", "practice", "survival"}


def scripts(root):
    for path in (root / "luau").rglob("*"):
        if path.is_file() and path.suffix.lower() in (".luau", ".lua"):
            yield path


def duplicate_features(root):
    """Find host feature files with at least 12 matching consecutive code lines."""
    windows = {}
    matches = set()
    for module in ("app", "desktop"):
        for path in (root / module / "src/main").rglob("*.kt"):
            if path.parent.name not in FEATURES:
                continue
            code = JVM.sub(lambda m: "" if m[0].startswith("/") else m[0],
                           path.read_text(encoding="utf-8-sig"))
            lines = [re.sub(r"\s+", " ", s.strip()).replace("minnow.desktop.", "minnow.")
                     for s in code.splitlines() if len(s.strip()) > 3
                     and not s.startswith(("import ", "package "))]
            for i in range(len(lines) - 11):
                block = tuple(lines[i:i + 12])
                if module == "app":
                    windows[block] = path
                elif block in windows:
                    matches.add((windows[block].name, path.name))
    return sorted(matches)


def checks(root, baseline):
    counts = measure(root)
    total = sum(counts.values())
    release = sum(baseline["lines"].values())
    # Largest whole line count strictly below three quarters, including exact multiples of four.
    limit = (3 * release - 1) // 4
    luau = counts.get("Luau", 0) + counts.get("Luau SDK", 0)
    yield total > 0 and luau * 100 >= 40 * total, "Luau ownership", (
        f"{luau:,}/{total:,} ({luau / max(total, 1):.2%}, minimum 40%, SDK {counts.get('Luau SDK', 0)})")
    yield 0 < total <= limit, "Production size", (
        f"{total:,} lines, maximum {limit:,} (strictly below 75% of {release:,})")
    files = subprocess.check_output(["git", "ls-files", "-z", "--cached", "--others",
                                     "--exclude-standard"], cwd=root).decode().split("\0")
    outside = [f for f in files if f.lower().endswith((".luau", ".lua")) and
               not f.startswith("luau/") and (root / f).is_file()]
    yield not outside, "Luau isolation", ", ".join(outside)
    tests, invalid = [], []
    for path in scripts(root):
        rel = path.relative_to(root).as_posix()
        text = path.read_text(encoding="utf-8-sig")
        if TEST.search(rel) or re.search(r"(?m)^\s*(?:describe|it|test|expect)\s*\(", text):
            tests.append(rel)
        if (path.suffix != ".luau" or not text.startswith("--!strict\n")
                or path.is_symlink() or not path.resolve().is_relative_to((root / "luau").resolve())
                or (rel != "luau/main.luau" and not rel.startswith(("luau/features/", "luau/sdk/", "luau/shared/")))):
            invalid.append(rel)
    yield not tests, "Luau test conventions", ", ".join(tests)
    yield not invalid and counts.get("Luau", 0) > 0, "Strict workspace layout", ", ".join(invalid)
    issues = [str(p.relative_to(root)) + " " + reason for p, reason in boundaries.audit(root)]
    yield not issues, "Platform boundaries", ", ".join(issues)
    pairs = duplicate_features(root)
    yield not pairs, "Repeated host feature blocks", f"{len(pairs)} file pairs, release {baseline['duplicates']}" + (
        " (" + ", ".join(a if a == b else a + "/" + b for a, b in pairs) + ")" if pairs else "")


def report(results):
    success = True
    for passed, name, detail in results:
        print(f"[{'PASS' if passed else 'FAIL'}] {name}  {detail}", flush=True)
        success &= passed
    return success


if __name__ == "__main__":
    from baseline import load
    raise SystemExit(0 if report(checks(ROOT, load())) else 1)
