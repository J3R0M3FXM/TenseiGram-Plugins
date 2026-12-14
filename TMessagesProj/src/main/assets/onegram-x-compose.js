(() => {
  'use strict';
  if(window.top!==window||!/^(?:www\.)?(?:x|twitter)\.com$/i.test(location.hostname))return;
  const active=()=>window.__onegramXComposeDraft;
  const editor=()=>document.querySelector('[data-testid="tweetTextarea_0"][contenteditable="true"], [data-testid="tweetTextarea_0"] [contenteditable="true"], textarea[data-testid="tweetTextarea_0"]');
  function scope(){const e=editor();return e?.closest('[role="dialog"]')||e?.closest('form')||document;}
  function preview(){return !!scope().querySelector('[data-testid="attachments"] img,[data-testid="attachments"] video,[data-testid="attachments"] [data-testid="videoPlayer"],[aria-label="Remove media"],[aria-label="Remove photo"],[aria-label="Remove video"]');}
  const text=e=>(e?.value??e?.innerText??e?.textContent??'').trim();
  function postButton(node){const button=node?.closest?.('[data-testid="tweetButton"],[data-testid="tweetButtonInline"]');if(button)return button;const b=node?.closest?.('button,[role="button"]');return b&&/^(?:Post|Post all|Reply)$/.test((b.innerText||b.textContent||'').trim())&&b.closest('[role="dialog"],form,[data-testid="toolBar"]')?b:null;}
  function ready(){const s=active();return !s||preview()&&(s.captionPrepared||!s.config.caption||text(editor()).length>0);}
  if(!window.__onegramXPostGuard){window.__onegramXPostGuard=true;
    document.addEventListener('click',event=>{if(active()&&postButton(event.target)&&!ready()){event.preventDefault();event.stopImmediatePropagation();active().status='waiting-media';}},true);
    document.addEventListener('keydown',event=>{if(active()&&event.key==='Enter'&&(event.ctrlKey||event.metaKey)&&!ready()){event.preventDefault();event.stopImmediatePropagation();active().status='waiting-media';}},true);
    document.addEventListener('submit',event=>{if(active()&&editor()&&!ready()){event.preventDefault();event.stopImmediatePropagation();}},true);
  }
  window.OneGramXCompose=config=>{
    if(!config?.id)return;
    if(active()?.id===config.id){active().ensure();return;}
    active()?.observer?.disconnect();
    const state=window.__onegramXComposeDraft={id:config.id,config,status:'waiting-composer',captionPrepared:!config.caption,chunks:[],bytes:0,total:0,attached:false,conflict:false};
    state.ensure=()=>{
      if(active()!==state||/^\/(?:i\/flow|login|account\/access)(?:\/|$)/.test(location.pathname))return;
      const e=editor();if(!e)return;
      if(!state.captionPrepared){const existing=text(e);if(existing&&existing!==(config.caption||'').trim()){state.status='existing-draft';state.conflict=true;return;}
        if(!existing&&config.caption){e.focus();try{if('value' in e){const setter=Object.getOwnPropertyDescriptor(HTMLTextAreaElement.prototype,'value')?.set;setter?.call(e,config.caption);e.dispatchEvent(new Event('input',{bubbles:true}));}else document.execCommand('insertText',false,config.caption);}catch(ignore){} }
        state.captionPrepared=text(e)===(config.caption||'').trim();
      }
      if(preview()){state.status='media-preview';return;}
      if(state.manualPicker){state.status='waiting-preview';return;}
      if(!state.file){if(state.status!=='receiving')state.status='waiting-media';return;}
      const input=scope().querySelector('input[type="file"][data-testid="fileInput"],input[type="file"][accept*="image"],input[type="file"][accept*="video"]');
      if(!input||state.attached)return;
      // A user-selected existing attachment belongs to the website, and is not overwritten.
      if(input.files?.length){state.status='waiting-preview';return;}
      try{const transfer=new DataTransfer();transfer.items.add(state.file);input.files=transfer.files;state.attached=true;state.status='waiting-preview';input.dispatchEvent(new Event('change',{bubbles:true}));}catch(error){state.status='use-photo-button';}
    };
    if(document.body){state.observer=new MutationObserver(state.ensure);state.observer.observe(document.body,{childList:true,subtree:true});state.ensure();}
  };
  // Bytes come from the current account's local file via the native WebView, never X fetch/service-worker routes.
  window.OneGramXComposeBegin=(id,total)=>{const s=active();if(!s||s.id!==id||s.conflict||total<=0||total>32*1024*1024||preview())return false;s.chunks=[];s.bytes=0;s.total=total;s.status='receiving';return true;};
  window.OneGramXComposeChunk=(id,base64)=>{const s=active();if(!s||s.id!==id||s.status!=='receiving')return false;try{const data=atob(base64);if(s.bytes+data.length>s.total)return false;const bytes=new Uint8Array(data.length);for(let i=0;i<data.length;i++)bytes[i]=data.charCodeAt(i);s.chunks.push(bytes);s.bytes+=bytes.length;return true;}catch(error){s.status='use-photo-button';return false;}};
  window.OneGramXComposeCommit=id=>{const s=active();if(!s||s.id!==id||s.bytes!==s.total)return false;s.file=new File(s.chunks,s.config.name,{type:s.config.mime});s.chunks=[];s.status='waiting-media';s.ensure();return true;};
  window.OneGramXNativePicker=()=>{const s=active();if(s){s.manualPicker=true;s.file=null;s.chunks=[];s.status='waiting-preview';}};
  window.OneGramXComposeStatus=()=>{const s=active();if(!s)return null;s.ensure();return {id:s.id,status:preview()?'media-preview':s.status,captionPrepared:s.captionPrepared,preview:preview(),received:s.bytes};};
})();
