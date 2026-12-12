package org.telegram.ui;

import android.app.Activity;
import android.os.Bundle;
import android.webkit.*;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CopyOnWriteArrayList;
import org.json.*;

public class PrimeCheckActivity extends Activity {
    public WebView web;
    public PrimeAppAssets assets;
    public final CopyOnWriteArrayList<String> states=new CopyOnWriteArrayList<>();
    public static final String ORIGIN="https://onegram-ui.invalid";
    public static final String RAW_DATA="start_param=shop&user=%7B%22id%22%3A123%7D&hash=offline-test-only";
    public static final String URL=ORIGIN+"/#tgWebAppData="+android.net.Uri.encode(RAW_DATA)+"&tgWebAppPlatform=android&tgWebAppVersion=9.0";
    private static WebResourceResponse response(String mime,String body){return new WebResourceResponse(mime,"UTF-8",new ByteArrayInputStream(body.getBytes(StandardCharsets.UTF_8)));}
    private final String worker="self.addEventListener('install',e=>e.waitUntil(self.skipWaiting()));self.addEventListener('activate',e=>e.waitUntil(self.clients.claim()));self.addEventListener('fetch',e=>{let u=new URL(e.request.url);if(e.request.mode==='navigate'||u.pathname.startsWith('/assets/'))e.respondWith(new Response('STALE_HOSTED_UI',{headers:{'Content-Type':'text/html'}}));});";
    private WebResourceResponse fixture(android.net.Uri uri){
        if("/test-worker.js".equals(uri.getPath()))return response("application/javascript",worker);
        if("/seed".equals(uri.getPath()))return response("text/html","<script>navigator.serviceWorker.register('/test-worker.js',{scope:'/'}).then(()=>navigator.serviceWorker.ready).then(()=>{if(navigator.serviceWorker.controller)window.seedReady=true;else navigator.serviceWorker.addEventListener('controllerchange',()=>window.seedReady=true)});</script>");
        if("telegram.org".equals(uri.getHost()))return response("application/javascript",sdk());
        return null;
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state);web=new WebView(this);setContentView(web);
        web.getSettings().setJavaScriptEnabled(true);web.getSettings().setDomStorageEnabled(true);
        assets=new PrimeAppAssets(getAssets());assets.bindTelegramUrl(URL);
        web.addJavascriptInterface(new Object(){@JavascriptInterface public void postEvent(String type,String data){if(type.equals("onegram_ui_state"))states.add(data);}},"TestHost");
        ServiceWorkerController.getInstance().setServiceWorkerClient(new ServiceWorkerClient(){@Override public WebResourceResponse shouldInterceptRequest(WebResourceRequest r){if (!"https".equals(r.getUrl().getScheme())) return null;WebResourceResponse f=fixture(r.getUrl());return f!=null?f:response("text/plain","Network disabled in test");}});
        web.setWebViewClient(new WebViewClient(){@Override public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest r){
            if (!"https".equals(r.getUrl().getScheme())) return null;WebResourceResponse f=fixture(r.getUrl());if(f!=null)return f;
            WebResourceResponse local=assets.intercept(r.getUrl(),r.isForMainFrame(),r.getMethod());
            return local!=null?local:response("application/json","{}");
        }});
    }
    public void seedWorker(){web.loadUrl(ORIGIN+"/seed");}
    public void bundled(){web.loadDataWithBaseURL(URL,assets.readIndex(),"text/html","UTF-8",URL);}
    private String sdk(){return """
        const initData=new URLSearchParams(location.hash.slice(1)).get('tgWebAppData')||'';
        window.Telegram={WebView:{postEvent:(type,a,data)=>TestHost.postEvent(type,JSON.stringify(data))},WebApp:{initData,initDataUnsafe:{start_param:'shop',user:{id:123}},platform:'android',version:'9.0',colorScheme:'light',themeParams:{},ready(){},expand(){},onEvent(){},offEvent(){},isVersionAtLeast(){return true},Serverless:{call(name,input,cb){let result=[];if(name==='getTelegramSession')result={authenticated:true,isAdmin:true,tgUserId:'123',tgName:'Offline Test'};else if(name==='getCatalog'||name==='manageProducts')result=Array.from({length:60},(_,i)=>({id:'test-'+i,name:'Offline Item '+i,price:100,stock:10,category:'Test',variants:[]}));else if(name==='health')result={acceptingOrders:true};else if(name==='getPublicOrderQueue')result={ordersInQueue:0,ordersInProcessing:0};else if(name==='manageDeviceSecurity')result={available:true,authenticated:true,isAdmin:true};setTimeout(()=>cb(null,result),0)}}}};
        """;}
}
