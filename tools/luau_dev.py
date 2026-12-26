"""Watch strict feature modules and atomically update a running debug build over ADB."""
import argparse
import base64
import os
from pathlib import Path
import shutil
import subprocess
import time

from luau_build import CACHE, ROOT, bundle

PACKAGE = 'io.github.raiven4ever.minnow'


def bridge(serial):
    sdk = os.environ.get('ANDROID_HOME') or os.environ.get('ANDROID_SDK_ROOT')
    adb = shutil.which('adb') or str(Path(sdk or '') / 'platform-tools' / 'adb')
    return [adb, '-s', serial] if serial else [adb]


def reload_features(adb):
    output = CACHE / 'preview.zip'
    bundle(output)
    # The debug-only observer reacts to the final rename, never a partial write.
    command = ("run-as " + PACKAGE + " sh -c 'mkdir -p files && "
               "base64 -d >files/features.tmp && mv files/features.tmp files/features.zip'")
    data = base64.b64encode(output.read_bytes())
    subprocess.run([*adb, 'shell', '-T', command], input=data, check=True, timeout=10)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--serial', help='ADB device serial')
    parser.add_argument('--once', action='store_true')
    args = parser.parse_args()
    adb = bridge(args.serial)
    last = None
    print('Watching luau/ — open the debug app. Runtime errors appear in adb logcat -s MinnowLuau.')
    while True:
        stamp = {p: p.stat().st_mtime_ns for p in (ROOT / 'luau').rglob('*') if p.is_file()}
        if stamp != last:
            last = stamp
            try:
                reload_features(adb)
                print('Sent features.zip', flush=True)
            except (OSError, subprocess.SubprocessError, SystemExit) as exc:
                if args.once:
                    raise
                print(f'Reload skipped: {exc}', flush=True)
            if args.once:
                break
        time.sleep(0.1)


if __name__ == '__main__':
    main()
