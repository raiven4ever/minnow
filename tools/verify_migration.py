"""Verify the migration against a locked reference. No updates to the baseline or application."""
import argparse
import subprocess
import sys
from zipfile import BadZipFile

import architecture
import baseline
import parity


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--fast", action="store_true", help="Only measure source and verify the baseline")
    args = parser.parse_args()
    ref = baseline.load()
    print(f"[PASS] Reference {ref['release']} ({ref['commit'][:12]})")
    source_ok = architecture.report(architecture.checks(architecture.ROOT, ref))
    if args.fast:
        print("[SKIP] Builds, APK/JAR comparison, tests and screenshots (--fast)")
        return source_ok
    runtime_ok = parity.verify(ref)
    return source_ok and runtime_ok


if __name__ == "__main__":
    try:
        sys.exit(0 if main() else 1)
    except (OSError, ValueError, RuntimeError, subprocess.SubprocessError, BadZipFile) as error:
        print("[FAIL] Verification incomplete:", error, file=sys.stderr)
        sys.exit(2)
