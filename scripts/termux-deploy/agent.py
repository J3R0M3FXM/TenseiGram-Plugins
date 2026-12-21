#!/usr/bin/env python3
"""Private GitHub release queue -> validated Termux worktrees -> scoped TGCloud push."""
from contextlib import contextmanager
import argparse,base64,fcntl,hashlib,json,os,re,shutil,subprocess,sys,tarfile,tempfile,time
from pathlib import Path,PurePosixPath

REPO='J3R0M3FXM/TenseiGram-Plugins'
BACKEND_REPO='J3R0M3FXM/PRIME-TGCloud-Backend'
CHANNEL='deploy/tgcloud-validated'
APP='app8830494959'
COMMIT_GIT=['git','-c','user.name=OneGram Deployment Agent','-c','user.email=onegram-deploy@localhost']
CLI=['npm','exec','--offline','--yes','--package=@tgcloud/cli','--','tgcloud']
ALLOWED=('app/','lib/','public/','src/','scripts/','docs/','tgcloud/endpoints/','tgcloud/lib/','tgcloud/tasks/')
ROOT_FILES={'package.json','package-lock.json','bun.lock','bun.lockb','index.html','vite.config.ts','tsconfig.json','tsconfig.miniapp.json','postcss.config.mjs'}

class Blocked(Exception):pass

def push_diagnostics(output):
    lines=[]
    for line in output.decode(errors='replace').splitlines():
        line=re.sub(r'\x1b\[[0-9;]*m','',line).strip()
        if not re.search(r'error|fail|unknown|invalid|usage|denied|unauthori|quota|too large|too many|revision|cannot deploy|not found|not in a deployed|HTTP [45]\d\d',line,re.I):continue
        if re.search(r'token|secret|password|authorization|bearer|credential|api.?key',line,re.I):
            if re.search(r'expired|invalid|unauthori|denied|missing',line,re.I):lines.append('Authentication or credential configuration error (details withheld).')
            continue
        line=re.sub(r'https?://[^\s]+','[URL]',line)
        line=re.sub(r'[A-Za-z0-9_+/=-]{40,}','[opaque value]',line)
        line=re.sub(r'\d{7,}','[number]',line)
        line=re.sub(r'[\w.+-]+@[\w.-]+\.[A-Za-z]{2,}','[email]',line)
        lines.append(line[:500])
    return ' | '.join(lines[-5:])[:1500]

def run(args,cwd=None,check=True):
    p=subprocess.run([str(x) for x in args],cwd=cwd,stdin=subprocess.DEVNULL,stdout=subprocess.PIPE,stderr=subprocess.PIPE,timeout=1800)
    if check and p.returncode:
        checks=re.findall(r'scripts/(test-[a-zA-Z0-9_-]+\.mjs)',p.stderr.decode(errors='replace'))
        detail=(' Regression: '+checks[-1]+'.') if checks else ''
        if args==['npm','run','validate:miniapp'] and cwd:
            gate=Path(cwd)/'scripts/validate-miniapp.mjs'
            if gate.is_file():
                # Export only labels present literally in the approved gate source.
                # Never include arbitrary child stderr, customer data or credentials.
                labels=set(re.findall(r"'([^'\\\n]*)'",gate.read_text()))
                failures=re.findall(r'(?m)^Error: (.+) failed\s*$',p.stderr.decode(errors='replace'))
                selected=next((label for label in reversed(failures) if label in labels),None)
                if selected:detail+=' Validation check: '+selected[:180]+'.'
                else:
                    passed=re.findall(r'(?m)^PASS: (.+)$',p.stdout.decode(errors='replace'))
                    selected=next((label for label in reversed(passed) if label in labels),None)
                    if selected:detail+=' Last completed validation check: '+selected[:180]+'.'
        if args[:2]==['gh','api']:
            target=next((str(part).split('?')[0] for part in args if str(part).startswith('repos/')),'GitHub endpoint')
            # Endpoint and HTTP code identify the failing operation without logging
            # response bodies, credentials, or customer/source content.
            status=re.search(r'HTTP\s+(\d{3})',p.stderr.decode(errors='replace'),re.I)
            detail+=' Endpoint: '+target+'.'+(' HTTP '+status.group(1)+'.' if status else ' Exit '+str(p.returncode)+'.')
        if 'push' in args and 'tgcloud' in args:
            diagnostic=push_diagnostics(p.stdout+b'\n'+p.stderr)
            if diagnostic:detail+=' Sanitized push diagnostics: '+diagnostic
        raise Blocked('Command failed: '+str(args[0])+' '+str(args[1])+'.'+detail+' Raw command output remains on the device.')
    return p

def export_blob(repository,data):
    payload=json.dumps({'content':base64.b64encode(data).decode(),'encoding':'base64'}).encode()
    for attempt in range(3):
        try:
            result=subprocess.run(['gh','api','--method','POST',f'repos/{repository}/git/blobs','--input','-'],input=payload,capture_output=True,timeout=60)
            if result.returncode==0:
                sha=json.loads(result.stdout).get('sha','')
                if not re.fullmatch('[a-f0-9]{40}',sha):raise Blocked('Invalid private review blob identifier')
                return sha
            status=re.search(r'HTTP\s+(\d{3})',result.stderr.decode(errors='replace'),re.I)
            code=int(status.group(1)) if status else 0
            if code and code not in (408,429,500,502,503,504):raise Blocked('Private review upload rejected: HTTP '+str(code)+'. Repository: '+repository)
        except subprocess.TimeoutExpired:
            code=408
        if attempt<2:time.sleep(2*(attempt+1))
    raise Blocked('Private review upload failed after 3 attempts'+(' (HTTP '+str(code)+')' if code else '')+'. Repository: '+repository)

def text(args,cwd=None):return run(args,cwd).stdout.decode().strip()
def digest(p):return hashlib.sha256(p.read_bytes()).hexdigest() if p.is_file() else None

def safe_path(name):
    p=PurePosixPath(name)
    if not name or p.is_absolute() or str(p)!=name or '..' in p.parts or any(x.startswith('.') for x in p.parts) or '\\' in name:raise Blocked('Unsafe release path')
    return name

def source_path(name):
    safe_path(name)
    if name not in ROOT_FILES and not name.startswith(ALLOWED):raise Blocked('Source path is outside the release allowlist')
    return name

def regular_tree(root):
    if root.is_symlink():raise Blocked('Symlinked asset root')
    result={}
    for p in root.rglob('*'):
        if p.is_symlink():raise Blocked('Symlink in release tree')
        if p.is_file():result[p.relative_to(root).as_posix()]=digest(p)
    return result

def unpack(archive,dest):
    with tarfile.open(archive) as t:
        members=t.getmembers()
        if len(members)>5000 or sum(m.size for m in members)>200*1024*1024:raise Blocked('Release archive exceeds limits')
        prefix=None
        for m in members:
            parts=PurePosixPath(m.name).parts
            if not parts:raise Blocked('Empty archive path')
            if prefix is None:prefix=parts[0]
            if parts[0]!=prefix:raise Blocked('Mixed archive roots')
            if len(parts)==1:
                if not m.isdir():raise Blocked('Invalid archive root')
                continue
            name='/'.join(parts[1:]);safe_path(name)
            if not(m.isdir() or m.isfile()) or not((m.isdir() and name in ('source','dist')) or name=='manifest.json' or name.startswith(('source/','dist/'))):raise Blocked('Unexpected archive entry')
            p=dest/name
            if m.isdir():p.mkdir(parents=True,exist_ok=True)
            else:
                p.parent.mkdir(parents=True,exist_ok=True)
                with t.extractfile(m) as src,p.open('wb') as out:shutil.copyfileobj(src,out)

def manifest(root):
    m=json.loads((root/'manifest.json').read_text())
    if m.get('version')!=1 or m.get('appId')!=APP or not re.fullmatch('[0-9a-f]{40}',m.get('baseCommit','')):raise Blocked('Invalid release identity')
    sources=m.get('sources',{});assets=m.get('assets',{})
    if not isinstance(sources,dict) or not isinstance(assets,dict) or not assets or 'index.html' not in assets:raise Blocked('Incomplete release manifest')
    wanted={}
    for name,item in sources.items():
        source_path(name)
        if not isinstance(item,dict) or not re.fullmatch('[0-9a-f]{64}',item.get('sha256','')) or (item.get('before') is not None and not re.fullmatch('[0-9a-f]{64}',item['before'])):raise Blocked('Invalid source hash')
        wanted[name]=item['sha256']
    for name,h in assets.items():
        safe_path(name)
        if not re.fullmatch('[0-9a-f]{64}',h):raise Blocked('Invalid asset hash')
    if regular_tree(root/'source')!=wanted or regular_tree(root/'dist')!=assets:raise Blocked('Release checksums do not match')
    return m

def no_symlink(root,name):
    p=root
    for part in PurePosixPath(name).parts:
        p=p/part
        if p.is_symlink():raise Blocked('Local path traverses a symlink')
        if p.exists() and p!=root/name and not p.is_dir():raise Blocked('Local parent is not a directory')
    if p.exists() and not p.is_file():raise Blocked('Local source target is not a regular file')
    return p

def head(p):return text(['git','rev-parse','HEAD'],p)
def clean(p):return not text(['git','status','--porcelain'],p)
def tree(p):return text(['git','rev-parse','HEAD^{tree}'],p)

def common(p):
    value=Path(text(['git','rev-parse','--git-common-dir'],p))
    return (p/value).resolve() if not value.is_absolute() else value.resolve()

def save(path,obj):
    tmp=path.with_suffix('.tmp');tmp.write_text(json.dumps(obj,indent=2)+'\n');tmp.replace(path)

def update_agent(path=None):
    """Apply only an owner-published, commit-pinned, checksum-verified worker update."""
    path=Path(path or __file__).resolve()
    response=run(['gh','api',f'repos/{REPO}/actions/variables/PRIME_TERMUX_AGENT_UPDATE'],check=False)
    if response.returncode:return False
    m=json.loads(json.loads(response.stdout)['value'])
    if m.get('version')!=1 or not re.fullmatch('[0-9a-f]{40}',m.get('commit','')) or not re.fullmatch('[0-9a-f]{64}',m.get('sha256','')):raise Blocked('Invalid agent update manifest')
    if digest(path)==m['sha256']:return False
    code=run(['gh','api','--header','Accept: application/vnd.github.raw+json',f"repos/{REPO}/contents/scripts/termux-deploy/agent.py?ref={m['commit']}"]).stdout
    if hashlib.sha256(code).hexdigest()!=m['sha256']:raise Blocked('Agent update checksum mismatch')
    compile(code,str(path),'exec')
    backup=path.with_suffix('.previous.py');backup.write_bytes(path.read_bytes());backup.chmod(0o600)
    replacement=path.with_suffix('.new.py');replacement.write_bytes(code);replacement.chmod(0o600);replacement.replace(path)
    return True

def bundled_product_prices(endpoint,helper):
    dependency="import { updateVariantPrices } from '../lib/product-price-update.js';\n"
    sdk="import { db, EndpointError } from 'sdk';\n"
    declaration='export async function updateVariantPrices'
    if endpoint.count(dependency)!=1 or not helper.startswith(sdk) or helper.count(declaration)!=1:raise Blocked('Unexpected price-helper bundle inputs')
    body=helper[len(sdk):].replace(declaration,'async function updateVariantPrices',1)
    return endpoint.replace(dependency,'',1)+'\n// Validated price helper, bundled to retain the existing remote module count.\n'+body

class Agent:
    def __init__(self,home):
        self.home=home;self.sandbox=home/'Prime-TGCloud-Sandbox';self.checkout=home/'Prime-TGCloud-Checkout'
        self.state=home/'.local/state/prime-tgcloud-deploy';self.state.mkdir(parents=True,exist_ok=True);os.chmod(self.state,0o700)
    def status(self,state,**extra):
        snapshot={}
        for label,project in [('sandbox',self.sandbox),('checkout',self.checkout)]:
            try:snapshot[label]={'commit':head(project),'tree':tree(project),'clean':clean(project),'equalizerPresent':(project/'equalizer-android').exists(),'equalizerWorkflowPresent':(project/'.github/workflows/build-equalizer-apk.yml').exists()}
            except Exception:snapshot[label]={'available':False}
        difference=[]
        try:
            if common(self.sandbox)==common(self.checkout) and tree(self.sandbox)!=tree(self.checkout):
                difference=text(['git','diff','--name-status',head(self.checkout),head(self.sandbox),'--'],self.sandbox).splitlines()[:100]
        except Exception:pass
        data={'state':state,'appId':APP,'time':int(time.time()),'worktrees':snapshot,'differentFiles':difference,'tgcloudAccessVerified':(self.state/'tgcloud-authenticated.json').exists(),**extra};save(self.state/'status.json',data)
        # Only operational metadata; never include CLI stdout, credentials or environment.
        run(['gh','variable','set','PRIME_TERMUX_DEPLOY_STATUS','--repo',REPO,'--body',json.dumps(data)],check=False)
        print(json.dumps(data),flush=True)
    def preflight(self):
        for p in (self.sandbox,self.checkout):
            if not p.is_dir():raise Blocked('Missing expected Termux project folder')
            if not clean(p):raise Blocked('Worktree contains local changes; preserving them')
        if common(self.sandbox)!=common(self.checkout):raise Blocked('Sandbox and Checkout must share their Git repository')
        self.remove_equalizer_once()
        self.reconcile_identical_trees()
        # The installed CLI reads its own saved credentials; this agent never reads them.
        self.ensure_app()
    def remove_equalizer_once(self):
        # Owner-authorized cleanup, 2026-12-13. Exact scope; never a generic git clean/reset.
        receipt=self.state/'equalizer-removal-20261213.json'
        if receipt.exists():return
        removed=[]
        targets=['equalizer-android','.github/workflows/build-equalizer-apk.yml']
        for label,project in [('sandbox',self.sandbox),('checkout',self.checkout)]:
            tracked=text(['git','ls-files','--',*targets],project).splitlines()
            existing=[name for name in targets if (project/name).exists() or (project/name).is_symlink()]
            if not tracked and not existing:continue
            recovery=self.state/'recovery'/('equalizer-'+label+'-'+head(project))
            recovery.mkdir(parents=True,exist_ok=True)
            # Move the exact folders/files out of the active worktree; ignored build artifacts
            # are preserved here too. Nothing outside these two approved paths is removed.
            for name in existing:
                dest=recovery/name;dest.parent.mkdir(parents=True,exist_ok=True)
                if dest.exists() or dest.is_symlink():raise Blocked('Equalizer recovery destination already exists')
                shutil.move(str(project/name),str(dest))
            if tracked:
                run(['git','rm','-r','--ignore-unmatch','--',*targets],project)
                staged=set(text(['git','diff','--cached','--name-only'],project).splitlines())
                if not all(name.startswith('equalizer-android/') or name==targets[1] for name in staged):raise Blocked('Unexpected staged files during equalizer cleanup')
                run(COMMIT_GIT+['commit','-m','Remove abandoned equalizer project and its build workflow'],project)
            removed.append({'worktree':label,'commit':head(project),'trackedFiles':len(tracked),'recovery':str(recovery)})
        save(receipt,{'completedAt':int(time.time()),'removed':removed})
    def reconcile_identical_trees(self):
        sandbox_head,checkout_head=head(self.sandbox),head(self.checkout)
        if sandbox_head==checkout_head:return
        if tree(self.sandbox)!=tree(self.checkout):raise Blocked('Sandbox and Checkout have different source contents; review the reported file differences before reconciliation')
        original_tree=tree(self.sandbox)
        if run(['git','merge-base','--is-ancestor',sandbox_head,checkout_head],self.sandbox,check=False).returncode==0:
            run(['git','merge','--ff-only',checkout_head],self.sandbox)
        elif run(['git','merge-base','--is-ancestor',checkout_head,sandbox_head],self.sandbox,check=False).returncode!=0:
            # Identical tracked content only: preserve BOTH histories without choosing one source version.
            run(COMMIT_GIT+['merge','--no-ff','--no-edit','--allow-unrelated-histories','--strategy=ours',checkout_head],self.sandbox)
        if tree(self.sandbox)!=original_tree:raise Blocked('Unexpected tree change while aligning identical histories')
        run(['git','merge','--ff-only',head(self.sandbox)],self.checkout)
    def ensure_app(self):
        output=text(CLI+['status'],self.checkout)
        if APP not in output:raise Blocked('Checkout CLI is not linked to the expected TGCloud app')
        receipt=self.state/'tgcloud-authenticated.json'
        if not receipt.exists():
            self.status('checking_tgcloud_access')
            # One setup-time authenticated read; no code deployment, migration or data writes.
            run(CLI+['fetch'],self.checkout)
            save(receipt,{'appId':APP,'verifiedAt':int(time.time())})
    @contextmanager
    def deployment_workspace(self,pending):
        helper='tgcloud/lib/product-price-update.js'
        if helper not in pending['modules']:
            yield self.checkout,pending['modules'];return
        # Package the already-validated helper into an existing endpoint. The tracked
        # Checkout and its credentials are never rewritten or copied.
        parent=self.state/'deploy-bundles';parent.mkdir(exist_ok=True)
        with tempfile.TemporaryDirectory(prefix=pending['commit'][:12]+'-',dir=parent) as tmp:
            root=Path(tmp)
            archive=run(['git','archive','--format=tar','HEAD','--','tgcloud'],self.checkout).stdout
            import io
            with tarfile.open(fileobj=io.BytesIO(archive)) as source:
                for item in source:
                    safe_path(item.name)
                    if not(item.name=='tgcloud' or item.name.startswith('tgcloud/')) or not(item.isfile() or item.isdir()):raise Blocked('Unexpected backend archive entry')
                    dest=root/item.name
                    if item.isdir():dest.mkdir(parents=True,exist_ok=True)
                    else:
                        dest.parent.mkdir(parents=True,exist_ok=True);dest.write_bytes(source.extractfile(item).read())
            endpoint=root/'tgcloud/endpoints/manageProducts.js';helper_path=root/helper
            endpoint.write_text(bundled_product_prices(endpoint.read_text(),helper_path.read_text()));helper_path.unlink()
            shutil.copytree(self.checkout/'dist',root/'dist')
            if regular_tree(root/'dist')!=pending['assets']:raise Blocked('Packaged static assets changed')
            for name in ['.tgcloud','tgcloud.json','tgcloud.jsonc','package.json','node_modules']:
                path=self.checkout/name
                if path.exists():(root/name).symlink_to(path,target_is_directory=path.is_dir())
            run(['node','--check','tgcloud/endpoints/manageProducts.js'],root)
            # Reuse the real SQLite regression against the actual bundled endpoint,
            # including its Admin gate, not a separately maintained helper copy.
            test=(self.checkout/'scripts/test-product-price-update.mjs').read_text()
            old="const source=readFileSync('tgcloud/lib/product-price-update.js','utf8').replace(/^import .*;\\n/gm,'').replace('export async function','async function');\nconst update=new Function('db','EndpointError',source+';return updateVariantPrices;')(db,EndpointError);"
            new="const source=readFileSync('tgcloud/endpoints/manageProducts.js','utf8').replace(/^import[\\s\\S]*?;\\n/gm,'').replace('export default async function','async function handler');\nconst handler=new Function('db','EndpointError','requireAdmin',source+';return handler;')(db,EndpointError,async ctx=>{if(!ctx?.admin)throw new EndpointError('Admin required',{code:'ADMIN_REQUIRED'});});\nawait assert.rejects(handler({action:'updateVariantPrices'},{}),{code:'ADMIN_REQUIRED'});\nconst update=input=>handler({action:'updateVariantPrices',...input},{admin:true});"
            if test.count(old)!=1:raise Blocked('Unexpected bundled price regression fixture')
            (root/'bundle-price-regression.mjs').write_text(test.replace(old,new,1))
            run(['node','bundle-price-regression.mjs'],root)
            if APP not in text(CLI+['status'],root):raise Blocked('Packaged deployment app identity changed')
            save(self.state/'last-deployment-bundle.json',{'commit':pending['commit'],'endpointSha256':digest(endpoint),'assets':pending['assets'],'inlinedModule':helper})
            yield root,[name for name in pending['modules'] if name!=helper]

    def pending_deploy(self,pending):
        if head(self.sandbox)!=pending.get('sandboxCommit',pending['commit']) or head(self.checkout)!=pending['commit'] or not clean(self.sandbox) or not clean(self.checkout):raise Blocked('Worktrees changed after validation')
        if regular_tree(self.checkout/'dist')!=pending['assets']:raise Blocked('Checkout assets changed after validation')
        self.ensure_app()
        self.status('deploying',release=pending['release'],commit=pending['commit'])
        with self.deployment_workspace(pending) as (project,modules):
            run(CLI+['push','dist/']+modules,project)
        save(self.state/'completed.json',{'release':pending['release'],'commit':pending['commit']})
        (self.state/'pending.json').unlink()
        self.status('deployed',release=pending['release'],commit=pending['commit'])
    def review_source(self):
        # Read-only source review requested by the owner/controller. Never export configuration,
        # auth modules, runtime data, environment files, databases, or arbitrary paths.
        allowed={
          'app/components/admin/telegram-serverless-pos-panel.tsx','lib/pos-invoice-image.ts',
          'app/components/admin/pricing-matrix-panel.tsx','app/components/admin/telegram-serverless-catalog-panel.tsx',
          'lib/pricing-matrix.ts','lib/pos-checkout-attempt.ts','lib/pos-draft.ts',
          'tgcloud/endpoints/createPosOrder.js','tgcloud/endpoints/sendPosInvoice.js',
          'tgcloud/endpoints/manageProducts.js','tgcloud/lib/pos-pricing.js',
          'app/components/cart-context.tsx','app/page.tsx','lib/catalog-revision.ts',
          'lib/pos-recipient.ts','tgcloud/lib/product-price-update.js','scripts/validate-miniapp.mjs',
          'index.html','vite.config.ts','package.json','package-lock.json','tsconfig.miniapp.json','postcss.config.mjs',
          'tgcloud/schema.js','tgcloud/lib/inventory.js','tgcloud/lib/order-lifecycle.js',
          'tgcloud/lib/order-workflow.js','tgcloud/lib/order-controls.js','tgcloud/lib/order-cancellation.js',
          'tgcloud/lib/order-credit-refunds.js','tgcloud/lib/orders.js','tgcloud/lib/order-notifications.js',
          'tgcloud/lib/customer-order-notifications.js','tgcloud/lib/pos-invoice-refunds.js',
          'tgcloud/lib/promo-claims.js','tgcloud/lib/credits.js','tgcloud/lib/promos.js',
          'tgcloud/endpoints/manageOrders.js','tgcloud/endpoints/getMyOrders.js','tgcloud/endpoints/manageMyOrder.js',
          'tgcloud/endpoints/getPublicOrderQueue.js','tgcloud/endpoints/getMyOrderQueuePosition.js',
          'scripts/test-pos-invoice-delivery.mjs','scripts/test-checkout-idempotency.mjs',
          'scripts/test-shopfront-queue.mjs','scripts/test-pos-invoice-image.mjs','scripts/test-orders-pending-payments.mjs',
          'cloudflare/prime-media/test-worker.mjs','cloudflare/prime-media/src/index.mjs',
          'app/admin/admin-portrait.css','app/appearance.css','app/globals.css','app/layout.tsx',
          'app/components/admin/telegram-serverless-system-panel.tsx','lib/appearance.ts',
          'scripts/test-admin-portrait.mjs','scripts/test-admin-workspace.mjs',
          'scripts/test-appearance-native.mjs','scripts/test-appearance.mjs',
          'app/components/admin/pos-invoice-dialog.tsx','app/components/admin/telegram-serverless-orders-panel.tsx',

        }
        response=run(['gh','api',f'repos/{REPO}/actions/variables/PRIME_TERMUX_SOURCE_REQUEST'],check=False)
        if response.returncode or not response.stdout.strip():return
        envelope=json.loads(response.stdout)
        if 'value' not in envelope:return
        request=json.loads(envelope['value']);nonce=request.get('nonce','');paths=request.get('paths',[])
        if not re.fullmatch('[a-zA-Z0-9_-]{8,80}',nonce) or not isinstance(paths,list) or not paths or len(paths)>len(allowed) or len(set(paths))!=len(paths) or any(p not in allowed for p in paths):raise Blocked('Invalid scoped source review request')
        receipt=self.state/'source-review.json'
        if receipt.exists() and json.loads(receipt.read_text()).get('nonce')==nonce:return
        hash_only=request.get('hashOnly') is True
        export_repo=request.get('repository',REPO)
        if export_repo not in (REPO,BACKEND_REPO):raise Blocked('Source review repository is outside the approved scope')
        if not hash_only:
            privacy=json.loads(run(['gh','api',f'repos/{export_repo}']).stdout)
            if privacy.get('private') is not True:raise Blocked('Source-content export requires a private repository; hash-only review is available')
        files={};total=0
        for name in paths:
            safe_path(name)
            found=run(['git','show','HEAD:'+name],self.checkout,check=False)
            if found.returncode:files[name]={'missing':True};continue
            data=found.stdout;total+=len(data)
            if len(data)>1024*1024 or total>4*1024*1024 or b'\0' in data:raise Blocked('Source review exceeds limits')
            if hash_only:
                files[name]={'sha256':hashlib.sha256(data).hexdigest(),'bytes':len(data)};continue
            if re.search(rb'(?:gh[pousr]_[A-Za-z0-9]{20,}|github_pat_|[0-9]{8,12}:[A-Za-z0-9_-]{30,})',data):raise Blocked('Credential-like source value withheld from review export')
            sha=export_blob(export_repo,data)
            files[name]={'blob':sha,'sha256':hashlib.sha256(data).hexdigest(),'bytes':len(data)}
        inventory=None
        if request.get('frontendInventory') is True:
            # Hashes of tracked build inputs only. No environment, CLI state, runtime
            # data or backend/auth source is included in this metadata snapshot.
            entries={}
            names=text(['git','ls-tree','-r','--name-only','HEAD','--','app','lib','public','src','scripts',*sorted(ROOT_FILES)],self.checkout).splitlines()
            for name in names:
                if name.startswith('app/api/') or any(part.startswith('.') for part in PurePosixPath(name).parts):continue
                source_path(name)
                data=run(['git','show','HEAD:'+name],self.checkout).stdout
                entries[name]={'sha256':hashlib.sha256(data).hexdigest(),'bytes':len(data)}
            data=json.dumps(entries,sort_keys=True).encode()
            if len(data)>1024*1024:raise Blocked('Frontend inventory exceeds limit')
            sha=export_blob(export_repo,data)
            inventory={'blob':sha,'sha256':hashlib.sha256(data).hexdigest(),'files':len(entries)}
        sandboxHashes={}
        for name in paths:
            found=run(['git','show','HEAD:'+name],self.sandbox,check=False)
            sandboxHashes[name]=hashlib.sha256(found.stdout).hexdigest() if found.returncode==0 else None
        report={'repository':export_repo,'sandboxCommit':head(self.sandbox),'sandboxHashes':sandboxHashes,'nonce':nonce,'baseCommit':head(self.checkout),'tree':tree(self.checkout),'time':int(time.time()),'files':files,'frontendInventory':inventory}
        diagnostic=request.get('mediaFixtureDiagnostic')
        if diagnostic:
            release=diagnostic.get('release','');expected=diagnostic.get('testSha256','')
            if not re.fullmatch('[a-f0-9]{40}',release) or expected!='5ff448703eeab3b89bc85d0f64146cb8166d78a8d2e364ace78a3d7f9ff31a53':raise Blocked('Invalid reviewed media fixture diagnostic')
            candidate=self.state/'releases'/release/'validation';test=candidate/'cloudflare/prime-media/test-worker.mjs'
            if not test.is_file() or digest(test)!=expected:raise Blocked('Reviewed media fixture changed')
            self.validation_dependencies(candidate)
            run(['node_modules/.bin/rolldown','cloudflare/prime-media/src/index.mjs','--platform','browser','--format','esm','--file','cloudflare/prime-media/dist/worker.mjs'],candidate)
            probe=run(['node','cloudflare/prime-media/test-worker.mjs'],candidate,check=False)
            error=probe.stderr.decode(errors='replace')
            # Return only fixture line numbers and numeric assertion values; no raw output.
            report['mediaFixtureDiagnostic']={'release':release,'exitCode':probe.returncode,
              'lines':re.findall(r'test-worker\.mjs:(\d+):\d+',error),
              'actual':re.findall(r'actual:\s*(\d+)',error),
              'expected':re.findall(r'expected:\s*(\d+)',error),
              'errorTypes':re.findall(r'\b(AssertionError|TypeError|ReferenceError|SyntaxError)\b',error),
              'codes':re.findall(r'\b(?:ERR_[A-Z_]+|EACCES|ENOENT|ENOMEM)\b',error),
              'diagnostic':push_diagnostics(probe.stdout+b'\n'+probe.stderr),'stderrBytes':len(probe.stderr),'stdoutBytes':len(probe.stdout)}
        result=run(['gh','variable','set','PRIME_TERMUX_SOURCE_RESPONSE','--repo',REPO,'--body',json.dumps(report)],check=False)
        if result.returncode:raise Blocked('Could not report scoped source review')
        save(receipt,report)

    def recover_failed_validation(self,pending):
        job=json.loads(pending.read_text())
        if job.get('phase')!='validation':return
        response=run(['gh','api',f'repos/{REPO}/actions/variables/PRIME_TERMUX_RECOVERY_REQUEST'],check=False)
        if response.returncode:return
        request=json.loads(json.loads(response.stdout)['value'])
        if request!={'version':1,'release':job['release'],'baseCommit':job['baseCommit']}:return
        folder=self.state/'releases'/job['release'];m=manifest(folder/'payload')
        if m['baseCommit']!=job['baseCommit'] or head(self.sandbox)!=m['baseCommit'] or head(self.checkout)!=m['baseCommit'] or not clean(self.checkout):raise Blocked('Recovery baseline changed; preserving work')
        changed=set(text(['git','diff','--name-only'],self.sandbox).splitlines())|set(text(['git','ls-files','--others','--exclude-standard'],self.sandbox).splitlines())
        if not changed.issubset(m['sources']) or text(['git','diff','--cached','--name-only'],self.sandbox):raise Blocked('Unrelated edits prevent scoped validation recovery')
        originals={}
        for name,item in m['sources'].items():
            path=no_symlink(self.sandbox,name)
            if digest(path)!=item['sha256']:raise Blocked('Source changed after failed validation; preserving work: '+name)
            old=run(['git','show',m['baseCommit']+':'+name],self.sandbox,check=False)
            data=old.stdout if old.returncode==0 else None
            if (hashlib.sha256(data).hexdigest() if data is not None else None)!=item['before']:raise Blocked('Recovery source hash mismatch')
            originals[name]=data
        backup=folder/'failed-validation-source'
        if backup.exists():raise Blocked('Recovery evidence already exists')
        if (self.sandbox/'dist').is_symlink():raise Blocked('Symlinked build output prevents recovery')
        for name in originals:
            dest=backup/name;dest.parent.mkdir(parents=True,exist_ok=True);shutil.copy2(self.sandbox/name,dest)
        if (self.sandbox/'dist').exists():shutil.copytree(self.sandbox/'dist',folder/'failed-validation-dist')
        for name,data in originals.items():
            dest=self.sandbox/name
            if data is None:dest.unlink()
            else:dest.write_bytes(data)
        if (folder/'sandbox-dist-before').exists():
            if (self.sandbox/'dist').exists():shutil.rmtree(self.sandbox/'dist')
            shutil.copytree(folder/'sandbox-dist-before',self.sandbox/'dist')
        if not clean(self.sandbox):raise Blocked('Recovery left unexpected worktree changes; evidence retained')
        save(folder/'recovery.json',{'release':job['release'],'baseCommit':m['baseCommit'],'time':int(time.time())})
        pending.unlink();self.status('recovered_validation',release=job['release'])

    def private_release(self):
        response=run(['gh','api',f'repos/{REPO}/actions/variables/PRIME_TERMUX_BACKEND_RELEASE'],check=False)
        if response.returncode:return False
        envelope=json.loads(response.stdout)
        if 'value' not in envelope:return False
        request=json.loads(envelope['value'])
        if request.get('version')!=1 or request.get('repository')!=BACKEND_REPO or not re.fullmatch('[a-f0-9]{40}',request.get('commit','')):raise Blocked('Invalid private release request')
        if request.get('paused') is True:
            # Verify existing app access without downloading or applying an obsolete release.
            self.ensure_app()
            self.status('release_paused',release=request['commit'],reason='Queued release paused for review against the current project baseline')
            return True
        privacy=json.loads(run(['gh','api',f'repos/{BACKEND_REPO}']).stdout)
        if privacy.get('private') is not True:raise Blocked('Backend release repository must be private')
        sha=request['commit'];done=self.state/'completed.json'
        if done.exists() and json.loads(done.read_text()).get('release')==sha:return True
        folder=self.state/'releases'/sha;folder.mkdir(parents=True,exist_ok=True)
        if not (folder/'payload').exists():
            archive=folder/'release.tar.gz'
            with archive.open('wb') as out:
                result=subprocess.run(['gh','api',f'repos/{BACKEND_REPO}/tarball/{sha}'],stdout=out,stderr=subprocess.DEVNULL,timeout=300)
            if result.returncode:raise Blocked('Could not download private release')
            temp=folder/'unpacking'
            if temp.exists():shutil.rmtree(temp)
            temp.mkdir();unpack(archive,temp);temp.rename(folder/'payload')
        payload=folder/'payload';m=manifest(payload)
        self.isolated_release(payload,sha,m)
        return True

    def retained_validation_failure(self,sha):
        log=self.state/'service.log'
        if not log.is_file():return 'Failure details unavailable in worker status history'
        with log.open('rb') as f:
            f.seek(0,2);f.seek(max(0,f.tell()-2*1024*1024));lines=f.read().decode(errors='replace').splitlines()
        active=False;failure=None
        for line in lines:
            try:entry=json.loads(line)
            except (ValueError,TypeError):continue
            if not isinstance(entry,dict) or entry.get('appId')!=APP:continue
            if entry.get('state')=='validating' and entry.get('release')==sha:active=True;failure=None
            elif active and entry.get('state')=='blocked':
                reason=str(entry.get('reason',''))
                if reason.startswith(('Command failed:','Isolated build differs','Validated source changed:','Validation produced','Unexpected isolated','Worktrees changed during isolated')) and failure is None:failure=reason[:1500]
        return failure or 'Failure details unavailable in worker status history'

    def validation_dependencies(self,validation):
        for name in ('node_modules','.tgcloud','cloudflare/prime-media/node_modules'):
            source=self.checkout/name;target=validation/name
            if source.exists() and not target.exists():
                target.parent.mkdir(parents=True,exist_ok=True);target.symlink_to(source.resolve(),target_is_directory=True)
        media=validation/'cloudflare/prime-media'
        if (media/'package.json').is_file() and not (media/'node_modules/aws4fetch/package.json').is_file():
            # A nested Worker package has its own lockfile; root dependencies alone
            # do not reproduce the canonical release-validation environment.
            if (media/'node_modules').is_symlink():
                (media/'node_modules').unlink()
            lock=media/'package-lock.json'
            if not lock.is_file():raise Blocked('Media validation dependency lockfile missing')
            before={name:digest(media/name) for name in ('package.json','package-lock.json')}
            run(['npm','ci','--ignore-scripts','--no-audit','--no-fund'],media)
            if before!={name:digest(media/name) for name in before}:raise Blocked('Media dependency installation changed tracked manifests')

    def isolated_release(self,payload,sha,m):
        # A source-divergent Sandbox is preserved. Validate only the Checkout-based
        # candidate in a separate local worktree; never merge unrelated Sandbox work.
        preserved=m.get('preservedSandboxCommit','')
        if m.get('isolatedValidation') is not True or not re.fullmatch('[a-f0-9]{40}',preserved):raise Blocked('Private release requires an explicit preserved Sandbox baseline')
        # Validation belongs to Checkout's repository; Sandbox receives only the
        # exact validated source paths, so independent clones are supported.
        if head(self.sandbox)!=preserved or head(self.checkout)!=m['baseCommit'] or not clean(self.sandbox) or not clean(self.checkout):raise Blocked('Private release baseline changed; preserving local work')
        for root in (self.sandbox,self.checkout):
            for name,item in m['sources'].items():
                if digest(no_symlink(root,name))!=item.get('before'):raise Blocked('Private release source baseline mismatch: '+name)
        self.ensure_app()
        folder=payload.parent;validation=folder/'validation'
        if validation.exists():raise Blocked('Retained isolated validation: '+self.retained_validation_failure(sha))
        run(['git','worktree','add','--detach',str(validation),m['baseCommit']],self.checkout)
        save(self.state/'isolated-preparation.json',{'release':sha,'sandboxCommit':preserved,'checkoutCommit':m['baseCommit'],'worktree':str(validation)})
        self.validation_dependencies(validation)
        self.status('validating',release=sha,isolated=True)
        for name in m['sources']:
            target=no_symlink(validation,name);target.parent.mkdir(parents=True,exist_ok=True);shutil.copy2(payload/'source'/name,target)
        run(['npm','run','validate:miniapp'],validation)
        if regular_tree(validation/'dist')!=m['assets']:raise Blocked('Isolated build differs from reviewed assets')
        for name,item in m['sources'].items():
            if digest(validation/name)!=item['sha256']:raise Blocked('Validated source changed: '+name)
        run(['git','add','--',*m['sources']],validation)
        staged=set(text(['git','diff','--cached','--name-only'],validation).splitlines())
        if not staged.issubset(m['sources']):raise Blocked('Unexpected isolated staged files')
        if staged:run(COMMIT_GIT+['commit','-m','Apply validated private TGCloud release '+sha[:12]],validation)
        # Ignore only the two private local dependency links created above.
        for name in ('node_modules','.tgcloud','cloudflare/prime-media/node_modules'):
            if (validation/name).is_symlink():(validation/name).unlink()
        if not clean(validation):raise Blocked('Validation produced unexpected source changes')
        commit=head(validation)
        if head(self.sandbox)!=preserved or head(self.checkout)!=m['baseCommit'] or not clean(self.sandbox) or not clean(self.checkout):raise Blocked('Worktrees changed during isolated validation')
        # Record evidence before promotion; a partial promotion never auto-retries.
        save(self.state/'isolated-preparation.json',{'release':sha,'phase':'promotion','validatedCommit':commit,'sandboxCommit':preserved,'checkoutCommit':m['baseCommit']})
        for name in m['sources']:
            target=no_symlink(self.sandbox,name);target.parent.mkdir(parents=True,exist_ok=True);shutil.copy2(payload/'source'/name,target)
        run(['git','add','--',*m['sources']],self.sandbox)
        staged=set(text(['git','diff','--cached','--name-only'],self.sandbox).splitlines())
        if not staged.issubset(m['sources']):raise Blocked('Unexpected Sandbox staged files')
        if staged:run(COMMIT_GIT+['commit','-m','Apply only validated invoice changes '+sha[:12]],self.sandbox)
        sandbox_commit=head(self.sandbox)
        run(['git','merge','--ff-only',commit],self.checkout)
        if (self.checkout/'dist').exists():(self.checkout/'dist').rename(folder/'checkout-dist-before')
        shutil.copytree(validation/'dist',self.checkout/'dist')
        modules=[name for name in m['sources'] if name.startswith('tgcloud/')]
        pending={'phase':'deploy','release':sha,'commit':commit,'sandboxCommit':sandbox_commit,'assets':m['assets'],'modules':modules}
        save(self.state/'pending.json',pending)
        (self.state/'isolated-preparation.json').unlink()
        self.pending_deploy(pending)

    def once(self):
        pending=self.state/'pending.json'
        if not pending.exists():self.review_source()
        if pending.exists():self.recover_failed_validation(pending)
        if pending.exists():
            p=json.loads(pending.read_text())
            if p.get('phase')!='deploy':raise Blocked('Interrupted preparation; recovery files retained at '+str(self.state))
            self.pending_deploy(p);return
        if self.private_release():return
        if (self.state/'isolated-preparation.json').exists():raise Blocked('Interrupted isolated preparation retained for inspection')
        self.preflight()
        self.review_source()
        response=run(['gh','api',f'repos/{REPO}/git/ref/heads/{CHANNEL}'],check=False)
        if response.returncode:
            # Verify repo access separately; an absent queue is normal, an auth failure is not.
            run(['gh','api',f'repos/{REPO}'])
            self.status('waiting_for_release',commit=head(self.checkout));return
        sha=json.loads(response.stdout)['object']['sha']
        if not re.fullmatch('[0-9a-f]{40}',sha):raise Blocked('Invalid queue commit')
        done=self.state/'completed.json'
        if done.exists() and json.loads(done.read_text())['release']==sha:return
        folder=self.state/'releases'/sha;folder.mkdir(parents=True,exist_ok=True)
        archive=folder/'release.tar.gz'
        if not (folder/'payload').exists():
            with archive.open('wb') as out:
                p=subprocess.run(['gh','api',f'repos/{REPO}/tarball/{sha}'],stdout=out,stderr=subprocess.DEVNULL,timeout=300)
            if p.returncode:raise Blocked('Could not download release')
            temp=folder/'unpacking'
            if temp.exists():shutil.rmtree(temp)
            temp.mkdir();unpack(archive,temp);temp.rename(folder/'payload')
        payload=folder/'payload';m=manifest(payload)
        if head(self.sandbox)!=m['baseCommit']:raise Blocked('Release base differs from phone source; preserving local work')
        for root in (self.sandbox,self.checkout):
            for name,item in m['sources'].items():
                if digest(no_symlink(root,name))!=item.get('before'):raise Blocked('Source baseline mismatch: '+name)
        save(pending,{'phase':'validation','release':sha,'baseCommit':m['baseCommit']})
        self.status('validating',release=sha)
        if (self.sandbox/'dist').exists():shutil.copytree(self.sandbox/'dist',folder/'sandbox-dist-before',dirs_exist_ok=True)
        try:
            for name in m['sources']:
                dest=no_symlink(self.sandbox,name);dest.parent.mkdir(parents=True,exist_ok=True);shutil.copy2(payload/'source'/name,dest)
            run(['npm','run','validate:miniapp'],self.sandbox)
            if regular_tree(self.sandbox/'dist')!=m['assets']:raise Blocked('Sandbox build differs from the reviewed release assets')
            for name,item in m['sources'].items():
                if digest(self.sandbox/name)!=item['sha256']:raise Blocked('Validated source changed unexpectedly')
            # Commit reviewed source paths only; generated dist stays subject to the project's ignore rules.
            if m['sources']:run(['git','add','--',*m['sources']],self.sandbox)
            staged=set(text(['git','diff','--cached','--name-only'],self.sandbox).splitlines())
            if not staged.issubset(m['sources']):raise Blocked('Unexpected staged paths after validation')
            if staged:run(COMMIT_GIT+['commit','-m','Apply validated TGCloud release '+sha[:12]],self.sandbox)
            if not clean(self.sandbox):raise Blocked('Validation produced unexpected worktree changes')
        except Exception:
            # Preserve diagnostics and files for recovery; do not guess which local edits can be discarded.
            self.status('validation_failed',release=sha,recovery=str(folder));raise
        commit=head(self.sandbox)
        save(pending,{'phase':'promotion','release':sha,'commit':commit})
        if head(self.checkout)!=m['baseCommit'] or not clean(self.checkout):raise Blocked('Checkout changed during validation')
        run(['git','merge','--ff-only',commit],self.checkout)
        if (self.checkout/'dist').exists():(self.checkout/'dist').rename(folder/'checkout-dist-before')
        shutil.copytree(self.sandbox/'dist',self.checkout/'dist')
        modules=['tgcloud/'+name.removeprefix('tgcloud/') for name in m['sources'] if name.startswith('tgcloud/')]
        p={'phase':'deploy','release':sha,'commit':commit,'assets':m['assets'],'modules':modules};save(pending,p)
        self.pending_deploy(p)

def main():
    parser=argparse.ArgumentParser();parser.add_argument('--once',action='store_true');parser.add_argument('--home',type=Path,default=Path.home());args=parser.parse_args()
    agent=Agent(args.home)
    with (agent.state/'lock').open('w') as lock:
        try:fcntl.flock(lock,fcntl.LOCK_EX|fcntl.LOCK_NB)
        except BlockingIOError:raise SystemExit('Agent already running')
        while True:
            try:
                if update_agent():os.execv(sys.executable,[sys.executable,str(Path(__file__).resolve()),*sys.argv[1:]])
                agent.once()
            except Exception as error:agent.status('blocked',reason=str(error) if isinstance(error,Blocked) else type(error).__name__)
            if args.once:break
            time.sleep(60)
if __name__=='__main__':main()
