"""Package Vite output for the native asset loader."""
from pathlib import Path
import hashlib, json, mimetypes, shutil
root = Path(__file__).resolve().parents[1]
src = root / 'prime-ui/dist'
dst = root / 'TMessagesProj/src/main/assets/prime-ui'
html = (src / 'index.html').read_text()
assert '__ONEGRAM_EMBEDDED_UI__ = true' in html
assert '/__onegram_ui/7313/assets/' in html
assert 'telegram.org/js/telegram-web-app.js' in html
shutil.rmtree(dst)
dst.mkdir(parents=True)
files = {}
for path in sorted(src.rglob('*')):
    if not path.is_file():
        continue
    rel = path.relative_to(src)
    if rel.parts[0] == 'preview' or path.name.endswith('Preview.html') or rel.as_posix() == 'manifest.json':
        continue
    target = dst / rel
    target.parent.mkdir(parents=True, exist_ok=True)
    shutil.copyfile(path, target)
    mime = {'.js':'text/javascript','.woff':'application/octet-stream','.woff2':'application/octet-stream'}.get(path.suffix, mimetypes.guess_type(path.name)[0] or 'application/octet-stream')
    files['/' + rel.as_posix()] = {'mime':mime,'sha256':hashlib.sha256(target.read_bytes()).hexdigest()}
(dst / 'manifest.json').write_text(json.dumps({'version':1,'preview':False,'files':files},indent=2)+'\n')
