(() => {
  'use strict';
  if(window.top!==window||!/^(?:[a-z0-9-]+\.)*(?:x|twitter)\.com$/i.test(location.hostname)||window.__onegramXMedia)return;
  window.__onegramXMedia=true;
  const posters=new Map(),tweets=new Map(),buttons=new WeakMap();let timer=0;
  const urlOf=value=>{try{return new URL(value,location.href);}catch{return null;}};
  const mediaAllowed=value=>{const u=urlOf(value);return !!u&&u.protocol==='https:'&&!u.username&&!u.password&&(u.port===''||u.port==='443')&&((u.hostname==='pbs.twimg.com'&&u.pathname.startsWith('/media/'))||(u.hostname==='video.twimg.com'&&/\.mp4$/i.test(u.pathname)));};
  const key=value=>{const u=urlOf(value);return u?u.hostname+u.pathname.replace(/\.(?:jpe?g|png|webp)$/i,''):'';};
  const original=value=>{const u=urlOf(value);if(!u||!mediaAllowed(u.href))return '';if(u.hostname==='pbs.twimg.com')u.searchParams.set('name','orig');return u.href;};
  const schedule=()=>{if(!timer)timer=setTimeout(()=>{timer=0;decorate();},100);};
  function collect(data){
    const seen=new WeakSet();let visited=0;
    function walk(value,tweet,handle,depth){
      if(!value||typeof value!=='object'||depth>40||visited++>20000||seen.has(value))return;seen.add(value);
      if(typeof value.rest_id==='string'&&/^\d+$/.test(value.rest_id)&&(value.legacy?.extended_entities||value.__typename==='Tweet'))tweet=value.rest_id;
      handle=value.core?.user_results?.result?.legacy?.screen_name||value.core?.user_results?.result?.core?.screen_name||handle;
      if(value.media_url_https||value.video_info){
        let source='',kind='photo';
        if(value.video_info){kind='video';const variants=(value.video_info.variants||[]).filter(v=>v.content_type==='video/mp4'&&mediaAllowed(v.url));variants.sort((a,b)=>(b.bitrate||0)-(a.bitrate||0));source=variants[0]?.url||'';}
        else source=original(value.media_url_https);
        if(source){let entry={url:source,kind,poster:value.media_url_https||'',tweet:tweet||'',handle:handle||''};
          if(tweet){const list=tweets.get(tweet)||[];const existing=list.find(m=>m.url===source);if(existing){Object.assign(existing,entry);entry=existing;}else list.push(entry);tweets.set(tweet,list);}
          if(entry.poster)posters.set(key(entry.poster),entry);}
      }
      for(const value2 of Object.values(value))if(value2&&typeof value2==='object')walk(value2,tweet,handle,depth+1);
    }
    walk(data,'','',0);
    while(posters.size>600)posters.delete(posters.keys().next().value);
    while(tweets.size>400)tweets.delete(tweets.keys().next().value);
    schedule();
  }
  const isApi=value=>{const u=urlOf(value);return !!u&&/^(?:[a-z0-9-]+\.)*(?:x|twitter)\.com$/i.test(u.hostname)&&(u.pathname.includes('/i/api/')||(/^api\./.test(u.hostname)&&/^\/(?:graphql|1\.1|2)\//.test(u.pathname)));};
  if(window.fetch){const fetch=window.fetch;window.fetch=function(...args){return fetch.apply(this,args).then(response=>{if(isApi(response.url||args[0]?.url||args[0])){try{response.clone().json().then(collect).catch(()=>{});}catch{}}return response;});};}
  if(window.XMLHttpRequest){const send=XMLHttpRequest.prototype.send;XMLHttpRequest.prototype.send=function(...args){this.addEventListener('load',()=>{if(!isApi(this.responseURL))return;try{if(this.responseType==='json')collect(this.response);else if(!this.responseType||this.responseType==='text')collect(JSON.parse(this.responseText));}catch{}},{once:true});return send.apply(this,args);};}
  function videoSource(video){
    const direct=video.currentSrc||video.src;if(mediaAllowed(direct))return direct;
    const mapped=posters.get(key(video.poster));if(mapped?.kind==='video')return mapped.url;
    const article=video.closest('article');if(!article)return '';
    const link=article.querySelector('a[href*="/status/"]');const id=link?.href?.match(/\/status\/(\d+)/)?.[1];
    const videos=(tweets.get(id)||[]).filter(m=>m.kind==='video');
    if(videos.length===1)return videos[0].url;
    const index=[...article.querySelectorAll('video')].indexOf(video);return videos[index]?.url||'';
  }
  function username(media){
    const entry=posters.get(key(media.tagName==='VIDEO'?media.poster:(media.currentSrc||media.src)));
    if(entry?.handle)return entry.handle;
    const article=media.closest('article');
    const link=article?.querySelector('a[href*="/status/"]');
    let handle=(link?.href||location.href).match(/\/([^/]+)\/status\/\d+/)?.[1];
    if(handle&&handle!=='i')return handle;
    for(const anchor of article?.querySelectorAll('[data-testid="User-Name"] a[href]')||[]){
      const candidate=urlOf(anchor.href)?.pathname.match(/^\/([A-Za-z0-9_]{1,50})$/)?.[1];if(candidate)return candidate;
    }
    return '';
  }
  function identity(media){
    const entry=posters.get(key(media.tagName==='VIDEO'?media.poster:(media.currentSrc||media.src)));
    const article=media.closest('article');
    const link=article?.querySelector('a[href*="/status/"]');
    const id=entry?.tweet||(link?.href||location.href).match(/\/status\/(\d+)/)?.[1]||'';
    const list=tweets.get(id)||[];
    if(entry&&list.includes(entry))return {id,index:list.indexOf(entry),count:list.length};
    const siblings=[...(article||document).querySelectorAll('video, img[src*="pbs.twimg.com/media/"]')];
    return {id,index:Math.max(0,siblings.indexOf(media)),count:Math.max(1,siblings.length)};
  }
  function feedLayout(){
    const auth=/^\/(?:i\/flow|login|logout|account\/access|i\/oauth2)(?:\/|$)/.test(location.pathname);
    const ready=!auth&&!!document.querySelector('[data-testid="primaryColumn"] article');
    document.documentElement.toggleAttribute('data-onegram-feed',ready);
    if(!document.getElementById('onegram-feed-style')){
      const style=document.createElement('style');style.id='onegram-feed-style';
      style.textContent=`html[data-onegram-feed] header[role="banner"],html[data-onegram-feed] [data-testid="sidebarColumn"],html[data-onegram-feed] [data-testid="BottomBar"],html[data-onegram-feed] nav[aria-label="Primary"],html[data-onegram-feed] [data-testid="AppTabBar"]{display:none!important}
html[data-onegram-feed] main[role="main"]{width:100%!important;align-items:stretch!important}
html[data-onegram-feed] [data-testid="primaryColumn"]{width:100%!important;max-width:100%!important;min-height:100%!important;border:0!important;padding-bottom:0!important}`;
      document.head.appendChild(style);
    }
  }
  function decorate(){
    if(!document.body)return;
    feedLayout();
    for(const media of document.querySelectorAll('article video, main video, article img[src*="pbs.twimg.com/media/"], main img[src*="pbs.twimg.com/media/"]')){
      const video=media.tagName==='VIDEO';const source=video?videoSource(media):original(media.currentSrc||media.src);let button=buttons.get(media);
      if(!button||!button.isConnected){
        const host=media.parentElement;if(!host)continue;
        if(getComputedStyle(host).position==='static')host.style.position='relative';
        button=document.createElement('button');button.type='button';button.className='onegram-x-download';button.textContent='↓';
        button.setAttribute('aria-label',video?'Download video':'Download photo');
        button.style.cssText='position:absolute;top:8px;right:8px;z-index:1000;min-width:40px;min-height:40px;padding:4px 10px;background:rgba(15,23,42,.92);color:#fff;border:1px solid #2aabee;border-radius:10px;font:700 24px/1 sans-serif;cursor:pointer';
        button.addEventListener('click',event=>{event.preventDefault();event.stopPropagation();const target=button.dataset.downloadUrl;if(!mediaAllowed(target))return;location.href='onegram-x-download://media?url='+encodeURIComponent(target)+'&username='+encodeURIComponent(button.dataset.username||'')+'&postId='+encodeURIComponent(button.dataset.postId||'')+'&mediaIndex='+button.dataset.mediaIndex+'&mediaCount='+button.dataset.mediaCount;});
        host.appendChild(button);buttons.set(media,button);
      }
      const post=identity(media);button.dataset.postId=post.id;button.dataset.mediaIndex=post.index;button.dataset.mediaCount=post.count;
      button.dataset.downloadUrl=source;button.dataset.username=username(media);button.disabled=!source||!button.dataset.username||!post.id;button.style.opacity=button.disabled?'.5':'1';button.title=button.disabled?'Media or author is still loading; live streams may not provide an MP4':'Download media';
    }
  }
  for(const method of ['pushState','replaceState']){const original=history[method];history[method]=function(...args){const result=original.apply(this,args);schedule();return result;};}
  window.addEventListener('popstate',schedule);
  function watch(){if(!document.body)return;new MutationObserver(schedule).observe(document.body,{childList:true,subtree:true,attributes:true,attributeFilter:['src','poster']});schedule();}
  if(document.body)watch();else document.addEventListener('DOMContentLoaded',watch,{once:true});
})();
