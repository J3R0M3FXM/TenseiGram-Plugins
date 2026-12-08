#!/usr/bin/env python3
"""Hosted Linux runner only: link pinned ARM64 prefab archives into the JNI loader."""
import os
from pathlib import Path
import subprocess
import tempfile
import zipfile

ROOT = Path(__file__).resolve().parents[1]
NDK_VERSION = '29.0.14206865'


def main():
    if os.environ.get('GITHUB_ACTIONS') != 'true':
        raise SystemExit('Native compilation is restricted to GitHub Actions to protect phone storage.')
    ndk = Path(os.environ['ANDROID_HOME']) / 'ndk' / NDK_VERSION
    tools = ndk / 'toolchains/llvm/prebuilt/linux-x86_64/bin'
    output = ROOT / 'TMessagesProj/src/main/jniLibs/arm64-v8a'
    output.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory() as tmp:
        work = Path(tmp)
        for aar in (ROOT / 'Tools/maven').rglob('*.aar'):
            with zipfile.ZipFile(aar) as z:
                for name in z.namelist():
                    if '/android.arm64-v8a/' in name and name.endswith('.a'):
                        (work / Path(name).name).write_bytes(z.read(name))
                    if name == 'jni/arm64-v8a/libshadowhook.so':
                        (work / 'libshadowhook.so').write_bytes(z.read(name))
        archives = [work / name for name in ('libexterahook.a', 'liblsplant.a', 'libdex_builder_static.a')]
        assert all(p.is_file() for p in archives)
        target = output / 'libexterahook.so'
        subprocess.run([str(tools / 'aarch64-linux-android26-clang++'), '-shared', '-fPIC',
                        str(ROOT / 'native/pluginlab/hook_loader.cpp'),
                        '-Wl,--start-group', *map(str, archives), '-Wl,--end-group',
                        str(work / 'libshadowhook.so'), '-lc++_shared', '-llog', '-ldl', '-landroid', '-lz',
                        '-Wl,--no-undefined', '-Wl,-z,max-page-size=16384',
                        '-Wl,-soname,libexterahook.so', '-o', str(target)], check=True)
        symbols = subprocess.check_output([str(tools / 'llvm-nm'), '-D', '--defined-only', str(target)], text=True)
        assert ' JNI_OnLoad' in symbols and ' JNI_OnUnload' in symbols, symbols
        # Use the same NDK runtime as the linked archives rather than an older upstream copy.
        runtime = ndk / 'toolchains/llvm/prebuilt/linux-x86_64/sysroot/usr/lib/aarch64-linux-android/libc++_shared.so'
        (output / 'libc++_shared.so').write_bytes(runtime.read_bytes())
        print('Built ARM64 exteraHook JNI loader; JNI initialization symbols verified.')


if __name__ == '__main__':
    main()
