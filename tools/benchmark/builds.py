"""Build the checked-out application and a fresh git archive with the same toolchain."""
import hashlib
import os
from pathlib import Path
import shutil
import subprocess
import sys
import zipfile

import baseline

ROOT = baseline.ROOT
HERE = Path(__file__).resolve().parent
PKG = "io.github.raiven4ever.minnow"
JDK = Path(os.environ.get("JAVA_HOME", "")) / "bin"
SDK = Path(os.environ.get("ANDROID_HOME", ""))
BT = SDK / "build-tools/36.0.0"
ANDROID = SDK / "platforms/android-37.0/android.jar"


def run(*cmd, cwd=ROOT, timeout=900):
    proc = subprocess.run([str(c) for c in cmd], cwd=cwd, capture_output=True, timeout=timeout)
    if proc.returncode:
        raise RuntimeError(f"{cmd[0]} exited {proc.returncode}: " +
                           (proc.stdout + proc.stderr).decode(errors="replace")[-2800:])
    return proc.stdout.decode(errors="replace").strip()


def sha(path):
    with path.open("rb") as f:
        digest = hashlib.sha256()
        for chunk in iter(lambda: f.read(1024**2), b""):
            digest.update(chunk)
        return digest.hexdigest()


def release(folder):
    if sha(ROOT / baseline.ENGINE) != baseline.load()["android"]["stockfish"]:
        raise ValueError("Unexpected x86_64 Stockfish")
    root = folder / "reference"
    root.mkdir()
    baseline.export(root)
    return root


def build(root, platform):
    common = ["--max-workers=2", f"-PpythonExecutable={sys.executable}"]
    if platform == "windows":
        run(root / "desktop/gradlew.bat", "-p", "desktop", "installDist", *common, cwd=root)
        return root / "desktop/build/install/Minnow/lib"
    run(root / "gradlew.bat", ":app:assembleRelease", *common, cwd=root)
    return root / "app/build/outputs/apk/release/app-x86_64-release-unsigned.apk"


def artifact(path):
    if path.is_file():
        return {"bytes": path.stat().st_size, "sha256": sha(path)}
    files = sorted(path.glob("*.jar"))
    if not files:
        raise ValueError(f"No runtime jars in {path}")
    return {"bytes": sum(p.stat().st_size for p in files), "jars": {p.name: sha(p) for p in files}}


def engines():
    # Use the exact same external files for both distributions.
    lib = ROOT / "desktop/build"
    for exe in sorted(lib.glob("package-*/Minnow/app/engines/stockfish.exe")):
        if all((exe.parent / n).is_file() for n in ("patricia.exe", "maia3_5m.onnx")):
            return exe.parent
    raise FileNotFoundError("Specify --engines with a release Windows engines directory")


def android_packages(folder, apks):
    # Self-contained test certificate. Neither the developer nor production signing keys are accessed.
    key = folder / "test.jks"
    credentials = ["-keystore", key, "-storepass", "benchmark", "-keypass", "benchmark"]
    run(JDK / "keytool.exe", "-genkeypair", *credentials, "-alias", "bench", "-keyalg", "RSA",
        "-dname", "CN=Minnow disposable benchmark", "-validity", "7")
    classes = folder / "driver"
    classes.mkdir()
    run(JDK / "javac.exe", "-encoding", "UTF-8", "--release", "11", "-classpath", ANDROID,
        "-d", classes, HERE / "Probe.java", HERE / "Seed.java")
    run(BT / "d8.bat", "--lib", ANDROID, "--min-api", "29", "--output", classes, *classes.rglob("*.class"))
    driver = folder / "driver-unsigned.apk"
    run(BT / "aapt.exe", "package", "-M", HERE / "AndroidManifest.xml", "-I", ANDROID, "-F", driver)
    with zipfile.ZipFile(driver, "a") as z:
        z.write(classes / "classes.dex", "classes.dex")
        z.write(folder / "data/minnow.db", "assets/minnow.db")
    results = {}
    for name, apk in {**apks, "driver": driver}.items():
        dest = folder / (name + ".apk")
        run(BT / "apksigner.bat", "sign", "--ks", key, "--ks-pass", "pass:benchmark", "--out", dest, apk)
        results[name] = dest
    return results
