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

    def test_release_size_cutoff(self):
        for total, expected in [(10618, True), (10619, False)]:
            with self.subTest(total=total), patch.object(architecture, "measure", return_value={"Java": total}):
                passed = next(ok for ok, name, _ in architecture.checks(self.root, self.ref)
                              if name == "Production size")
                self.assertEqual(passed, expected)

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
        self.assertTrue(all(run().values()))
        paths.append("unexpected.luau")
        (self.root / paths[-1]).touch()
        (self.root / paths[1]).write_text("one\ntwo\nthree\nfour")
        result = run()
        for key in ("Luau isolation", "Luau ownership", "Production size"):
            self.assertFalse(result[key])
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
