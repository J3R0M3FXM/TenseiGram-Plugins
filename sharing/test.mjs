import {spawn} from 'node:child_process'
import {createHmac} from 'node:crypto'
import {mkdtempSync,rmSync} from 'node:fs'
import {tmpdir} from 'node:os'
import {once} from 'node:events'
import assert from 'node:assert/strict'
import {setTimeout as wait} from 'node:timers/promises'
const dir=mkdtempSync(tmpdir()+'/onegram-'),secret='x'.repeat(40)
const child=spawn(process.execPath,['server.mjs'],{cwd:new URL('.',import.meta.url),env:{BOT_NAME:'sample_bot',BOT_TOKEN:'test',OWNER_ID:'123',OWNER_KEY:secret,DATA_DIR:dir,PORT:'18271'},stdio:'inherit'})
const api=(p,method='GET',body,headers={})=>fetch('http://127.0.0.1:18271/'+p,{method,body,headers})
const owner=(p,m,b)=>api('owner'+p,m,b,{'X-Owner':'123',Authorization:'Bearer '+secret})
const sign=(k,s)=>createHmac('sha256',k).update(s).digest()
function auth(id,uid,pin,invalid=false){
 const p=new URLSearchParams({auth_date:String(Math.floor(Date.now()/1000)),start_param:id,user:JSON.stringify({id:uid})})
 p.set('hash',invalid?'00':sign(sign('WebAppData','test'),[...p].map(([k,v])=>k+'='+v).join('\n')).toString('hex'))
 return api('open/'+id,'POST',JSON.stringify({init:p.toString(),pin}))
}
try{
 for(let i=0;i<50;i++){try{await api('');break}catch{await wait(50)}}
 assert.equal((await api('owner')).status,403)
 for(const download of [false,true]){
 const spec={files:[{name:'a/b.mp4',size:6,mime:'video/mp4'},{name:'c.mp4',size:6,mime:'video/mp4'}],users:['42'],pin:'123456',until:download?Date.now()+1200:0,download}
 const {id}=await (await owner('','POST',JSON.stringify(spec))).json()
 assert.ok(id)
 assert.equal((await auth(id,42,spec.pin)).status,403)
 for(let i=0;i<2;i++)assert.ok((await owner('/'+id+'/'+i,'PUT','abcdef')).ok)
 assert.ok((await owner('/'+id,'POST')).ok)
 assert.equal((await auth(id,41,spec.pin)).status,403)
 assert.equal((await auth(id,42,spec.pin,true)).status,403)
 assert.equal((await auth(id,42,'000000')).status,403)
 const r=await auth(id,42,spec.pin),cookie=r.headers.get('set-cookie').split(';')[0]
 assert.equal((await r.json()).files.length,2)
 const stream=()=>api('stream/'+id+'/1','GET',undefined,{cookie,Range:'bytes=2-4'})
 assert.equal(await (await stream()).text(),'cde')
 assert.equal((await api('download/'+id+'/0','GET',undefined,{cookie})).status,download?200:403)
 assert.equal((await (await owner('/'+id)).json())[0].uid,'42')
 if(download)await wait(1300);else assert.ok((await owner('/'+id,'DELETE')).ok)
 assert.equal((await stream()).status,403)
 }
 console.log('PASS: owner, draft, Telegram, PIN, restrictions, folder, range, downloads, history, revoke, expiry')
}finally{child.kill();await once(child,'exit');rmSync(dir,{recursive:true})}
