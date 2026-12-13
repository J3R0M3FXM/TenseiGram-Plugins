package org.telegram.ui.Components;

import java.net.URI;
import java.util.Locale;

/** URL allowlists shared by the chromeless X tab and its download action. */
public final class XWebPolicy {
    private XWebPolicy() {}
    public static boolean isXPage(String url) {
        try { URI uri=new URI(url);String host=uri.getHost();return validHttps(uri)&&host!=null&&(host.equals("x.com")||host.endsWith(".x.com")||host.equals("twitter.com")||host.endsWith(".twitter.com")); }
        catch(Exception error){return false;}
    }
    public static String composeUrl(String caption) {
        try{String encoded=java.net.URLEncoder.encode(caption==null?"":caption,"UTF-8");return encoded.length()>6000?"https://x.com/compose/post":"https://x.com/intent/tweet?text="+encoded;}
        catch(java.io.UnsupportedEncodingException impossible){throw new AssertionError(impossible);}
    }
    public static boolean isComposePage(String url){
        if(!isXPage(url))return false;
        try{String p=new URI(url).getPath();return "/intent/tweet".equals(p)||"/intent/post".equals(p)||p.startsWith("/compose/");}catch(Exception error){return false;}
    }
    public static boolean hasAuthor(String value){return value!=null&&value.matches("[A-Za-z0-9_]{1,50}");}
    public static boolean hasPostId(String value){return value!=null&&value.matches("[0-9]{1,25}");}
    public static String fileName(String username,String postId,int mediaIndex,int mediaCount,String extension) {
        if(!hasAuthor(username)||!hasPostId(postId)||mediaCount<1||mediaCount>100||mediaIndex<0||mediaIndex>=mediaCount)throw new IllegalArgumentException("Missing X post identity");
        String ext=extension==null?"jpg":extension.toLowerCase(Locale.ROOT);
        if(!ext.matches("mp4|jpg|jpeg|png|webp|gif|avif"))ext="jpg";
        return username+"_"+postId+(mediaCount>1?"_"+(mediaIndex+1):"")+"."+ext;
    }
    private static boolean validHttps(URI uri){return "https".equalsIgnoreCase(uri.getScheme())&&uri.getUserInfo()==null&&(uri.getPort()==-1||uri.getPort()==443);}
    public static boolean isMedia(String url) {
        try { URI uri=new URI(url);if(!validHttps(uri))return false;String host=uri.getHost(),path=uri.getPath();
            return path!=null&&(("pbs.twimg.com".equals(host)&&path.startsWith("/media/"))||("video.twimg.com".equals(host)&&path.toLowerCase(Locale.ROOT).endsWith(".mp4")));
        } catch(Exception error){return false;}
    }
}
