#!/usr/bin/env python3
"""Small source checks. Does not run Gradle or download dependencies."""
from pathlib import Path
import subprocess

ROOT = Path(__file__).resolve().parents[1]
LIMIT = 2 * 1024**3

def check():
    properties = (ROOT / 'gradle.properties').read_text()
    assert 'APP_PACKAGE=com.tensei.pluginlab' in properties, 'Test package must stay isolated'
    buildvars = (ROOT / 'TMessagesProj/src/main/java/org/telegram/messenger/BuildVars.java').read_text()
    assert 'BuildConfig.TELEGRAM_API_ID' in buildvars
    assert 'BuildConfig.TELEGRAM_API_HASH' in buildvars
    assert 'TenseiSecurity.getAppId()' not in buildvars
    assert 'CHECK_UPDATES = false' in buildvars, 'Do not install upstream APKs over this fork'
    assert not (ROOT / '.github/workflows/build-and-release.yml').exists()
    assert not (ROOT / '.gradle').exists(), 'Build on GitHub, not on the phone'
    # du avoids following directory symlinks or reading file contents.
    size = int(subprocess.check_output(['du', '-sk', str(ROOT)], text=True).split()[0]) * 1024
    assert size < LIMIT, 'Local project exceeded its 2 GiB budget'
    print(f'Project checks passed; local footprint: {size / 1024**2:.1f} MiB / 2048 MiB')

if __name__ == '__main__':
    check()
