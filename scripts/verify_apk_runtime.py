#!/usr/bin/env python3
"""Reject an APK missing the native plugin loader or containing a replaced runtime."""
from pathlib import Path
import sys
import zipfile

ROOT = Path(__file__).resolve().parents[1]
with zipfile.ZipFile(sys.argv[1]) as apk:
    assert apk.testzip() is None, 'APK ZIP integrity failed'
    for name in ('libexterahook.so', 'libc++_shared.so'):
        path = 'lib/arm64-v8a/' + name
        expected = ROOT / 'TMessagesProj/src/main/jniLibs/arm64-v8a' / name
        assert apk.read(path) == expected.read_bytes(), f'Packaged {name} differs from linked runtime'
    for name in ('libshadowhook.so', 'libpython3.11.so', 'libchaquopy_java.so', 'libtensei.so', 'libtmessages.49.so'):
        assert 'lib/arm64-v8a/' + name in apk.namelist(), f'Missing {name}'
print('APK native hook loader and matching C++ runtime verified.')
