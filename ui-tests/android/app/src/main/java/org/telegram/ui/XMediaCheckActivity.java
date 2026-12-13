package org.telegram.ui;

import android.app.Activity;
import android.os.Bundle;
import android.webkit.*;
import java.io.*;
import org.json.JSONObject;

/** Offline X DOM/network fixtures. Never connects to X or uses a real session. */
public class XMediaCheckActivity extends Activity {
    public WebView web;
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);web=new WebView(this);web.getSettings().setJavaScriptEnabled(true);setContentView(web);
        final String fixture="{\"data\":{\"tweet\":{\"rest_id\":\"12345\",\"core\":{\"user_results\":{\"result\":{\"legacy\":{\"screen_name\":\"test_author\"}}}},\"legacy\":{\"extended_entities\":{\"media\":[{\"type\":\"photo\",\"media_url_https\":\"https://pbs.twimg.com/media/photo1.jpg\"},{\"type\":\"video\",\"media_url_https\":\"https://pbs.twimg.com/ext_tw_video_thumb/vid1.jpg\",\"video_info\":{\"variants\":[{\"content_type\":\"application/x-mpegURL\",\"url\":\"https://video.twimg.com/stream.m3u8\"},{\"content_type\":\"video/mp4\",\"bitrate\":100,\"url\":\"https://video.twimg.com/low.mp4\"},{\"content_type\":\"video/mp4\",\"bitrate\":2000,\"url\":\"https://video.twimg.com/high.mp4\"}]}}]}}}}}";
        String stub="<script>window.fetch=()=>Promise.resolve({url:'https://x.com/i/api/graphql/Feed',clone(){return {json:()=>Promise.resolve("+fixture+")}}});</script>";
        String html="<!doctype html><html><body>"+stub+"<header role='banner'>X navigation</header><nav data-testid='BottomBar'>X tabs</nav><main role='main'><div data-testid='primaryColumn'><article><a href='https://x.com/test_author/status/12345'>Post</a><div><img id='photo' src='https://pbs.twimg.com/media/photo1?format=jpg&name=small'></div><div><video id='video' poster='https://pbs.twimg.com/ext_tw_video_thumb/vid1.jpg'></video></div><img id='avatar' src='https://pbs.twimg.com/profile_images/avatar.jpg'></article><div><img id='unknown' src='https://pbs.twimg.com/media/unknown?format=jpg'></div></div></main></body></html>";
        web.setWebViewClient(new WebViewClient(){
            @Override public WebResourceResponse shouldInterceptRequest(WebView view,WebResourceRequest request){return new WebResourceResponse("image/png",null,new ByteArrayInputStream(new byte[0]));}
            @Override public void onPageFinished(WebView view,String url){
                try(InputStream input=getAssets().open("onegram-x-media.js");ByteArrayOutputStream output=new ByteArrayOutputStream()){
                    byte[] buffer=new byte[8192];int count;while((count=input.read(buffer))!=-1)output.write(buffer,0,count);
                    web.evaluateJavascript(output.toString("UTF-8")+";fetch('https://x.com/i/api/graphql/Feed').then(()=>window.fixtureResponseIntact=true);",null);
                }catch(Exception error){throw new RuntimeException(error);}
            }
        });
        web.loadDataWithBaseURL("https://x.com/home",html,"text/html","UTF-8","https://x.com/home");
    }
    @Override public void onDestroy(){web.destroy();super.onDestroy();}
}
