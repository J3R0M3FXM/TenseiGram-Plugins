import importlib.util,io,json,subprocess,tarfile,tempfile,unittest
from pathlib import Path
from unittest.mock import patch
P=Path(__file__).resolve().parents[1]/'scripts/termux-deploy/agent.py'
spec=importlib.util.spec_from_file_location('deploy_agent',P);a=importlib.util.module_from_spec(spec);spec.loader.exec_module(a)

class TermuxDeployTest(unittest.TestCase):
    def test_archive_rejects_traversal_links_and_hidden_state(self):
        for name,kind in [('repo/../outside',tarfile.REGTYPE),('repo/source/.tgcloud/credentials',tarfile.REGTYPE),('repo/dist/link',tarfile.SYMTYPE)]:
            with self.subTest(name=name),tempfile.TemporaryDirectory() as tmp:
                p=Path(tmp);archive=p/'x.tar'
                with tarfile.open(archive,'w') as t:
                    d=tarfile.TarInfo('repo');d.type=tarfile.DIRTYPE;t.addfile(d)
                    f=tarfile.TarInfo(name);f.type=kind;f.size=0;f.linkname='/outside';t.addfile(f,io.BytesIO(b''))
                with self.assertRaises(a.Blocked):a.unpack(archive,p/'payload')
    def fixture(self,tmp):
        home=Path(tmp);sandbox=home/'Prime-TGCloud-Sandbox';sandbox.mkdir();checkout=home/'Prime-TGCloud-Checkout'
        def git(*args,cwd=sandbox):return subprocess.check_output(['git',*args],cwd=cwd,stderr=subprocess.DEVNULL).decode().strip()
        git('init','-b','sandbox');git('config','user.name','Fixture');git('config','user.email','fixture@example.test')
        (sandbox/'.gitignore').write_text('dist/\n.tgcloud/\n');(sandbox/'app').mkdir();(sandbox/'app/view.ts').write_text('old')
        git('add','.');git('commit','-m','baseline');base=git('rev-parse','HEAD');git('worktree','add','-b','checkout',str(checkout))
        agent=a.Agent(home);sha='b'*40;payload=agent.state/'releases'/sha/'payload';(payload/'source/app').mkdir(parents=True);(payload/'dist').mkdir()
        (payload/'source/app/view.ts').write_text('new');(payload/'source/tgcloud/lib').mkdir(parents=True);(payload/'source/tgcloud/lib/shared.js').write_text('export const value=1;')
        (payload/'dist/index.html').write_text('validated')
        m={'version':1,'appId':a.APP,'baseCommit':base,'sources':{'app/view.ts':{'before':a.digest(sandbox/'app/view.ts'),'sha256':a.digest(payload/'source/app/view.ts')},'tgcloud/lib/shared.js':{'before':None,'sha256':a.digest(payload/'source/tgcloud/lib/shared.js')}},'assets':a.regular_tree(payload/'dist')}
        (payload/'manifest.json').write_text(json.dumps(m))
        return agent,payload,sha,m
    def test_validated_promotion_exact_assets_scoped_push_and_idempotency(self):
        with tempfile.TemporaryDirectory() as tmp:
            agent,payload,sha,m=self.fixture(tmp);real_run=a.run;calls=[]
            def fake(args,cwd=None,check=True):
                calls.append(args)
                if args[0]=='git':return real_run(args,cwd,check)
                if args[:2]==['gh','api']:return subprocess.CompletedProcess(args,0,json.dumps({'object':{'sha':sha}}).encode(),b'')
                if args==['npm','run','validate:miniapp']:
                    import shutil;shutil.copytree(payload/'dist',agent.sandbox/'dist',dirs_exist_ok=True)
                return subprocess.CompletedProcess(args,0,a.APP.encode(),b'')
            with patch.object(a,'run',fake),patch.object(agent,'status'):
                agent.once();agent.once()
            self.assertEqual(a.head(agent.sandbox),a.head(agent.checkout));self.assertTrue(a.clean(agent.checkout))
            self.assertEqual(a.regular_tree(agent.checkout/'dist'),m['assets'])
            pushes=[c for c in calls if 'push' in c];self.assertEqual(pushes,[a.CLI+['push','dist/','tgcloud/lib/shared.js']])
            self.assertEqual(calls.count(a.CLI+['fetch']),1)
            self.assertEqual(json.loads((agent.state/'completed.json').read_text())['release'],sha)
            self.assertFalse((agent.state/'pending.json').exists())
    def test_failed_push_retries_without_rebuilding_and_rechecks_app(self):
        with tempfile.TemporaryDirectory() as tmp:
            agent,payload,sha,m=self.fixture(tmp);real_run=a.run;calls=[];fail=[True];app=[a.APP]
            def fake(args,cwd=None,check=True):
                calls.append(args)
                if args[0]=='git':return real_run(args,cwd,check)
                if args[:2]==['gh','api']:return subprocess.CompletedProcess(args,0,json.dumps({'object':{'sha':sha}}).encode(),b'')
                if args==['npm','run','validate:miniapp']:
                    import shutil;shutil.copytree(payload/'dist',agent.sandbox/'dist',dirs_exist_ok=True)
                if 'push' in args and fail[0]:raise a.Blocked('simulated network failure')
                return subprocess.CompletedProcess(args,0,app[0].encode(),b'')
            with patch.object(a,'run',fake),patch.object(agent,'status'):
                with self.assertRaises(a.Blocked):agent.once()
                self.assertTrue((agent.state/'pending.json').exists());app[0]='app999'
                with self.assertRaises(a.Blocked):agent.once()
                app[0]=a.APP;fail[0]=False;agent.once()
            self.assertEqual(calls.count(['npm','run','validate:miniapp']),1)
            self.assertTrue((agent.state/'completed.json').exists())
    def test_dirty_worktree_and_changed_release_hash_never_deploy(self):
        with tempfile.TemporaryDirectory() as tmp:
            agent,payload,sha,m=self.fixture(tmp)
            (agent.checkout/'local-work.txt').write_text('keep this')
            with self.assertRaises(a.Blocked):agent.preflight()
            self.assertEqual((agent.checkout/'local-work.txt').read_text(),'keep this')
            (payload/'dist/index.html').write_text('tampered')
            with self.assertRaises(a.Blocked):a.manifest(payload)
    def test_local_symlinks_and_directory_targets_are_rejected(self):
        with tempfile.TemporaryDirectory() as tmp:
            root=Path(tmp);(root/'app').symlink_to('/tmp',target_is_directory=True)
            with self.assertRaises(a.Blocked):a.no_symlink(root,'app/view.ts')
            (root/'directory').mkdir()
            with self.assertRaises(a.Blocked):a.no_symlink(root,'directory')

class InstallerTest(unittest.TestCase):
    def test_pinned_install_uses_existing_projects_and_creates_supervised_worker(self):
        import os,shutil,sys
        with tempfile.TemporaryDirectory(prefix='termux setup ') as tmp:
            root=Path(tmp);home=root/'home';prefix=root/'prefix';bins=prefix/'bin';bins.mkdir(parents=True)
            home.mkdir();(home/'Prime-TGCloud-Sandbox').mkdir();(home/'Prime-TGCloud-Checkout').mkdir()
            (prefix/'etc/profile.d').mkdir(parents=True)
            (prefix/'etc/profile.d/start-services.sh').write_text('mkdir -p "$PREFIX/var/service/prime-tgcloud-deploy/supervise"\nmkfifo "$PREFIX/var/service/prime-tgcloud-deploy/supervise/ok"\n')
            programs={'pkg':'exit 0','npm':'exit 0','sv':'echo fixture-service-started','gh':'''if [ "$1" = api ]; then
 printf "cHJpbnQoJ2ZpeHR1cmUgd29ya2VyJykK\\n"
fi
exit 0'''}
            for name,body in programs.items():
                file=bins/name;file.write_text('#!/bin/sh\n'+body+'\n');file.chmod(0o700)
            (bins/'python').symlink_to(sys.executable)
            env=dict(os.environ,HOME=str(home),PREFIX=str(prefix),PATH=str(bins)+':'+os.environ['PATH'])
            result=subprocess.run(['bash',str(P.parent/'install.sh'),'c'*40],env=env,capture_output=True,text=True,timeout=30)
            self.assertEqual(result.returncode,0,result.stderr)
            agent=home/'.local/share/prime-tgcloud-deploy/agent.py'
            self.assertIn('fixture worker',agent.read_text())
            self.assertEqual((agent.parent/'installer-commit').read_text().strip(),'c'*40)
            service=prefix/'var/service/prime-tgcloud-deploy'
            self.assertFalse((service/'down').exists());self.assertIn(str(agent),(service/'run').read_text())
            self.assertFalse((home/'Prime-TGCloud-Checkout/.tgcloud').exists())


class AgentUpgradeTest(unittest.TestCase):
    def test_identical_contents_with_different_histories_align_without_file_changes(self):
        with tempfile.TemporaryDirectory() as tmp:
            agent,payload,sha,m=TermuxDeployTest().fixture(tmp)
            for project in [agent.sandbox,agent.checkout]:a.run(['git','commit','--allow-empty','-m',project.name],project)
            before=a.tree(agent.sandbox);self.assertNotEqual(a.head(agent.sandbox),a.head(agent.checkout))
            with patch.object(agent,'ensure_app'):agent.preflight()
            self.assertEqual(a.head(agent.sandbox),a.head(agent.checkout));self.assertEqual(a.tree(agent.checkout),before)
            self.assertTrue(a.clean(agent.sandbox));self.assertTrue(a.clean(agent.checkout))
    def test_different_source_contents_are_preserved_and_not_auto_merged(self):
        with tempfile.TemporaryDirectory() as tmp:
            agent,payload,sha,m=TermuxDeployTest().fixture(tmp)
            (agent.checkout/'app/view.ts').write_text('checkout-only work')
            a.run(['git','add','.'],agent.checkout);a.run(['git','commit','-m','preserved checkout work'],agent.checkout)
            before=[a.head(agent.sandbox),a.head(agent.checkout)]
            with self.assertRaises(a.Blocked):agent.preflight()
            self.assertEqual([a.head(agent.sandbox),a.head(agent.checkout)],before)
            self.assertEqual((agent.checkout/'app/view.ts').read_text(),'checkout-only work')
    def test_agent_update_is_pinned_verified_and_syntax_checked_before_replacement(self):
        with tempfile.TemporaryDirectory() as tmp:
            path=Path(tmp)/'agent.py';path.write_text('old = True\n');code=b'new = True\n'
            manifest={'version':1,'commit':'c'*40,'sha256':a.hashlib.sha256(code).hexdigest()};calls=[]
            def fake(args,cwd=None,check=True):
                calls.append(args)
                body=json.dumps({'value':json.dumps(manifest)}).encode() if len(calls)==1 else code
                return subprocess.CompletedProcess(args,0,body,b'')
            with patch.object(a,'run',fake):self.assertTrue(a.update_agent(path))
            self.assertEqual(path.read_bytes(),code);self.assertEqual(path.with_suffix('.previous.py').read_text(),'old = True\n')
            self.assertIn('?ref='+'c'*40,calls[-1][-1])
            calls.clear();manifest['sha256']='0'*64
            with patch.object(a,'run',fake),self.assertRaises(a.Blocked):a.update_agent(path)
            self.assertEqual(path.read_bytes(),code)
            good=path.read_bytes();code=b'def broken('
            calls.clear();manifest['sha256']=a.hashlib.sha256(code).hexdigest()
            with patch.object(a,'run',fake),self.assertRaises(SyntaxError):a.update_agent(path)
            self.assertEqual(path.read_bytes(),good)


class EqualizerRemovalTest(unittest.TestCase):
    def test_owner_cleanup_preserves_other_app_files_and_ignored_recovery(self):
        with tempfile.TemporaryDirectory() as tmp:
            agent,payload,sha,m=TermuxDeployTest().fixture(tmp)
            root=agent.sandbox
            (root/'.gitignore').write_text((root/'.gitignore').read_text()+'equalizer-android/build/\n')
            (root/'.github/workflows').mkdir(parents=True)
            (root/'.github/workflows/keep.yml').write_text('keep workflow')
            a.run(['git','add','.'],root);a.run(['git','commit','-m','shared fixture config'],root)
            a.run(['git','merge','--ff-only',a.head(root)],agent.checkout)
            (root/'equalizer-android/app').mkdir(parents=True)
            (root/'equalizer-android/app/source.java').write_text('equalizer source')
            (root/'.github/workflows/build-equalizer-apk.yml').write_text('abandoned workflow')
            a.run(['git','add','.'],root);a.run(['git','commit','-m','equalizer addition'],root)
            (root/'equalizer-android/build').mkdir();(root/'equalizer-android/build/cached.apk').write_bytes(b'cache')
            self.assertTrue(a.clean(root))
            with patch.object(agent,'ensure_app'):agent.preflight()
            for project in (root,agent.checkout):
                self.assertFalse((project/'equalizer-android').exists())
                self.assertFalse((project/'.github/workflows/build-equalizer-apk.yml').exists())
                self.assertEqual((project/'.github/workflows/keep.yml').read_text(),'keep workflow')
                self.assertEqual((project/'app/view.ts').read_text(),'old')
                self.assertTrue(a.clean(project))
            self.assertEqual(a.head(root),a.head(agent.checkout))
            recovery=list((agent.state/'recovery').rglob('cached.apk'))
            self.assertEqual(len(recovery),1);self.assertEqual(recovery[0].read_bytes(),b'cache')
            head=a.head(root)
            with patch.object(agent,'ensure_app'):agent.preflight()
            self.assertEqual(a.head(root),head)

if __name__=='__main__':unittest.main()

class SourceReviewTest(unittest.TestCase):
    def test_private_paths_are_rejected_and_only_requested_tracked_source_is_exported(self):
        with tempfile.TemporaryDirectory() as tmp:
            agent,_,_,_=TermuxDeployTest().fixture(tmp)
            forbidden={'nonce':'review123','paths':['tgcloud/lib/auth.js']}
            with patch.object(a,'run',return_value=subprocess.CompletedProcess([],0,json.dumps({'value':json.dumps(forbidden)}).encode(),b'')):
                with self.assertRaises(a.Blocked):agent.review_source()
            name='lib/pos-invoice-image.ts';(agent.sandbox/'lib').mkdir();(agent.sandbox/name).write_text('export const title="Invoice";')
            subprocess.run(['git','add',name],cwd=agent.sandbox,check=True,capture_output=True)
            subprocess.run(['git','commit','-m','invoice source'],cwd=agent.sandbox,check=True,capture_output=True)
            subprocess.run(['git','merge','--ff-only',str(a.head(agent.sandbox))],cwd=agent.checkout,check=True,capture_output=True)
            original=a.run;reported=[]
            def run(args,cwd=None,check=True):
                if args[:2]==['gh','api'] and args[-1]==f'repos/{a.REPO}':return subprocess.CompletedProcess(args,0,b'{"private":true}',b'')
                if args[:2]==['gh','api']:return subprocess.CompletedProcess(args,0,json.dumps({'value':json.dumps({'nonce':'review123','paths':[name]})}).encode(),b'')
                if args[:2]==['gh','variable']:reported.append(json.loads(args[-1]));return subprocess.CompletedProcess(args,0,b'',b'')
                return original(args,cwd,check)
            original_subprocess=subprocess.run;uploads=[]
            def upload(args,**kwargs):
                if args[:2]==['gh','api']:
                    uploads.append(json.loads(kwargs['input']));return subprocess.CompletedProcess(args,0,json.dumps({'sha':'c'*40}).encode(),b'')
                return original_subprocess(args,**kwargs)
            with patch.object(a,'run',side_effect=run),patch.object(a.subprocess,'run',side_effect=upload):agent.review_source();agent.review_source()
            self.assertEqual(len(uploads),1);self.assertEqual(a.base64.b64decode(uploads[0]['content']),b'export const title="Invoice";')
            self.assertEqual(list(reported[0]['files']),[name]);self.assertEqual(reported[0]['baseCommit'],a.head(agent.checkout))

class FrontendInventoryTest(unittest.TestCase):
    def test_inventory_excludes_api_hidden_and_backend_source(self):
        with tempfile.TemporaryDirectory() as tmp:
            agent,_,_,_=TermuxDeployTest().fixture(tmp)
            for name in ['app/api/private.ts','app/.private.ts','lib/view.ts','tgcloud/lib/auth.js','index.html']:
                p=agent.sandbox/name;p.parent.mkdir(parents=True,exist_ok=True);p.write_text('fixture')
            a.run(['git','add','.'],agent.sandbox);a.run(['git','commit','-m','inputs'],agent.sandbox)
            a.run(['git','merge','--ff-only',a.head(agent.sandbox)],agent.checkout)
            original=a.run;uploads=[];reports=[]
            def run(args,cwd=None,check=True):
                if args[:2]==['gh','api'] and args[-1]==f'repos/{a.REPO}':return subprocess.CompletedProcess(args,0,b'{"private":true}',b'')
                if args[:2]==['gh','api']:return subprocess.CompletedProcess(args,0,json.dumps({'value':json.dumps({'nonce':'inventory123','paths':['index.html'],'frontendInventory':True})}).encode(),b'')
                if args[:2]==['gh','variable']:reports.append(json.loads(args[-1]));return subprocess.CompletedProcess(args,0,b'',b'')
                return original(args,cwd,check)
            original_subprocess=subprocess.run
            def upload(args,**kwargs):
                if args[:2]==['gh','api']:
                    uploads.append(a.base64.b64decode(json.loads(kwargs['input'])['content']));return subprocess.CompletedProcess(args,0,json.dumps({'sha':'c'*40}).encode(),b'')
                return original_subprocess(args,**kwargs)
            with patch.object(a,'run',side_effect=run),patch.object(a.subprocess,'run',side_effect=upload):agent.review_source()
            inventory=json.loads(uploads[-1]);self.assertEqual(set(inventory),{'app/view.ts','lib/view.ts','index.html'})
            self.assertEqual(reports[-1]['frontendInventory']['files'],3)

class ValidationFailureMetadataTest(unittest.TestCase):
    def test_failure_reports_only_regression_filename_without_raw_output(self):
        result=subprocess.CompletedProcess([],1,b'private customer content',b'private-token\n at file:///private/device/scripts/test-pos-ui.mjs:12:3')
        with patch.object(a.subprocess,'run',return_value=result),self.assertRaises(a.Blocked) as caught:a.run(['npm','run','validate:miniapp'])
        self.assertIn('test-pos-ui.mjs',str(caught.exception));self.assertNotIn('private-token',str(caught.exception));self.assertNotIn('customer content',str(caught.exception))

class GitArchiveRootDirectoriesTest(unittest.TestCase):
    def test_regular_release_archive_accepts_source_and_dist_parent_directories(self):
        with tempfile.TemporaryDirectory() as tmp:
            root=Path(tmp);archive=root/'release.tar'
            with tarfile.open(archive,'w') as output:
                for name in ['repo','repo/source','repo/source/app','repo/dist']:
                    item=tarfile.TarInfo(name);item.type=tarfile.DIRTYPE;output.addfile(item)
                for name,data in [('repo/manifest.json',b'{}'),('repo/source/app/view.ts',b'view'),('repo/dist/index.html',b'page')]:
                    item=tarfile.TarInfo(name);item.size=len(data);output.addfile(item,io.BytesIO(data))
            a.unpack(archive,root/'out');self.assertEqual((root/'out/source/app/view.ts').read_bytes(),b'view');self.assertEqual((root/'out/dist/index.html').read_bytes(),b'page')

class ScopedValidationRecoveryTest(unittest.TestCase):
    def prepare(self,tmp):
        import shutil
        agent,payload,sha,m=TermuxDeployTest().fixture(tmp)
        for name in m['sources']:
            p=agent.sandbox/name;p.parent.mkdir(parents=True,exist_ok=True);shutil.copy2(payload/'source'/name,p)
        folder=payload.parent;(folder/'sandbox-dist-before').mkdir();(folder/'sandbox-dist-before/index.html').write_text('old build')
        (agent.sandbox/'dist').mkdir();(agent.sandbox/'dist/index.html').write_text('failed build')
        pending=agent.state/'pending.json';a.save(pending,{'phase':'validation','release':sha,'baseCommit':m['baseCommit']})
        return agent,pending,folder,m
    def call(self,agent,pending,m):
        original=a.run
        def fake(args,cwd=None,check=True):
            if args[:2]==['gh','api']:return subprocess.CompletedProcess(args,0,json.dumps({'value':json.dumps({'version':1,'release':json.loads(pending.read_text())['release'],'baseCommit':m['baseCommit']})}).encode(),b'')
            return original(args,cwd,check)
        with patch.object(a,'run',side_effect=fake),patch.object(agent,'status'):agent.recover_failed_validation(pending)
    def test_exact_failed_sources_are_archived_then_restored_without_touching_checkout(self):
        with tempfile.TemporaryDirectory() as tmp:
            agent,pending,folder,m=self.prepare(tmp);self.call(agent,pending,m)
            self.assertTrue(a.clean(agent.sandbox));self.assertTrue(a.clean(agent.checkout));self.assertFalse(pending.exists())
            self.assertEqual((agent.sandbox/'app/view.ts').read_text(),'old');self.assertFalse((agent.sandbox/'tgcloud/lib/shared.js').exists())
            self.assertEqual((folder/'failed-validation-source/app/view.ts').read_text(),'new');self.assertEqual((folder/'failed-validation-dist/index.html').read_text(),'failed build')
            self.assertEqual((agent.sandbox/'dist/index.html').read_text(),'old build')
    def test_unknown_local_edits_block_recovery_and_are_preserved(self):
        for extra in [True,False]:
            with self.subTest(extra=extra),tempfile.TemporaryDirectory() as tmp:
                agent,pending,folder,m=self.prepare(tmp)
                p=agent.sandbox/('personal-work.txt' if extra else 'app/view.ts');p.write_text('preserve this')
                with self.assertRaises(a.Blocked):self.call(agent,pending,m)
                self.assertEqual(p.read_text(),'preserve this');self.assertTrue(pending.exists());self.assertFalse((folder/'failed-validation-source').exists())

class PushDiagnosticsTest(unittest.TestCase):
    def test_actionable_error_is_retained_while_sensitive_details_are_withheld(self):
        value=a.push_diagnostics(b'Error: unknown argument tgcloud/lib/file.js\nError: authorization Bearer secret-value\nError: invalid token abc\nHTTP 403 https://private.test?key=bad\nFailed for person@example.test 1234567890 '+b'a'*60)
        self.assertIn('unknown argument',value);self.assertIn('HTTP 403',value)
        self.assertIn('Server has new revisions',a.push_diagnostics(b'Server has new revisions since your last sync.\n Server revision: 40\n Your revision: 39'))
        for secret in ['secret-value','private.test','person@example.test','1234567890','a'*60]:self.assertNotIn(secret,value)

class ProductModuleBundlingTest(unittest.TestCase):
    def test_packaging_reuses_validated_function_without_changing_checkout_or_credentials(self):
        import shutil
        with tempfile.TemporaryDirectory() as tmp:
            agent,_,_,_=TermuxDeployTest().fixture(tmp)
            endpoint="import { db, EndpointError } from 'sdk';\nimport { updateVariantPrices } from '../lib/product-price-update.js';\nexport default async function handler(input){return updateVariantPrices(input);}\n"
            helper="import { db, EndpointError } from 'sdk';\nexport async function updateVariantPrices(input){return input;}\n"
            regression="const source=readFileSync('tgcloud/lib/product-price-update.js','utf8').replace(/^import .*;\\n/gm,'').replace('export async function','async function');\nconst update=new Function('db','EndpointError',source+';return updateVariantPrices;')(db,EndpointError);"
            for name,value in [('tgcloud/endpoints/manageProducts.js',endpoint),('tgcloud/lib/product-price-update.js',helper),('scripts/test-product-price-update.mjs',regression)]:
                p=agent.sandbox/name;p.parent.mkdir(parents=True,exist_ok=True);p.write_text(value)
            a.run(['git','add','.'],agent.sandbox);a.run(['git','commit','-m','validated modular prices'],agent.sandbox);a.run(['git','merge','--ff-only',a.head(agent.sandbox)],agent.checkout)
            (agent.checkout/'.tgcloud').mkdir();(agent.checkout/'.tgcloud/credentials').write_text('owner-secret')
            (agent.checkout/'dist').mkdir();(agent.checkout/'dist/index.html').write_text('validated asset')
            pending={'commit':a.head(agent.checkout),'modules':['tgcloud/lib/product-price-update.js','tgcloud/endpoints/manageProducts.js'],'assets':a.regular_tree(agent.checkout/'dist')}
            original=a.run;calls=[]
            def fake(args,cwd=None,check=True):
                calls.append(args)
                if args[0] in ['node','npm']:return subprocess.CompletedProcess(args,0,a.APP.encode(),b'')
                return original(args,cwd,check)
            with patch.object(a,'run',side_effect=fake):
                with agent.deployment_workspace(pending) as (root,modules):
                    self.assertNotEqual(root,agent.checkout);self.assertEqual(modules,['tgcloud/endpoints/manageProducts.js'])
                    self.assertFalse((root/'tgcloud/lib/product-price-update.js').exists());self.assertIn('async function updateVariantPrices(input)',(root/'tgcloud/endpoints/manageProducts.js').read_text())
                    self.assertNotIn("from '../lib/product-price-update.js'",(root/'tgcloud/endpoints/manageProducts.js').read_text());self.assertTrue((root/'.tgcloud').is_symlink())
                    self.assertEqual(a.regular_tree(root/'dist'),pending['assets'])
                self.assertFalse(root.exists())
            self.assertEqual((agent.checkout/'tgcloud/endpoints/manageProducts.js').read_text(),endpoint)
            self.assertEqual((agent.checkout/'.tgcloud/credentials').read_text(),'owner-secret');self.assertTrue(a.clean(agent.checkout))
            self.assertIn(['node','bundle-price-regression.mjs'],calls)
    def test_unexpected_helper_or_import_shapes_are_rejected(self):
        for endpoint,helper in [('missing','unknown'),("import { updateVariantPrices } from '../lib/product-price-update.js';\n",'unknown')]:
            with self.assertRaises(a.Blocked):a.bundled_product_prices(endpoint,helper)

class SourceReviewWithUnrelatedWorkTest(unittest.TestCase):
    def test_read_only_review_precedes_blocked_promotion_without_merging_work(self):
        with tempfile.TemporaryDirectory() as tmp:
            agent,_,_,_=TermuxDeployTest().fixture(tmp);order=[]
            with patch.object(agent,'review_source',side_effect=lambda:order.append('review')),patch.object(agent,'preflight',side_effect=a.Blocked('Unrelated work preserved')):
                with self.assertRaises(a.Blocked):agent.once()
            self.assertEqual(order,['review']);self.assertTrue(a.clean(agent.sandbox));self.assertTrue(a.clean(agent.checkout))

class PublicRepositoryReviewBoundaryTest(unittest.TestCase):
    def test_public_repository_rejects_source_bytes_and_hash_only_never_uploads_source(self):
        with tempfile.TemporaryDirectory() as tmp:
            agent,_,_,_=TermuxDeployTest().fixture(tmp);original=a.run
            (agent.sandbox/'index.html').write_text('Private source fixture: do not upload its bytes')
            a.run(['git','add','index.html'],agent.sandbox);a.run(['git','commit','-m','private source fixture'],agent.sandbox);a.run(['git','merge','--ff-only',a.head(agent.sandbox)],agent.checkout)
            request={'nonce':'public-review123','paths':['index.html']};reported=[]
            def fake(args,cwd=None,check=True):
                if args[:2]==['gh','api']:
                    data={'private':False} if args[-1]==f'repos/{a.REPO}' else {'value':json.dumps(request)}
                    return subprocess.CompletedProcess(args,0,json.dumps(data).encode(),b'')
                if args[:2]==['gh','variable']:reported.append(json.loads(args[-1]));return subprocess.CompletedProcess(args,0,b'',b'')
                return original(args,cwd,check)
            with patch.object(a,'run',side_effect=fake):
                with self.assertRaises(a.Blocked):agent.review_source()
            self.assertFalse(reported)
            request['hashOnly']=True
            with patch.object(a,'run',side_effect=fake),patch.object(a.subprocess,'run',wraps=subprocess.run) as executed:
                agent.review_source()
                self.assertFalse(any(call.args[0][:2]==['gh','api'] for call in executed.call_args_list))
            self.assertEqual(reported[0]['files']['index.html']['sha256'],a.digest(agent.checkout/'index.html'));self.assertNotIn('blob',reported[0]['files']['index.html']);self.assertNotIn('Private source fixture',json.dumps(reported))
    def test_approved_backend_export_requires_private_visibility_and_targets_only_private_repo(self):
        with tempfile.TemporaryDirectory() as tmp:
            agent,_,_,_=TermuxDeployTest().fixture(tmp);original=a.run
            request={'nonce':'private-review123','paths':['app/components/admin/telegram-serverless-orders-panel.tsx'],'repository':a.BACKEND_REPO}
            path=agent.sandbox/request['paths'][0];path.parent.mkdir(parents=True);path.write_text('Private backend-review fixture')
            original(['git','add','.'],agent.sandbox);original(['git','commit','-m','fixture'],agent.sandbox);original(['git','merge','--ff-only',a.head(agent.sandbox)],agent.checkout)
            privacy=[False];reported=[];uploads=[]
            def fake(args,cwd=None,check=True):
                if args[:2]==['gh','api']:
                    data={'private':privacy[0]} if args[-1]==f'repos/{a.BACKEND_REPO}' else {'value':json.dumps(request)}
                    return subprocess.CompletedProcess(args,0,json.dumps(data).encode(),b'')
                if args[:2]==['gh','variable']:reported.append(json.loads(args[-1]));return subprocess.CompletedProcess(args,0,b'',b'')
                return original(args,cwd,check)
            def upload(args,**kwargs):
                uploads.append(args);return subprocess.CompletedProcess(args,0,json.dumps({'sha':'a'*40}).encode(),b'')
            with patch.object(a,'run',side_effect=fake):
                with self.assertRaises(a.Blocked):agent.review_source()
            privacy[0]=True
            with patch.object(a,'run',side_effect=fake),patch.object(a.subprocess,'run',side_effect=lambda args,**kw: upload(args,**kw) if args[:2]==['gh','api'] else subprocess.CompletedProcess(args,0,b'Private backend-review fixture' if args[:2]==['git','show'] else b'',b'')):
                agent.review_source()
            self.assertEqual(len(uploads),1);self.assertEqual(uploads[0][-3],f'repos/{a.BACKEND_REPO}/git/blobs');self.assertEqual(reported[0]['repository'],a.BACKEND_REPO)

class IsolatedPrivateReleaseTest(unittest.TestCase):
    def test_divergent_sandbox_work_is_preserved_and_failed_push_retries_exact_validated_release(self):
        with tempfile.TemporaryDirectory() as tmp:
            agent,payload,sha,m=TermuxDeployTest().fixture(tmp);original=a.run;calls=[];fail=[True]
            (agent.sandbox/'userbot').mkdir();(agent.sandbox/'userbot/pending.js').write_text('Unpublished Sandbox work')
            original(['git','add','.'],agent.sandbox);original(['git','commit','-m','keep unpublished userbot'],agent.sandbox)
            m.update(isolatedValidation=True,preservedSandboxCommit=a.head(agent.sandbox));(payload/'manifest.json').write_text(json.dumps(m))
            def fake(args,cwd=None,check=True):
                calls.append(args)
                if args[0]=='git':return original(args,cwd,check)
                if args[:2]==['gh','api']:
                    if args[-1]==f'repos/{a.BACKEND_REPO}':data={'private':True}
                    elif args[-1].endswith('PRIME_TERMUX_BACKEND_RELEASE'):data={'value':json.dumps({'version':1,'repository':a.BACKEND_REPO,'commit':sha})}
                    else:return subprocess.CompletedProcess(args,1,b'',b'Not found')
                    return subprocess.CompletedProcess(args,0,json.dumps(data).encode(),b'')
                if args==['npm','run','validate:miniapp']:
                    import shutil;shutil.copytree(payload/'dist',Path(cwd)/'dist')
                if 'push' in args and fail[0]:raise a.Blocked('Simulated connection failure')
                return subprocess.CompletedProcess(args,0,a.APP.encode(),b'')
            with patch.object(a,'run',side_effect=fake),patch.object(agent,'status'):
                with self.assertRaises(a.Blocked):agent.once()
                self.assertTrue((agent.state/'pending.json').exists())
                fail[0]=False;agent.once();agent.once()
            self.assertEqual((agent.sandbox/'userbot/pending.js').read_text(),'Unpublished Sandbox work');self.assertFalse((agent.checkout/'userbot').exists())
            self.assertNotEqual(a.head(agent.checkout),a.head(agent.sandbox))
            for root in (agent.sandbox,agent.checkout):self.assertEqual((root/'app/view.ts').read_text(),'new');self.assertTrue(a.clean(root))
            self.assertEqual(a.regular_tree(agent.checkout/'dist'),m['assets']);self.assertEqual(calls.count(['npm','run','validate:miniapp']),1)
            self.assertEqual(len([c for c in calls if 'push' in c]),2)
            self.assertTrue((agent.state/'completed.json').exists());self.assertFalse((agent.state/'pending.json').exists())
    def test_source_baseline_mismatch_never_changes_either_worktree(self):
        with tempfile.TemporaryDirectory() as tmp:
            agent,payload,sha,m=TermuxDeployTest().fixture(tmp);before=[a.head(agent.sandbox),a.head(agent.checkout)]
            m.update(isolatedValidation=True,preservedSandboxCommit=before[0]);m['sources']['app/view.ts']['before']='0'*64
            with self.assertRaises(a.Blocked):agent.isolated_release(payload,sha,m)
            self.assertEqual([a.head(agent.sandbox),a.head(agent.checkout)],before)
            self.assertFalse((agent.state/'isolated-preparation.json').exists())

class GithubFailureDiagnosticsTest(unittest.TestCase):
    def test_endpoint_and_http_status_are_reported_without_response_body(self):
        args=['gh','api',f'repos/{a.BACKEND_REPO}']
        failure=subprocess.CompletedProcess(args,1,b'source or customer bytes',b'gh: HTTP 403. Authorization bearer SECRET_VALUE customer@example.test')
        with patch.object(a.subprocess,'run',return_value=failure),self.assertRaises(a.Blocked) as error:a.run(args)
        self.assertIn(a.BACKEND_REPO,str(error.exception));self.assertIn('HTTP 403',str(error.exception))
        for value in ['SECRET_VALUE','customer@example.test','source or customer bytes']:self.assertNotIn(value,str(error.exception))

class PrivateBlobTransportTest(unittest.TestCase):
    def test_transient_blob_upload_retries_same_content_and_permission_failure_is_redacted(self):
        good=subprocess.CompletedProcess([],0,json.dumps({'sha':'a'*40}).encode(),b'')
        transient=subprocess.CompletedProcess([],1,b'',b'HTTP 502 transient upstream')
        with patch.object(a.subprocess,'run',side_effect=[transient,good]) as calls,patch.object(a.time,'sleep'):
            self.assertEqual(a.export_blob(a.BACKEND_REPO,b'candidate'),'a'*40)
            self.assertEqual(calls.call_args_list[0].kwargs['input'],calls.call_args_list[1].kwargs['input'])
        denied=subprocess.CompletedProcess([],1,b'private data',b'HTTP 403 bearer SECRET_VALUE')
        with patch.object(a.subprocess,'run',return_value=denied) as calls,patch.object(a.time,'sleep'),self.assertRaises(a.Blocked) as error:a.export_blob(a.BACKEND_REPO,b'candidate')
        self.assertEqual(calls.call_count,1);self.assertIn('HTTP 403',str(error.exception));self.assertNotIn('SECRET_VALUE',str(error.exception));self.assertNotIn('private data',str(error.exception))

class RetainedValidationDiagnosticsTest(unittest.TestCase):
    def test_original_failure_survives_later_retained_worktree_reports(self):
        with tempfile.TemporaryDirectory() as tmp:
            agent,_,sha,_=TermuxDeployTest().fixture(tmp)
            entries=[{'appId':a.APP,'state':'validating','release':sha},{'appId':a.APP,'state':'blocked','reason':'Command failed: npm run. Regression: test-current.mjs.'},{'appId':a.APP,'state':'blocked','reason':'Previous isolated validation retained for inspection'}]
            (agent.state/'service.log').write_text('unstructured output is ignored\n'+'\n'.join(json.dumps(e) for e in entries))
            self.assertEqual(agent.retained_validation_failure(sha),'Command failed: npm run. Regression: test-current.mjs.')
            self.assertIn('unavailable',agent.retained_validation_failure('a'*40))

class ValidationStageDiagnosticsTest(unittest.TestCase):
    def test_only_static_gate_labels_are_reported_not_child_output(self):
        with tempfile.TemporaryDirectory() as tmp:
            root=Path(tmp);(root/'scripts').mkdir();(root/'scripts/validate-miniapp.mjs').write_text("run('node',['first.mjs'],'First Check');\nrun('node',['second.mjs'],'Second Check');\n")
            args=['npm','run','validate:miniapp'];failure=subprocess.CompletedProcess(args,1,b'PASS: First Check\n',b'PRIVATE CUSTOMER VALUE\nError: Second Check failed\nSECRET_VALUE')
            with patch.object(a.subprocess,'run',return_value=failure),self.assertRaises(a.Blocked) as error:a.run(args,root)
            self.assertIn('Validation check: Second Check.',str(error.exception));self.assertNotIn('SECRET_VALUE',str(error.exception));self.assertNotIn('PRIVATE CUSTOMER VALUE',str(error.exception))

class MediaValidationDependencyTest(unittest.TestCase):
    def test_reuses_nested_worker_dependencies_without_installing(self):
        with tempfile.TemporaryDirectory() as tmp:
            agent=a.Agent(Path(tmp));agent.checkout.mkdir();root=Path(tmp)/'validation';root.mkdir()
            package=agent.checkout/'cloudflare/prime-media/node_modules/aws4fetch';package.mkdir(parents=True);(package/'package.json').write_text('{}')
            media=root/'cloudflare/prime-media';media.mkdir(parents=True);(media/'package.json').write_text('{}')
            with patch.object(a,'run') as run:agent.validation_dependencies(root)
            run.assert_not_called();self.assertTrue((media/'node_modules').is_symlink());self.assertTrue((media/'node_modules/aws4fetch/package.json').is_file())
    def test_installs_only_locked_nested_dependencies_with_scripts_disabled(self):
        with tempfile.TemporaryDirectory() as tmp:
            agent=a.Agent(Path(tmp));agent.checkout.mkdir();root=Path(tmp)/'validation';media=root/'cloudflare/prime-media';media.mkdir(parents=True)
            for name in ('package.json','package-lock.json'):(media/name).write_text('{}')
            with patch.object(a,'run') as run:agent.validation_dependencies(root)
            run.assert_called_once_with(['npm','ci','--ignore-scripts','--no-audit','--no-fund'],media)

class IndependentCloneReleaseTest(unittest.TestCase):
    def test_independent_clones_keep_their_history_and_promote_only_validated_sources(self):
        with tempfile.TemporaryDirectory() as tmp:
            agent,payload,sha,m=TermuxDeployTest().fixture(tmp);original=a.run
            original(['git','worktree','remove',str(agent.checkout)],agent.sandbox)
            original(['git','clone',str(agent.sandbox),str(agent.checkout)])
            for key,value in [('user.name','Fixture'),('user.email','fixture@example.test')]:original(['git','config',key,value],agent.checkout)
            self.assertNotEqual(a.common(agent.sandbox),a.common(agent.checkout))
            m.update(isolatedValidation=True,preservedSandboxCommit=a.head(agent.sandbox))
            base=m['baseCommit']
            def fake(args,cwd=None,check=True):
                if args==['npm','run','validate:miniapp']:
                    import shutil;shutil.copytree(payload/'dist',Path(cwd)/'dist')
                    return subprocess.CompletedProcess(args,0,b'',b'')
                return original(args,cwd,check)
            with patch.object(a,'run',side_effect=fake),patch.object(agent,'ensure_app'),patch.object(agent,'status'),patch.object(agent,'pending_deploy') as deploy:
                agent.isolated_release(payload,sha,m)
            deploy.assert_called_once()
            for root in (agent.sandbox,agent.checkout):
                self.assertEqual((root/'app/view.ts').read_text(),'new');self.assertTrue(a.clean(root))
                self.assertEqual(original(['git','merge-base','--is-ancestor',base,'HEAD'],root,check=False).returncode,0)
            self.assertEqual(a.regular_tree(agent.checkout/'dist'),m['assets'])
    def test_paused_release_checks_app_access_without_downloading_or_applying_payload(self):
        with tempfile.TemporaryDirectory() as tmp:
            agent,payload,sha,m=TermuxDeployTest().fixture(tmp)
            request={'version':1,'repository':a.BACKEND_REPO,'commit':sha,'paused':True}
            response=subprocess.CompletedProcess([],0,json.dumps({'value':json.dumps(request)}).encode(),b'')
            before=[a.head(agent.sandbox),a.head(agent.checkout)]
            with patch.object(a,'run',return_value=response) as run,patch.object(agent,'ensure_app') as check,patch.object(agent,'status') as status,patch.object(agent,'isolated_release') as deploy:
                self.assertTrue(agent.private_release())
            run.assert_called_once();check.assert_called_once();deploy.assert_not_called();self.assertEqual(status.call_args.args[0],'release_paused')
            self.assertEqual([a.head(agent.sandbox),a.head(agent.checkout)],before)
