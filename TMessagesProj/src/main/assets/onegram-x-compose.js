(() => {
  'use strict';
  if(window.top!==window||!/^(?:www\.)?(?:x|twitter)\.com$/i.test(location.hostname))return;
  window.OneGramXCompose = config => {
    if(!config||!config.id||!config.mediaUrl)return;
    if(window.__onegramXComposeDraft?.id===config.id)return;
    window.__onegramXComposeDraft?.observer?.disconnect();
    const state=window.__onegramXComposeDraft={id:config.id,attached:false,busy:false,failed:false};
    let observer;
    async function attach(){
      if(window.__onegramXComposeDraft!==state||state.attached||state.busy||state.failed)return;
      if(/^\/(?:i\/flow|login|account\/access)(?:\/|$)/.test(location.pathname))return;
      const editor=document.querySelector('[data-testid="tweetTextarea_0"][contenteditable="true"], [data-testid="tweetTextarea_0"] [contenteditable="true"]');
      const input=document.querySelector('input[type="file"][data-testid="fileInput"], input[type="file"][accept*="image"], input[type="file"][accept*="video"]');
      if(!editor||!input)return;
      // Preserve a different draft or attachments the user has already chosen.
      const text=(editor.innerText||editor.textContent||'').trim();
      if(text&&text!==(config.caption||'').trim())return;
      if(input.files?.length||document.querySelector('[data-testid="attachments"] img, [data-testid="attachments"] video')){state.attached=true;observer?.disconnect();return;}
      state.busy=true;
      try{
        const response=await fetch(config.mediaUrl,{cache:'no-store'});if(!response.ok)throw new Error('Media unavailable');
        const blob=await response.blob();if(!blob.size)throw new Error('Empty media');
        // Stop if the user changed composer content while the local file was loading.
        if(window.__onegramXComposeDraft!==state)return;
        const current=(editor.innerText||editor.textContent||'').trim();
        if((current&&current!==(config.caption||'').trim())||!input.isConnected||input.files?.length||document.querySelector('[data-testid="attachments"] img, [data-testid="attachments"] video')){state.busy=false;return;}
        const transfer=new DataTransfer();transfer.items.add(new File([blob],config.name,{type:config.mime}));
        input.files=transfer.files;state.attached=true;
        input.dispatchEvent(new Event('change',{bubbles:true}));observer?.disconnect();
      }catch(error){state.failed=true;}finally{state.busy=false;}
    }
    if(document.body){observer=state.observer=new MutationObserver(attach);observer.observe(document.body,{childList:true,subtree:true});attach();}
    // This helper only prepares a file input. The user presses X's Post button.
  };
})();
