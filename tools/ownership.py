"""Mechanical checks and scope of the required semantic ownership review."""
import hashlib
import posixpath
import re

import boundaries
from luau_share import LUAU, SOURCES, LANGUAGES


def production(root):
    extensions = set(LANGUAGES) | {".py", ".lua", ".cxx", ".kts", ".pyw", ".hh"}
    for directory in SOURCES:
        for path in sorted((root / directory).rglob("*")):
            if path.is_file() and path.suffix.lower() in extensions:
                yield path.relative_to(root).as_posix(), path.read_text(encoding="utf-8-sig")


def violations(name, text):
    ext = name.lower().rsplit(".", 1)[-1]
    if ext in ("py", "pyw", "kts"):
        yield "development scripts cannot ship as production code"
    if name.startswith("luau/") and ext != "luau":
        yield "workspace contains non-Luau code"
    if name.startswith("native/") and ext not in ("cpp", "cc", "cxx", "h", "hpp", "hh"):
        yield "native is reserved for the C++ VM bridge"
    if ext == "luau":
        if re.search(r"""\bUI\.board\s*\(\s*['"]""", text):
            yield "boards must use typed instance data"
        # Keep import strings for resolution but skip commented-out declarations.
        source = LUAU.sub(lambda m: "" if m[0].startswith("--") else m[0], text)
        code = LUAU.sub(lambda m: " " * len(m[0]), source)
        if name == "luau/sdk/stdio.luau":
            # Only the Lute bootstrap aliases the native loader and installs the archive resolver.
            code = code.replace("local import: (string) -> any = require", " " * len("local import: (string) -> any = require"))
            code = code.replace("environment.require =", " " * len("environment.require ="))
            code = re.sub(r"\bio\.(?:read|write)\(", lambda m: " " * len(m[0]), code)
        if re.search(r"\b(?:io|os|debug|package|ffi|process|socket|filesystem)\s*[\[.]", code):
            yield "system access belongs in the host"
        if re.search(r"\b(?:loadstring|dofile|loadfile|getfenv|setfenv)\s*\(", code):
            yield "dynamic execution bypasses the archive loader"
        for call in re.finditer(r"\brequire\b", code):
            literal = re.match(r"""\s*\(\s*(["'])([^"']+)\1\s*\)""", source[call.end():])
            if not literal:
                yield "imports must use literal module names"
                continue
            request = literal[2]
            dest = posixpath.normpath("luau/sdk/" + request[8:] if request.startswith("@minnow/")
                                      else posixpath.join(posixpath.dirname(name), request))
            if not dest.startswith("luau/") or not request.startswith(("./", "../", "@minnow/")):
                yield "unsupported module " + request
            elif name.startswith("luau/sdk/") and not dest.startswith("luau/sdk/"):
                yield "SDK depends on application code"
            elif not name.startswith("luau/sdk/") and dest in {
                    "luau/sdk/bridge", "luau/sdk/wire", "luau/sdk/loader", "luau/sdk/stdio", "luau/sdk/frame"}:
                yield "use typed SDK bindings instead of " + request
        return
    code = boundaries.STRIP.sub(" ", text)
    if ext in ("cpp", "c", "cc", "cxx", "h", "hpp", "hh"):
        if not name.startswith("native/") or ext == "c":
            yield "C++ bridge code must live under native/"
        if re.search(r"\b(?:sqlite3_\w+|system|popen|fork|execv|socket|fopen)\s*\(", code):
            yield "native code cannot provide system services"
        if re.search(r"\bJava_(?!io_github_raiven4ever_minnow_sdk_Interpreter_)\w+", code):
            yield "JNI exports must belong to the interpreter"
    if ext == "kt":
        renderer = "shared/io/github/raiven4ever/minnow/presentation/board/ChessBoard.kt"
        if name != renderer and re.search(
                r"\b(?:BoardPreview|PreviewPieces|BoardFrame|ChessBoard|BoardGeometry\.placement)\b"
                r"|\bfun\s+(?:Node\.)?Board\s*\(", code):
            yield "all chessboard rendering belongs in the shared board renderer"
        if (name != renderer and re.search(r"\b(?:Canvas|drawImage|raster)\s*\(", code)
                and re.search(r'\b(?:BoardGeometry|BoardMotion|drawPiece|drawPosition)\b|"chess_', text)):
            yield "all chessboard rendering belongs in the shared board renderer"
        if "/presentation/board/" in name and re.search(
                r'\b(?:StudyApi|SurvivalApi|PlayApi|EditorApi|RecallApi|LibraryApi)\b|'
                r'"(?:study|survival|editor|recall|review|game|library|home|map)"', text):
            yield "board rendering cannot dispatch by feature"
        if name == renderer and (len(re.findall(r"\bfun Node\.Board\(", code)) != 1
                                 or len(re.findall(r"\bCanvas\(Modifier", code)) != 1):
            yield "expected one board canvas and one instance entry point"
        if re.search(r'(?:get\(|\[)\s*"page"\s*[)\]]\s*[!=]==?\s*"[^"]+"', text):
            yield "Kotlin cannot branch on the active application route"
        if not boundaries.uses_compose(code):
            yield "Kotlin requires Compose"
        if re.search(r"\b(?:java\.sql|android\.database|java\.net|ProcessBuilder|SQLiteDatabase|"
                     r"getSharedPreferences|NavHost|NavController|java\.nio\.file\.Files)\b", code):
            yield "Kotlin cannot implement storage, networking, processes or navigation"
    if ext == "java":
        if name.endswith("/Workspace.java") and re.search(r'\bPosition\b|"board"', text):
            yield "the workspace cannot resolve feature boards"
        if re.search(r"\b(?:androidx\.compose|android\.widget|android\.view|javax\.swing)\.", code):
            yield "Java cannot implement rendering"
        if re.search(r"\b(?:Practice\.Page\.|class\s+Navigation\b|enum\s+Page\b)", code):
            yield "move application route decisions to Luau"


def inspect(root):
    digest = hashlib.sha256()
    issues = []
    for name, text in production(root):
        digest.update((name + "\0" + text + "\0").encode())
        issues.extend(name + " " + problem for problem in violations(name, text))
    yield not issues, "Language responsibilities", "\n".join(sorted(set(issues)))
    review = root / "verification/OWNERSHIP.md"
    body = review.read_text(encoding="utf-8") if review.is_file() else ""
    fingerprint = digest.hexdigest()
    complete = all(re.search(r"(?m)^## " + lang + r"\s*\n\s*\S", body)
                   for lang in ("Luau", "Java", "Kotlin", r"C\+\+", "Python", "Cross-platform"))
    yield complete and ("Reviewed production SHA-256 " + fingerprint) in body, "Semantic ownership review", fingerprint
