"""Report approximate physical lines of production code and optionally enforce a Luau share."""
import argparse
from collections import Counter
from pathlib import Path
import re

ROOT = Path(__file__).resolve().parents[1]
SOURCES = ("core/src/main", "app/src/main", "app/src/release", "desktop/src/main", "shared", "native", "luau")
LANGUAGES = {".java": "Java", ".kt": "Kotlin", ".cpp": "C++", ".h": "C++", ".hpp": "C++", ".cc": "C++", ".c": "C", ".luau": "Luau"}
QUOTED = r'''"(?:\\.|[^"\\\n])*"|'(?:\\.|[^'\\\n])*' '''.strip()
JVM = re.compile(r'""".*?"""|' + QUOTED + r'|//[^\n]*|/\*.*?\*/', re.S)
LUAU = re.compile(QUOTED + r'|\x60(?:\\.|[^\x60\\])*\x60|(?:--)?\[(=*)\[.*?\]\1\]|--[^\n]*', re.S)


def sloc(source, luau):
    def strip_comment(match):
        value = match.group()
        if value.startswith(("--", "//", "/*")):
            return "\n" * value.count("\n")
        return value

    code = (LUAU if luau else JVM).sub(strip_comment, source)
    return sum(bool(line.strip()) for line in code.splitlines())


TEST = re.compile(r"(^|[./_-])(tests?|specs?|__tests__)([./_-]|$)", re.I)
EXCLUDED = {"generated", "third_party", "vendor", "vendored", "node_modules"}


def sources(root):
    for directory in SOURCES:
        for path in (root / directory).rglob("*"):
            if not path.is_file() or path.suffix.lower() not in LANGUAGES:
                continue
            rel = path.relative_to(root)
            if EXCLUDED.intersection(x.lower() for x in rel.parts):
                continue
            if TEST.search(rel.as_posix()) and rel.parts[0] == "luau":
                continue
            yield path


def measure(root=ROOT):
    counts = Counter()
    for path in sources(root):
        kind = LANGUAGES[path.suffix.lower()]
        if kind == "Luau" and path.is_relative_to(root / "luau/sdk"):
            kind = "Luau SDK"
        counts[kind] += sloc(path.read_text(encoding="utf-8-sig"), kind.startswith("Luau"))
    return counts


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--min", type=float, help="Fail below this percentage of production code in Luau")
    args = parser.parse_args()
    if args.min is not None and not 0 <= args.min <= 100:
        parser.error("--min must be between 0 and 100")
    counts = measure()
    total = sum(counts.values())
    if not total:
        parser.error("No production source files found")
    for name, count in counts.most_common():
        print(f"{name:14} {count:7,}  {count / total:7.2%}")
    print(f"{'Total':14} {total:7,}")
    share = 100 * (counts["Luau"] + counts["Luau SDK"]) / total
    print(f"All Luau        {share:.2f}%")
    print(f"Non-SDK Luau    {counts['Luau'] / total:.2%}")
    if args.min is not None and share < args.min:
        print(f"Below the {args.min:g}% minimum")
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
