import {createServer} from 'node:http'
import {DatabaseSync} from 'node:sqlite'
import {randomBytes,createHmac,timingSafeEqual,verify,createPublicKey} from 'node:crypto'
import {mkdirSync,readFileSync} from 'node:fs'
import {pipeline} from 'node:stream/promises'
import {connect} from 'node:net'
import {join} from 'node:path'
const {BOT_ID,BOT_NAME="PrimeNetworkPHbot",OWNER_KEY,OWNER_ID,DATA_DIR='private',PORT=8080}=process.env
if(!/^\d+$/.test(BOT_ID||"")||!/^\w{5,32}$/.test(BOT_NAME||'')||!/^\d+$/.test(OWNER_ID||'')||!(OWNER_KEY?.length>=32))throw Error('Configure bot and owner credentials')
mkdirSync(DATA_DIR,{recursive:true,mode:0o700})
const db=new DatabaseSync(join(DATA_DIR,'direct.db'))
db.exec('CREATE TABLE IF NOT EXISTS shares(id TEXT PRIMARY KEY,data TEXT); CREATE TABLE IF NOT EXISTS events(id TEXT,uid TEXT,time INTEGER,action TEXT,file TEXT); CREATE TABLE IF NOT EXISTS attempts(id TEXT,uid TEXT,time INTEGER)')
const key=()=>randomBytes(24).toString('base64url')
const mac=(k,v)=>createHmac('sha256',k).update(v).digest()
const same=(a,b)=>a.length===b.length&&timingSafeEqual(a,b)
const check=(ok,status=403)=>{if(!ok)throw Object.assign(Error(),{status})}
const save=s=>db.prepare('INSERT OR REPLACE INTO shares VALUES(?,?)').run(s.id,JSON.stringify(s))
const get=id=>JSON.parse(db.prepare('SELECT data FROM shares WHERE id=?').get(id)?.data||'null')
const active=s=>s&&!s.revoked&&(!s.until||Date.now()<s.until)

const audit=(s,uid,action,file='')=>db.prepare('INSERT INTO events VALUES(?,?,?,?,?)').run(s.id,uid,Date.now(),action,file)
const sessions=new Map(),streams=new Map()
function revoke(s){
 s.revoked=true;save(s)
 for(const res of streams.get(s.id)||[])res.destroy()

}
function sweep(){
 for(const {data} of db.prepare('SELECT data FROM shares').all()){
  const s=JSON.parse(data)
  if(!s.revoked&&(!active(s)||(!s.ready&&Date.now()-s.created>86400000)))revoke(s)
 }
 for(const [k,v] of sessions)if(v.end<Date.now())sessions.delete(k)
 db.prepare('DELETE FROM attempts WHERE time<?').run(Date.now()-900000)
}
sweep();setInterval(sweep,10000).unref()
const telegramKey=createPublicKey({format:'der',type:'spki',key:Buffer.from('302a300506032b6570032100'+'e7bf03a2fa4602af4580703d88dda5bb59f32ed8b02a56c187fe7d34caed242d','hex')})
function telegram(raw,id){
 const p=new URLSearchParams(raw),signature=p.get('signature')||''
 check(new Set(p.keys()).size===p.size)
 p.delete('hash');p.delete('signature');p.sort()
 const data=BOT_ID+':WebAppData\n'+[...p].map(([k,v])=>k+'='+v).join('\n')
 check(verify(null,Buffer.from(data),telegramKey,Buffer.from(signature,'base64url')))
 check(p.get('start_param')===id&&Math.abs(Date.now()/1000-Number(p.get('auth_date')))<300)
 const uid=String(JSON.parse(p.get('user'))?.id)
 check(/^\d+$/.test(uid));return uid
}
async function body(req){
 let b='';req.setEncoding('utf8')
 for await(const c of req){b+=c;check(b.length<2000000,413)}
 return JSON.parse(b)
}
const html=readFileSync(new URL('viewer.html',import.meta.url))
createServer(async(req,res)=>{
 res.setHeader('Cache-Control','private, no-store')
 res.setHeader('Referrer-Policy','no-referrer')
 res.setHeader('X-Content-Type-Options','nosniff')
 res.setHeader('Content-Type','application/json')
 const send=x=>res.end(JSON.stringify(x))
 try{
  const [,op,id='',idx='']=req.url.split('?')[0].split('/')
  if(!op){res.setHeader('Content-Type','text/html; charset=utf-8');return res.end(html)}
  if(op==='owner'){
   check(same(Buffer.from(req.headers.authorization||''),Buffer.from('Bearer '+OWNER_KEY)))
   check(req.headers['x-owner']===OWNER_ID)
   if(req.method==='GET'&&!id)return send(db.prepare('SELECT data FROM shares ORDER BY rowid DESC').all().map(({data})=>{
    const s=JSON.parse(data);return {id:s.id,name:s.files[0].name,count:s.files.length,live:!!(active(s)&&s.ready),url:s.url}
   }))
   if(req.method==='POST'&&id==='direct'){
    const {files,pin,users,until,download}=await body(req)
    check(Array.isArray(files)&&files.length&&files.length<=10000&&files.every(f=>Number.isSafeInteger(f.message)&&f.message>0&&/^-?[0-9]{1,20}$/.test(f.document)&&typeof f.name==='string'&&f.name.length<=1024&&Number.isSafeInteger(f.size)&&f.size>0),400)
    check(Array.isArray(users)&&users.every(x=>/^\d{1,16}$/.test(x))&&(!pin||/^\d{6,12}$/.test(pin))&&Number.isSafeInteger(until)&&(!until||until>Date.now()),400)
    const token=key()
    save({id:token,ready:true,files,users,until,created:Date.now(),download:download===true,pin:pin?mac(OWNER_KEY,token+':'+pin).toString('hex'):null,url:'https://t.me/'+BOT_NAME+'/coldstorage?startapp='+token})
    return send({url:get(token).url})
   }
   const s=get(id);check(s)
   if(req.method==='DELETE'){revoke(s);return send({ok:true})}
   if(req.method==='GET')return send(db.prepare('SELECT uid,time,action,file FROM events WHERE id=? ORDER BY rowid DESC LIMIT 100').all(id))
   check(false,405)
  }
  const s=get(id);check(active(s)&&s.ready)
  if(op==='open'&&req.method==='POST'){
   const {init,pin}=await body(req),uid=telegram(init,id)
   check(!s.users.length||s.users.includes(uid))
   if(s.pin){
    if(!pin)return send({pin:true})
    check(db.prepare('SELECT count(*) n FROM attempts WHERE id=? AND uid=? AND time>?').get(id,uid,Date.now()-900000).n<5,429)
    if(!same(mac(OWNER_KEY,id+':'+pin),Buffer.from(s.pin,'hex'))){
     db.prepare('INSERT INTO attempts VALUES(?,?,?)').run(id,uid,Date.now());check(false)
    }
   }
   const token=key();sessions.set(token,{id,uid,end:Date.now()+6*3600000})
   res.setHeader('Set-Cookie','share_'+id+'='+token+'; HttpOnly; Secure; SameSite=None; Partitioned; Path=/; Max-Age=21600')
   audit(s,uid,'open')
   return send({files:s.files.map(f=>f.name),download:s.download,until:s.until})
  }
  const session=sessions.get((req.headers.cookie||'').split(/; */).find(x=>x.startsWith('share_'+id+'='))?.split('=')[1])
  check(session?.id===id&&session.end>Date.now())
  const i=Number(idx),f=s.files[i]
  check(req.method==='GET'&&Number.isInteger(i)&&f&&(op==='stream'||op==='download'&&s.download))
  const type=['video/mp4','video/webm','audio/mpeg','audio/mp4','audio/ogg','image/jpeg','image/png','image/webp'].includes(f.mime)?f.mime:'application/octet-stream'
  check(op==='download'||type!=='application/octet-stream',415)
  let start=0,end=f.size-1
  const range=req.headers.range
  if(range){
   const m=/^bytes=(\d+)-(\d*)$/.exec(range);check(m,416)
   start=Number(m[1]);if(m[2])end=Math.min(end,Number(m[2]));check(start<=end,416)
   res.setHeader('Content-Range','bytes '+start+'-'+end+'/'+f.size)
  }
  audit(s,session.uid,op,f.name)
  res.setHeader('Accept-Ranges','bytes')
  res.setHeader('Content-Type',type)
  res.setHeader('Content-Disposition',op==='download'?'attachment; filename*=UTF-8\'\''+encodeURIComponent(f.name.split('/').pop()):'inline')
  res.setHeader('Content-Length',end-start+1);res.statusCode=range?206:200
  if(!streams.has(id))streams.set(id,new Set())
  const set=streams.get(id);set.add(res)
  const socket=connect(join(DATA_DIR,'stream.sock'))
  socket.setTimeout(60000,()=>socket.destroy(Error()))
  res.once('close',()=>socket.destroy())
  socket.write(JSON.stringify({message:f.message,document:f.document,size:f.size,start,end})+'\n')
  async function* source(){
   let header=Buffer.alloc(0),left=end-start+1
   for await(let data of socket){
    if(header.length<3){
     const n=3-header.length
     header=Buffer.concat([header,data.subarray(0,n)])
     data=data.subarray(n)
     if(header.length<3)continue
     check(header.toString()==='OK\n',502)
    }
    if(!active(s)||session.end<=Date.now()||data.length>left)throw Error()
    left-=data.length
    if(data.length)yield data
    if(!left)return
   }
   if(left)throw Error()
  }
  try{await pipeline(source(),res)}finally{socket.destroy();set.delete(res);if(!set.size)streams.delete(id)}
 }catch(e){if(res.headersSent)return res.destroy();res.statusCode=e.status||400;send({error:true})}
}).listen(Number(PORT),'127.0.0.1')
