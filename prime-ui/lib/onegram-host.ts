/** Reports visual readiness through Telegram's existing origin-checked message bridge. */
export function startOneGramHost() {
  if (!(window as any).__ONEGRAM_EMBEDDED_UI__) return;
  document.documentElement.dataset.onegramUi='7313';
  const start=new URLSearchParams(window.Telegram?.WebApp?.initData||'').get('start_param');
  document.documentElement.dataset.onegramNativeDock=start==='admin'?'true':'false';
  let previous='',pending=false;
  const report=()=>{
    pending=false;
    if(!document.getElementById('mobile-portrait-viewport'))return;
    const state={build:7313,splash:!!document.querySelector('[data-prime-splash]')};
    const encoded=JSON.stringify(state);
    const webView=(window as any).Telegram?.WebView;
    if(encoded!==previous&&webView?.postEvent){webView.postEvent('onegram_ui_state',false,state);previous=encoded;}
  };
  const schedule=()=>{if(!pending){pending=true;requestAnimationFrame(report);}};
  new MutationObserver(schedule).observe(document.body,{subtree:true,childList:true});
  schedule();
}
