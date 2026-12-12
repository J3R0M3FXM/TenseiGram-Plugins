package org.telegram.ui.Components;

import java.net.URI;
import java.util.Locale;
import java.util.TimeZone;
import java.text.SimpleDateFormat;

/** URL allowlists shared by the chromeless X tab and its download action. */
public final class XWebPolicy {
    private XWebPolicy() {}
    public static boolean isXPage(String url) {
        try { URI uri=new URI(url);String host=uri.getHost();return validHttps(uri)&&host!=null&&(host.equals("x.com")||host.endsWith(".x.com")||host.equals("twitter.com")||host.endsWith(".twitter.com")); }
        catch(Exception error){return false;}
    }
    public static boolean hasAuthor(String value){return value!=null&&value.matches("[A-Za-z0-9_]{1,50}");}
    public static String fileName(String username,long date,String extension,String suffix,TimeZone zone) {
        String handle=username==null?"x_media":username.replaceAll("[^A-Za-z0-9_]","");
        if(handle.isEmpty())handle="x_media";if(handle.length()>50)handle=handle.substring(0,50);
        String ext=extension==null?"jpg":extension.toLowerCase(Locale.ROOT);
        if(!ext.matches("mp4|jpg|jpeg|png|webp|gif|avif"))ext="jpg";
        SimpleDateFormat format=new SimpleDateFormat("yyyy-MM-dd_HH-mm-ss",Locale.US);format.setTimeZone(zone);
        String unique=suffix==null?"":suffix.replaceAll("[^A-Za-z0-9]","");
        return handle+"_"+format.format(new java.util.Date(date))+(unique.isEmpty()?"":"_"+unique)+"."+ext;
    }
    private static boolean validHttps(URI uri){return "https".equalsIgnoreCase(uri.getScheme())&&uri.getUserInfo()==null&&(uri.getPort()==-1||uri.getPort()==443);}
    public static boolean isMedia(String url) {
        try { URI uri=new URI(url);if(!validHttps(uri))return false;String host=uri.getHost(),path=uri.getPath();
            return path!=null&&(("pbs.twimg.com".equals(host)&&path.startsWith("/media/"))||("video.twimg.com".equals(host)&&path.toLowerCase(Locale.ROOT).endsWith(".mp4")));
        } catch(Exception error){return false;}
    }
}
