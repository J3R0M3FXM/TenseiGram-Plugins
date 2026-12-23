import assert from 'node:assert/strict';
import { createRequire } from 'node:module';
import { pathToFileURL } from 'node:url';
import { JSDOM } from 'jsdom';
import { build } from 'rolldown';

const require = createRequire(import.meta.url);
const dom = new JSDOM('<div id="root"></div>', { url: 'https://local.example/admin' });
for (const key of ['window', 'document', 'navigator', 'HTMLElement', 'Event', 'localStorage'])
  Object.defineProperty(globalThis, key, { value: dom.window[key], configurable: true });
globalThis.IS_REACT_ACT_ENVIRONMENT = true;
window.confirm = () => true;
const calls = [];
const status = 'sent';
globalThis.__broadcastCall = async (name, input) => {
  calls.push({ name, input });
  if (input.action === 'list') return { broadcasts: [] };
  const saved = JSON.parse(localStorage.getItem('prime_secretary_broadcast_v1:111'));
  assert.equal(saved.operationKey, input.operationKey, 'Attempt persisted before delivery');
  return { status, target: '-100123', messageId: 42 };
};
const bundle = await build({
  input: 'app/components/admin/onegram-broadcast.tsx', platform: 'node', write: false, tsconfig: false,
  resolve: { alias: { '@': process.cwd() } }, transform: { jsx: { runtime: 'automatic' } },
  onLog(level, log, handler) { if (log.code !== 'MODULE_LEVEL_DIRECTIVE') handler(level, log); },
  plugins: [{ name: 'fixtures', resolveId(id) {
    if (id === 'react' || id.startsWith('react/')) return { id: pathToFileURL(require.resolve(id)).href, external: true };
    if (id.endsWith('/lib/telegram-serverless-client')) return '\0client';
    if (id.endsWith('/lib/asset-library')) return '\0assets';
  }, load(id) {
    if (id === '\0client') return `export const getTelegramServerlessSession=async()=>({authenticated:true,isAdmin:true,tgUserId:'111'});export const callServerless=(...args)=>globalThis.__broadcastCall(...args);export const uploadStaffImage=async()=>'tgmedia:fixture123';export const resolveTelegramMedia=async v=>v;`;
    if (id === '\0assets') return 'export const uploadLibraryAsset=(...args)=>globalThis.__uploadVideo(...args);export const assetAccessUrl=(...args)=>globalThis.__videoGrant(...args);';
  } }], output: { format: 'esm' },
});
const Panel = (await import('data:text/javascript;base64,' + Buffer.from(bundle.output[0].code).toString('base64'))).default;
const { createElement, act } = await import('react');
const { createRoot } = await import('react-dom/client');
const root = createRoot(document.getElementById('root'));
let listener;
window.__ONEGRAM_EMBEDDED_UI__ = true;
window.Telegram = {WebView:{
  onEvent(event, callback) {assert.equal(event, "onegram_broadcast_draft"); listener=callback;},
  offEvent() {listener=null;},
  postEvent(event) {assert.equal(event, "onegram_composer_ready");}
}};
dom.window.HTMLDialogElement.prototype.showModal=function(){this.open=true;};
await act(async () => root.render(createElement(Panel)));
const button = text => [...document.querySelectorAll('button')].find(el => el.textContent === text);
async function click(text) { await act(async () => button(text).click()); }
async function fill(el, value) {
  await act(async () => {
    Object.getOwnPropertyDescriptor(Object.getPrototypeOf(el), 'value').set.call(el, value);
    el.dispatchEvent(new Event('input', { bubbles: true }));
  });
}

await act(async()=>listener({target:"123",message:"private"}));
assert.equal(document.querySelector("dialog"),null);
await act(async()=>listener("onegram_broadcast_draft",{target:"-100123",message:"Group notice"}));
assert.equal(document.querySelector("textarea").value,"Group notice");
assert.equal(document.querySelector("fieldset input").value,"-100123");
assert.equal(calls.filter(c=>c.input.action==="send").length,0);
await click("Add Inline Button");
await click("Add Inline Button");
const rows=()=>Array.from(document.querySelectorAll("details select"),s=>s.value);
assert.deepEqual(rows(),["1","1","2"]);
await click("Remove Button");
await click("Add Inline Button");
assert.deepEqual(rows(),["1","2","1"]);
for(const [i,input] of [...document.querySelectorAll('details input')].entries())
  await fill(input,input.type==="url"?"https://example.org/shop":"Visit "+i);
await click("Send Broadcast");
const sends=calls.filter(c=>c.input.action==="send");
assert.equal(sends.length,1);
assert.equal(sends[0].input.message,"Group notice");
assert.equal(sends[0].input.target,"-100123");
assert.deepEqual(sends[0].input.buttons.map(b=>b.row),[1,2,1]);
const posted = new Map();
const done = [];
window.Telegram.WebView.postEvent = (event,value,data)=>done.push({event,data});
let failOnce = true;
globalThis.__broadcastCall = async (name, input) => {
  assert.equal(name, "sendSecretaryBroadcast");
  if (input.action==="status") return {status:posted.has(input.operationKey)?"sent":"not_found"};
  assert.equal(input.action,"composer");
  if(input.target==="-24" && failOnce){failOnce=false;throw Error("Bot cannot post");}
  assert(!posted.has(input.operationKey));
  posted.set(input.operationKey,input);
  return {status:"sent"};
};
const batch={
  id:"c".repeat(32),nonce:"12345678-1234-1234-1234-123456789012",owner:"111",
  message:"Test",mediaType:"none",
  targets:["123","-24","-100123"].map(id=>({id,name:"Target "+id})),
  buttons:[1,1,2].map((row,i)=>({text:"Shop "+i,url:"https://t.me/shop?start="+i,row}))
};
await act(async()=>listener("onegram_broadcast_draft",batch));
assert.equal(posted.size,0);
await click("Send via PRIME bot");
assert.equal(posted.size,2);
assert(!button("Finish and continue in Composer"));
await click("Check and retry unsent posts");
assert.deepEqual([...posted.values()].map(p=>p.target),["123","-100123","-24"]);
assert.deepEqual([...posted.values()][0].buttons.map(b=>b.row),[1,1,2]);
await click("Finish and continue in Composer");
assert.deepEqual(done,[{event:"onegram_composer_done",data:{nonce:batch.nonce,sent:true}}]);
console.log("PASS: explicit Composer send, private chat, group, channel, two-column keyboard, partial retry and completion");
await act(async()=>root.unmount());
assert.equal(listener,null);
console.log("PASS: OneGram chat handoff, explicit send and inline button placement");
