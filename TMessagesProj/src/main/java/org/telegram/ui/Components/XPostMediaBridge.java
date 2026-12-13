package org.telegram.ui.Components;

import android.webkit.WebResourceResponse;
import java.io.*;
import java.net.URI;
import java.util.*;

/** Serves exactly one user-selected local draft file to its nonce-bound X composer URL. */
public final class XPostMediaBridge {
    private XPostMediaBridge(){}
    private static WebResourceResponse missing(){return new WebResourceResponse("text/plain","UTF-8",404,"Not Found",Collections.singletonMap("Cache-Control","no-store"),new ByteArrayInputStream(new byte[0]));}
    public static WebResourceResponse respond(String url,String method,String expected,File media,String mime,boolean owner){
        try{
            URI u=new URI(url);if(!"x.com".equals(u.getHost())||u.getPath()==null||!u.getPath().startsWith("/__onegram_x_draft/"))return null;
            if(!owner||!"https".equals(u.getScheme())||u.getUserInfo()!=null||!"GET".equals(method)||!url.equals(expected)||media==null||!media.isFile()||!("image/jpeg".equals(mime)||"image/png".equals(mime)||"image/webp".equals(mime)||"video/mp4".equals(mime)))return missing();
            HashMap<String,String> headers=new HashMap<>();headers.put("Cache-Control","no-store");headers.put("X-Content-Type-Options","nosniff");headers.put("Content-Length",Long.toString(media.length()));
            return new WebResourceResponse(mime,null,200,"OK",headers,new FileInputStream(media));
        }catch(Exception error){return missing();}
    }
}
