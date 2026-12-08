#!/usr/bin/env python3
"""Run only after the owner confirms their private credential file is saved.

Never prints credential values. Uploads build secrets to this fork only.
"""
import base64
import os
from pathlib import Path
import re
import secrets
import subprocess

REPO = 'J3R0M3FXM/TenseiGram-Plugins'
PRIVATE = Path.home() / '.config/tenseigram-pluginlab'


def run():
    values = {}
    for line in (PRIVATE / 'telegram.env').read_text().splitlines():
        line = line.strip()
        if not line or line.startswith('#'):
            continue
        key, separator, value = line.partition('=')
        if not separator:
            raise SystemExit('Expected KEY=value lines in the private file')
        values[key.strip()] = value.strip().strip('\"\'')
    api_id = values.get('TELEGRAM_API_ID', '')
    api_hash = values.get('TELEGRAM_API_HASH', '')
    if not re.fullmatch(r'[1-9][0-9]*', api_id) or not re.fullmatch(r'[a-fA-F0-9]{32}', api_hash):
        raise SystemExit('Private file must contain a numeric API ID and a 32-character hexadecimal API hash')
    PRIVATE.chmod(0o700)
    (PRIVATE / 'telegram.env').chmod(0o600)
    password_path = PRIVATE / 'signing-password'
    key_path = PRIVATE / 'pluginlab.jks'
    if password_path.exists():
        password = password_path.read_text().strip()
    else:
        password = secrets.token_urlsafe(32)
        fd = os.open(password_path, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600)
        with os.fdopen(fd, 'w') as stream:
            stream.write(password)
    if not key_path.exists():
        env = dict(os.environ, PLUGINLAB_SIGNING_PASSWORD=password)
        subprocess.run([
            'keytool', '-genkeypair', '-keystore', str(key_path), '-alias', 'pluginlab',
            '-keyalg', 'RSA', '-keysize', '3072', '-validity', '10000',
            '-storepass:env', 'PLUGINLAB_SIGNING_PASSWORD',
            '-keypass:env', 'PLUGINLAB_SIGNING_PASSWORD',
            '-dname', 'CN=TenseiGram Plugin Lab', '-noprompt',
        ], env=env, check=True, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    key_path.chmod(0o600)
    for key, value in {
        'TELEGRAM_API_ID': api_id,
        'TELEGRAM_API_HASH': api_hash,
        'PLUGINLAB_STORE_PASSWORD': password,
        'PLUGINLAB_KEYSTORE_BASE64': base64.b64encode(key_path.read_bytes()).decode(),
    }.items():
        subprocess.run(['gh', 'secret', 'set', key, '--repo', REPO], input=value.encode(),
                       check=True, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    print('Private build secrets configured; signing backup retained outside the repository.')


if __name__ == '__main__':
    run()
