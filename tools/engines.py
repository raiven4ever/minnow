"""Fetch pinned offline inference assets for Gradle's prepareEngines task."""
import argparse
import hashlib
from pathlib import Path
import subprocess
import tarfile
import tempfile

root = Path(__file__).resolve().parents[1] / "app/src/main"
parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("--offline", action="store_true", help="Only verify local files")
args = parser.parse_args()


def fetch(url, member, target, digest):
    destination = root / target
    if destination.exists() and hashlib.sha256(destination.read_bytes()).hexdigest() == digest:
        return
    if args.offline:
        raise SystemExit(f"{target} is missing or failed verification. Run Gradle without --offline to download it.")
    print(f"Downloading {target}", flush=True)
    destination.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=destination.parent) as tmp:
        archive = Path(tmp) / "archive"
        subprocess.run(["curl", "-fsSL", "--retry", "3", url, "-o", str(archive)], check=True)
        with tarfile.open(archive) as tar:
            data = tar.extractfile(member).read()
        if hashlib.sha256(data).hexdigest() != digest:
            raise ValueError(f"Checksum mismatch for {member}")
        output = Path(tmp) / "verified"
        output.write_bytes(data)
        output.replace(destination)


fetch("https://github.com/official-stockfish/Stockfish/releases/download/sf_19/stockfish-android-arm64-universal.tar.gz",
      "stockfish/stockfish-android-arm64-universal", "jniLibs/arm64-v8a/libstockfish.so",
      "ffd8fc2004d3d19f9fdab95d84c92709aea92e8d3af405eda0b281b23cf1daf8")
fetch("https://registry.npmjs.org/maia3-js/-/maia3-js-0.2.0.tgz",
      "package/models/maia3_5m.onnx", "assets/maia3_5m.onnx",
      "f7bd01b3e41dceb5e93eb9f4c61e9c4db8b35411effd1d8c984b006cd74bb804")
