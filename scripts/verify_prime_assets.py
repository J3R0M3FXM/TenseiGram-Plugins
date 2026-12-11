#!/usr/bin/env python3
"""Verify that the signed APK contains exactly the reviewed production UI assets."""
from pathlib import Path
import hashlib,json,sys,zipfile
root=Path(__file__).resolve().parents[1]
assets=root/'TMessagesProj/src/main/assets/prime-ui'
manifest=json.loads((assets/'manifest.json').read_text())
assert manifest['preview'] is False
assert '/index.html' in manifest['files']
html=(assets/'index.html').read_text()
assert '__ONEGRAM_EMBEDDED_UI__ = true' in html
assert 'telegram.org/js/telegram-web-app.js' in html
assert '/__onegram_ui/7313/assets/' in html, 'UI must use the versioned APK asset namespace'
assert not any(name.startswith('/preview/') or name.endswith('Preview.html') for name in manifest['files'])
for name,meta in manifest['files'].items():
 assert name.startswith('/') and '..' not in name and '\\' not in name
 assert hashlib.sha256((assets/name[1:]).read_bytes()).hexdigest()==meta['sha256'],name
if len(sys.argv)>1:
 with zipfile.ZipFile(sys.argv[1]) as apk:
  assert apk.read('assets/prime-ui/manifest.json')==(assets/'manifest.json').read_bytes()
  for name,meta in manifest['files'].items():
   assert hashlib.sha256(apk.read('assets/prime-ui'+name)).hexdigest()==meta['sha256'],name
print(f"Verified {len(manifest['files'])} production PRIME assets" )
