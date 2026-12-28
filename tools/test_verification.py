"""Verification-tool fixtures. Never touch the installed app or regenerate approved references."""
from io import BytesIO
import json
from pathlib import Path
import shutil
import tempfile
import unittest
from unittest.mock import patch
from zipfile import ZipFile

import architecture
import baseline
from luau_share import sloc
import parity


class VerificationTest(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)
        self.ref = baseline.load()

    def test_manifest_and_images_are_locked(self):
        copy = self.root / "ref"
        shutil.copytree(baseline.REFERENCE, copy)
        with patch.object(baseline, "REFERENCE", copy):
            (copy / "android/Home.png").write_bytes(b"wrong")
            with self.assertRaisesRegex(ValueError, "image changed"):
                baseline.load()
            (copy / "manifest.json").write_bytes(b"{}")
            with self.assertRaisesRegex(ValueError, "manifest changed"):
                baseline.load()
        with self.assertRaises(FileExistsError):
            baseline.capture(copy)

    def test_metrics_are_informational(self):
        for total in (1, 10619, 20000):
            with patch.object(architecture, "measure", return_value={"Java": total}):
                stream = architecture.checks(self.root, self.ref)
                rows = [next(stream), next(stream)]
                self.assertTrue(all(status is None for status, _, _ in rows))
                self.assertTrue(architecture.report(rows))
                self.assertFalse(architecture.report(rows + [(False, "negative fixture", "")]))

    def test_language_responsibilities(self):
        from ownership import violations
        for path, source in [
            ("app/src/main/s.py", "pass"),
            ("core/src/main/Workspace.java", 'frame.get("board")'),
            ("luau/features/a.luau", 'UI.board("study")'),
            ("shared/Ui.kt", "import androidx.compose.runtime.Composable\n@Composable fun BoardPreview() {}"),
            ("shared/presentation/board/Input.kt", 'import androidx.compose.runtime.Composable\n@Composable fun x() = "study"'),
            ("luau/features/a.luau", 'require(path)'),
            ("luau/features/a.luau", 'require("@minnow/" .. name)'),
            ("core/src/main/Data.java", "class Navigation {}"),
            ("shared/Ui.kt", "import androidx.compose.runtime.Composable\n@Composable fun x() = ProcessBuilder()"),
            ("native/vm.cpp", "sqlite3_open(name, db);"),
            ("app/src/main/test.cpp", "int x;"),
            ("luau/features/home/a.luau", 'require("@minnow/bridge")'),
            ("luau/features/home/a.luau", 'require("../../sdk/wire")'),
            ("luau/sdk/a.luau", 'require("../features/home")'),
            ("luau/sdk/stdio.luau", 'io.open(path)'),
            ("luau/features/home/a.luau", "io.read()"),
        ]:
            with self.subTest(path=path, source=source):
                self.assertTrue(list(violations(path, source)))
        self.assertFalse(list(violations("luau/sdk/stdio.luau", "io.write(packet)")))

    def test_review_is_bound_to_sources(self):
        from ownership import inspect
        check = lambda: list(inspect(self.root))[-1]
        self.assertFalse(check()[0])
        review = self.root / "verification/OWNERSHIP.md"
        review.parent.mkdir()
        sections = ["Luau", "Java", "Kotlin", "C++", "Python", "Cross-platform"]
        review.write_text("Reviewed production SHA-256 " + check()[2] +
                          "".join(f"\n## {lang}\nTest evidence\n" for lang in sections))
        self.assertTrue(check()[0])
        (self.root / "luau").mkdir()
        (self.root / "luau/main.luau").write_text("--!strict\nreturn {}")
        self.assertFalse(check()[0])

    def test_measures_and_boundaries(self):
        self.assertEqual(sloc('// header\n\n/* block\n*/\n"//"\n', False), 1)
        self.assertEqual(sloc('-- header\n--[[blank]]\n"--"\n', True), 1)
        paths = ["luau/features/sample/main.luau", "app/src/main/Sample.java"]
        for path in paths:
            (self.root / path).parent.mkdir(parents=True)
        (self.root / paths[0]).write_text("--!strict\none\ntwo")
        (self.root / paths[1]).write_text("one\ntwo\nthree")
        def run():
            with patch("architecture.subprocess.check_output", return_value="\0".join(paths).encode()):
                return {label: passed for passed, label, _ in architecture.checks(self.root, {"lines": {"x": 8},
                                                                                            "duplicates": 0})}
        self.assertFalse(run()["Shared entry point"])
        (self.root / "luau/main.luau").write_text("--!strict\nreturn {}")
        result = run()
        self.assertTrue(all(v for k, v in result.items() if v is not None and k != "Semantic ownership review"))
        paths.append("unexpected.luau")
        (self.root / paths[-1]).touch()
        (self.root / paths[1]).write_text("one\ntwo\nthree\nfour")
        result = run()
        self.assertFalse(result["Luau isolation"])
        (self.root / "luau/features/example.spec.luau").touch()
        self.assertFalse(run()["Luau test conventions"])

    def test_packages_must_match_disk_and_each_other(self):
        folder = self.root / "luau/features"
        folder.mkdir(parents=True)
        (folder / "sample.luau").write_bytes(b"original")
        def pack(name, entry, payload):
            data = BytesIO()
            with ZipFile(data, "w") as bundle:
                bundle.writestr("features/sample.luau", payload)
            path = self.root / name
            path.parent.mkdir(parents=True, exist_ok=True)
            with ZipFile(path, "w") as archive:
                archive.writestr(entry, data.getvalue())
        pack(baseline.APK, "assets/features.zip", b"original")
        jar = "desktop/build/libs/Minnow.jar"
        pack(jar, "features.zip", b"original")
        self.assertTrue(parity.workspace(self.root))
        pack(jar, "features.zip", b"different")
        self.assertFalse(parity.workspace(self.root))

    def test_broken_replay(self):
        (self.root / "results.json").write_text(json.dumps({"tests": [], "trace": []}))
        with patch.object(parity, "pictures", return_value=True), patch("builtins.print"):
            checks = list(parity.compare(self.root, dict(self.ref, tests=["example"])))
            self.assertFalse(checks[0][0])
            self.assertFalse(checks[1][0])
        (self.root / "android").mkdir()
        shutil.copyfile(baseline.REFERENCE / "android/Modes.png", self.root / "android/Home.png")
        print("Expected mismatch for the negative image fixture", flush=True)
        self.assertFalse(parity.pictures(self.root, {"screens": ["android/Home.png"]}))


if __name__ == "__main__":
    unittest.main()
