"""Build the embedded interpreter and check feature declarations with the same Luau release."""
from concurrent.futures import ThreadPoolExecutor
from hashlib import sha256
import os
from pathlib import Path
import platform
import subprocess
import sys
import zipfile

ROOT = Path(__file__).resolve().parents[1]
CACHE = ROOT / 'build/luau'
VERSION = '0.751'
SOURCE = '248afc92423702574d30bd0139e400adfbc299f03a39ec0358b641fca3d7dc38'
TOOLS = {
    'Windows': ('windows', '07381c4c45006cbf4e26082729163ad89a7dea41430430c5dbb1322ab99e1752'),
    'Linux': ('ubuntu', '5078ded062b0fbc9a9250974b4bcaa6cd10886c24ca4cefa75ef6ab6bd4af1e9'),
    'Darwin': ('macos', '446153455a46a700fd7edecb3b73df98e773735d4fb8fee7bc50c6af308d7091'),
}


def unpack(url, digest, name):
    directory = CACHE / digest
    if (directory / 'ready').exists():
        return directory
    directory.mkdir(parents=True, exist_ok=True)
    archive = CACHE / (name + '.zip')
    if not archive.is_file() or sha256(archive.read_bytes()).hexdigest() != digest:
        if '--offline' in sys.argv:
            raise SystemExit(f'Missing {archive}. Run once online to prepare Luau.')
        subprocess.run(['curl', '-fsSL', '--retry', '3', url, '-o', archive], check=True)
    if sha256(archive.read_bytes()).hexdigest() != digest:
        raise SystemExit(f'Luau digest mismatch for {archive}')
    with zipfile.ZipFile(archive) as source:
        source.extractall(directory)
    (directory / 'ready').touch()
    return directory


def analyzer():
    name, digest = TOOLS[platform.system()]
    base = f'https://github.com/luau-lang/luau/releases/download/{VERSION}'
    path = unpack(f'{base}/luau-{name}.zip', digest, name)
    executable = path / ('luau-analyze.exe' if os.name == 'nt' else 'luau-analyze')
    executable.chmod(0o755)
    return executable


def check():
    workspace = ROOT / 'luau'
    files = sorted(p.relative_to(workspace) for p in workspace.rglob('*.luau'))
    for file in files:
        if not (workspace / file).read_text(encoding='utf-8').startswith('--!strict\n'):
            raise SystemExit(f'{file}: expected --!strict')
    subprocess.run([analyzer(), *files], cwd=workspace, check=True)


def bundle(output):
    check()
    workspace = ROOT / 'luau'
    output.parent.mkdir(parents=True, exist_ok=True)
    with zipfile.ZipFile(output, 'w') as archive:
        for path in sorted(workspace.rglob('*.luau')):
            archive.writestr(zipfile.ZipInfo(path.relative_to(workspace).as_posix()), path.read_bytes())


def ndk():
    if os.environ.get('ANDROID_NDK_HOME'):
        return Path(os.environ['ANDROID_NDK_HOME'])
    local = ROOT / '.gradle/android-ndk-r28c'
    if local.is_dir():
        return local
    sdk = Path(os.environ.get('ANDROID_HOME', os.environ.get('ANDROID_SDK_ROOT', '')))
    return sdk / 'ndk/28.2.13676358'


def build(abi, target):
    base = f'https://codeload.github.com/luau-lang/luau/zip/refs/tags/{VERSION}'
    src = unpack(base, SOURCE, 'src') / f'luau-{VERSION}'
    host = platform.system().lower()
    clang = ndk() / f'toolchains/llvm/prebuilt/{host}-x86_64/bin/clang++'
    if os.name == 'nt':
        clang = clang.with_suffix('.exe')
    if not clang.is_file():
        raise SystemExit(f'Missing {clang}. Install NDK r28c or set ANDROID_NDK_HOME.')
    components = ['Common', 'Ast', 'Bytecode', 'Compiler', 'VM']
    flags = [clang, f'--target={target}24', '-std=c++17', '-fPIC', '-O2', '-DNDEBUG',
             '-fvisibility=hidden', '-ffunction-sections', '-fdata-sections',
             *[f'-I{src / part / "include"}' for part in components]]
    cache_key = sha256((SOURCE + str(flags) + str(clang.stat().st_mtime_ns)).encode()).hexdigest()[:16]
    obj = CACHE / cache_key
    obj.mkdir(parents=True, exist_ok=True)

    def compile_file(file):
        path = obj / (file.stem + '.o')
        if not path.exists() or file.stat().st_mtime_ns > path.stat().st_mtime_ns:
            subprocess.run([*flags, '-c', file, '-o', path], check=True)
        return path

    sources = [p for part in components for p in sorted((src / part / 'src').glob('*.cpp'))]
    with ThreadPoolExecutor(max_workers=4) as pool:
        objects = list(pool.map(compile_file, sources))
    objects.append(compile_file(ROOT / 'native/runtime.cpp'))
    out = ROOT / 'app/build/generated/luau/jni' / abi
    out.mkdir(exist_ok=True, parents=True)
    (obj / 'link.rsp').write_text('\n'.join(p.name for p in objects), encoding='ascii')
    subprocess.run([*flags, '-shared', '-static-libstdc++', '-Wl,--gc-sections,--no-undefined,-s',
                    '-Wl,-z,max-page-size=16384', '@link.rsp', '-o', out / 'libminnow.so'],
                   cwd=obj, check=True)


def windows():
    base = f'https://codeload.github.com/luau-lang/luau/zip/refs/tags/{VERSION}'
    src = unpack(base, SOURCE, 'src') / f'luau-{VERSION}'
    finder = Path(os.environ['ProgramFiles(x86)']) / 'Microsoft Visual Studio/Installer/vswhere.exe'
    install = subprocess.check_output([finder, '-latest', '-products', '*', '-requires',
                                       'Microsoft.VisualStudio.Component.VC.Tools.x86.x64',
                                       '-property', 'installationPath'], text=True).strip()
    setup = Path(install) / 'VC/Auxiliary/Build/vcvars64.bat'
    if not setup.exists():
        raise SystemExit('Install Visual Studio Build Tools with Desktop development with C++')
    env = subprocess.check_output(f'call "{setup}" >nul && set', shell=True, text=True)
    for line in env.splitlines():
        key, _, value = line.partition('=')
        if key:
            os.environ[key] = value
    include = Path(os.environ['JAVA_HOME']) / 'include'
    if not (include / 'jni.h').exists():
        include = ROOT / 'build/jdk/include'
    parts = ['Common', 'Ast', 'Bytecode', 'Compiler', 'VM']
    flags = ['cl', '/nologo', '/std:c++17', '/O2', '/EHsc', '/MT', '/DNDEBUG', '/utf-8',
             '/I' + str(include), '/I' + str(include / 'win32'),
             *['/I' + str(src / part / 'include') for part in parts]]
    cache = CACHE / ('win-' + sha256(str(flags).encode()).hexdigest()[:16])
    cache.mkdir(exist_ok=True)
    sources = [p for part in parts for p in sorted((src / part / 'src').glob('*.cpp'))]
    sources.append(ROOT / 'native/runtime.cpp')
    def compile_file(path):
        obj = cache / (path.stem + '.obj')
        if not obj.exists() or path.stat().st_mtime_ns > obj.stat().st_mtime_ns:
            subprocess.run([*flags, '/c', path], cwd=cache, check=True)
        return obj.name
    with ThreadPoolExecutor(max_workers=4) as pool:
        objects = list(pool.map(compile_file, sources))
    out = ROOT / 'desktop/build/generated/luau'
    out.mkdir(parents=True, exist_ok=True)
    subprocess.run(['link', '/nologo', '/DLL', '/OUT:' + str(out / 'minnow.dll'),
                    '/IMPLIB:minnow.lib', *objects], cwd=cache, check=True)


if __name__ == '__main__':
    if 'windows' in sys.argv:
        windows()
    elif 'desktop' in sys.argv:
        bundle(ROOT / 'desktop/build/generated/luau/features.zip')
    elif 'native' in sys.argv:
        for abi, target in [('x86_64', 'x86_64-linux-android'), ('arm64-v8a', 'aarch64-linux-android')]:
            build(abi, target)
    elif 'bundle' in sys.argv:
        bundle(ROOT / 'app/build/generated/luau/assets/features.zip')
    else:
        check()
