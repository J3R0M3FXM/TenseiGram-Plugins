#!/usr/bin/env python3
"""Compare the update to the latest known deployed branch build before delivery."""
import json,os,re,subprocess,sys
from pathlib import Path
new=Path(sys.argv[1]).resolve()
baseline_run='49337682995'
out=Path('.private/baseline')
subprocess.run(['gh','run','download',baseline_run,'--repo','J3R0M3FXM/TenseiGram-Plugins','--name','TenseiGram-Plugin-Lab-ARM64','--dir',str(out)],check=True)
old=next(out.rglob('*.apk'))
tools=Path(os.environ['ANDROID_HOME'])/'build-tools/36.0.0'
def identity(p):
 cert=subprocess.check_output([str(tools/'apksigner'),'verify','--print-certs',str(p)],text=True)
 digest=re.search(r'Signer #1 certificate SHA-256 digest: ([a-fA-F0-9]+)',cert).group(1).lower()
 badging=subprocess.check_output([str(tools/'aapt'),'dump','badging',str(p)],text=True)
 package=re.search(r"package: name='([^']+)' versionCode='([0-9]+)'",badging)
 assert package
 return {'package':package.group(1),'versionCode':int(package.group(2)),'signerSha256':digest}
a,b=identity(old),identity(new)
assert a['package']==b['package']=='com.tensei.pluginlab','Package identity changed'
assert a['signerSha256']==b['signerSha256'],'Signing key differs: cannot install as update'
assert b['versionCode']>a['versionCode'],'Update version must be higher'
report={'baselineRun':baseline_run,'baseline':a,'update':b,'updateCompatible':True}
Path('apk-update-verification.json').write_text(json.dumps(report,indent=2)+'\n')
print(json.dumps(report,indent=2))
