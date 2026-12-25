"""Verify Minnow source and Gradle boundaries without installing either SDK."""
from pathlib import Path
import re
import sys
import tempfile

ROOT = Path(__file__).resolve().parents[1]
BASE = "io.github.raiven4ever.minnow."
MODULES = ("app", "desktop", "core")
ALIASES = {"app": ("app", "android"), "desktop": ("desktop", "pc"), "core": ("core",)}
STRIP = re.compile(r'//[^\n]*|/\*.*?\*/|""".*?"""|"(?:\\.|[^"\\])*"|\'(?:\\.|[^\'\\])*\'', re.S)
QUALIFIED = re.compile(r'(?<![\w.])(?:[a-zA-Z_]\w*\.)+[a-zA-Z_*]\w*')


def sources(root):
    for module in MODULES:
        for path in (root / module / "src").rglob("*"):
            if path.suffix in (".kt", ".java"):
                text = STRIP.sub(" ", path.read_text(encoding="utf-8-sig")).replace(chr(96), "")
                text = re.sub(r"\s*\.\s*", ".", text)
                package = re.search(r"(?m)^\s*package\s+([\w.]+)", text)
                yield module, path, package[1] if package else "", text


def uses_compose(text):
    imported = re.findall(r"(?m)^\s*import\s+(?:androidx|org\.jetbrains)\.compose\.([\w.*]+)(?:[ \t]+as[ \t]+(\w+))?", text)
    body = re.sub(r"(?m)^\s*(?:import|package)\s+.*", "", text)
    if re.search(r"\b(?:androidx|org\.jetbrains)\.compose\.", body):
        return True
    names = {alias or name.split(".")[-1] for name, alias in imported}
    if "*" in names:
        names.update(("Composable", "remember", "CompositionLocalProvider", "application", "Window", "Color"))
    return any(re.search(r"\b" + re.escape(name) + r"\b", body) for name in names - {"*"})


def audit(root):
    files = list(sources(root))
    owners = {}
    for module, path, package, _ in files:
        if package:
            owners.setdefault(package, set()).add(module)
    for module, path, package, text in files:
        denied = set(MODULES) - {module, "core"}
        forbidden = tuple(BASE + name + "." for target in denied for name in ALIASES[target])
        if module != "app":
            forbidden += (BASE + "ui.", BASE + "MainActivity", "android.", "dalvik.")
        if module == "core":
            forbidden += ("androidx.", "java.awt.", "javax.swing.", "org.jetbrains.skia.", BASE + "R.")
        if package.startswith(BASE + "chess"):
            forbidden += (BASE + "engine.", BASE + "training.", BASE + "session.")
        if package.startswith(BASE + "engine"):
            forbidden += (BASE + "training.", BASE + "session.")
        if package.startswith(BASE + "training"):
            forbidden += (BASE + "session.",)
        if module == "desktop" and path.suffix == ".java":
            forbidden += ("javax.swing.", "java.awt.Window", "java.awt.Frame", "java.awt.Dialog", "java.awt.Button")
        if path.suffix == ".java":
            forbidden += ("androidx.compose.", "org.jetbrains.compose.")
        if path.suffix == ".kt" and (module == "core" or not uses_compose(text)):
            yield path, "Kotlin requires Compose"
        for name in set(QUALIFIED.findall(text)):
            owner = owners.get(name.rpartition(".")[0], set())
            if name.startswith(forbidden) or name != package and owner and owner <= denied:
                yield path, name
    for module in MODULES:
        denied = set(MODULES) - {module, "core"}
        for path in (root / module).rglob("*.gradle*"):
            if not path.is_file() or "build" in path.parts or ".gradle" in path.parts:
                continue
            text = re.sub(r"(?m)^\s*//.*", "", path.read_text(encoding="utf8")).replace("\\", "/")
            for target in denied:
                for alias in ALIASES[target]:
                    pattern = r"""(?:[/:]|projects\.)""" + alias + r"""(?=['"/:.)\s]|$)"""
                    if re.search(pattern, text):
                        yield path, "Gradle reference to " + alias


def fixtures():
    with tempfile.TemporaryDirectory() as tmp:
        root = Path(tmp)
        for module in MODULES:
            (root / module / "src").mkdir(parents=True)
        cases = {
            "app/src/A.java": "import static " + BASE + "desktop.Main.*;",
            "desktop/src/B.kt": "import androidx.compose.runtime.Composable\nimport " + BASE + "android.Mobile as Other",
            "core/src/Logic.java": "class Logic { android /* nested */ .content.Context ctx; }",
            "desktop/src/C.java": "class C { " + BASE + "android.Mobile phone; }",
            "core/build.gradle": "implementation project(':app')",
            "app/build.gradle.kts": 'implementation(project(":desktop"))',
            "desktop/settings.gradle": "includeBuild('../app')",
            "desktop/src/Unused.kt": "import androidx.compose.runtime.Composable\nclass Unused",
            "desktop/src/Widget.java": "import javax.swing.JFrame;",
            "desktop/src/Bad.kt": "// import androidx.compose.runtime.Composable",
        }
        for name, text in cases.items():
            (root / name).write_text(text, encoding="utf8")
        (root / "desktop/src/Fine.java").write_text('// android.os.Bundle\nclass Fine { String x="android.os.Build"; }')
        errors = {path.relative_to(root).as_posix() for path, _ in audit(root)}
        if errors != set(cases):
            raise RuntimeError("Boundary fixtures failed: " + str(errors ^ set(cases)))


if __name__ == "__main__":
    fixtures()
    issues = list(audit(ROOT))
    for file, problem in issues:
        print(file.relative_to(ROOT), problem)
    if issues:
        sys.exit(1)
    print("Platform boundaries and negative fixtures passed.")
