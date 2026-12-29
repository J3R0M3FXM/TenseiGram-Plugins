import {createServer} from 'node:net'
import {spawn} from 'node:child_process'
import {generateKeyPairSync,sign} from 'node:crypto'
import {readFileSync,writeFileSync,copyFileSync,mkdtempSync,rmSync} from 'node:fs'
import {tmpdir} from 'node:os'
import {once} from 'node:events'
import assert from 'node:assert/strict'
import {setTimeout as wait} from 'node:timers/promises'
const dir=mkdtempSync(tmpdir()+'/onegram-'),secret='x'.repeat(40)
const {publicKey,privateKey}=generateKeyPairSync('ed25519')
const fixture=readFileSync(new URL('server.mjs',import.meta.url),'utf8').replace('e7bf03a2fa4602af4580703d88dda5bb59f32ed8b02a56c187fe7d34caed242d',publicKey.export({type:'spki',format:'der'}).subarray(-32).toString('hex'))
writeFileSync(dir+'/server.mjs',fixture.replace("connect(join(DATA_DIR,'stream.sock'))","connect(18272,'127.0.0.1')"))
copyFileSync(new URL('viewer.html',import.meta.url),dir+'/viewer.html')
const socket=createServer(c=>c.once('data',data=>{
 const {start,end}=JSON.parse(data)
 c.end('OK\n'+'abcdef'.slice(start,end+1))
}))
socket.listen(18272,'127.0.0.1')
const child=spawn(process.execPath,['server.mjs'],{cwd:dir,env:{BOT_ID:'789',OWNER_ID:'123',OWNER_KEY:secret,DATA_DIR:dir,PORT:'18271'},stdio:'inherit'})
const api=(p,method='GET',body,headers={})=>fetch('http://127.0.0.1:18271/'+p,{method,body,headers})
const owner=(p,m,b)=>api('owner'+p,m,b,{'X-Owner':'123',Authorization:'Bearer '+secret})

function auth(id,uid,pin,invalid=false){
 const p=new URLSearchParams({auth_date:String(Math.floor(Date.now()/1000)),start_param:id,user:JSON.stringify({id:uid})})
 p.set('signature',invalid?'00':sign(null,Buffer.from('789:WebAppData\n'+[...p].map(([k,v])=>k+'='+v).join('\n')),privateKey).toString('base64url'))
 return api('open/'+id,'POST',JSON.stringify({init:p.toString(),pin}))
}
try{
 for(let i=0;i<50;i++){try{await api('');break}catch{await wait(50)}}
 assert.equal((await api('owner')).status,403)
 for(const download of [false,true]){
 const spec={files:[{name:'a/b.mp4',message:1,document:'11',size:6,mime:'video/mp4'},{name:'c.mp4',message:1,document:'11',size:6,mime:'video/mp4'}],users:['42'],pin:'123456',until:download?Date.now()+1200:0,download}
 const {url}=await (await owner('/direct','POST',JSON.stringify(spec))).json()
 const id=url.split('=')[1]
 assert.equal(url,'https://t.me/PrimeNetworkPHbot/coldstorage?startapp='+id)
 assert.equal((await owner('/'+id+'/0','PUT','abcdef')).status,405)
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
}finally{socket.close();child.kill();await once(child,'exit');rmSync(dir,{recursive:true})}
