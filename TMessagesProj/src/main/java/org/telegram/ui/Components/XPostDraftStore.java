package org.telegram.ui.Components;

import java.io.*;
import java.util.*;

/** Device-private, account-owned review drafts. No X credentials or publish requests. */
public final class XPostDraftStore {
    public static final int MAX_DRAFTS=16;
    public static final long MAX_FILE=128L*1024*1024, MAX_BYTES=512L*1024*1024;
    private final File root;
    public static final class Draft {
        public String id,caption,mime,state,error,source;
        public int account,storyId;
        public long owner,peer,created;
    }
    public XPostDraftStore(File root){this.root=root;root.mkdirs();}
    private File folder(String id){if(id==null||!id.matches("[a-f0-9]{32}"))throw new IllegalArgumentException("Invalid draft");return new File(root,id);}
    public File media(Draft d){return new File(folder(d.id),"video/mp4".equals(d.mime)?"media.mp4":"image/png".equals(d.mime)?"media.png":"image/webp".equals(d.mime)?"media.webp":"media.jpg");}
    private void write(Draft d)throws IOException {
        File dir=folder(d.id);if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Draft storage unavailable");
        Properties p=new Properties();p.setProperty("id",d.id);p.setProperty("caption",d.caption);p.setProperty("mime",d.mime);p.setProperty("state",d.state);p.setProperty("error",d.error==null?"":d.error);
        p.setProperty("source",d.source==null?"":d.source);
        p.setProperty("account",Integer.toString(d.account));p.setProperty("owner",Long.toString(d.owner));p.setProperty("peer",Long.toString(d.peer));p.setProperty("story",Integer.toString(d.storyId));p.setProperty("created",Long.toString(d.created));
        File tmp=new File(dir,"draft.tmp");try(FileOutputStream out=new FileOutputStream(tmp)){p.store(out,"X review draft");out.getFD().sync();}
        if(!tmp.renameTo(new File(dir,"draft")))throw new IOException("Cannot save X draft");
    }
    private Draft read(String id)throws IOException {
        Properties p=new Properties();try(FileInputStream in=new FileInputStream(new File(folder(id),"draft"))){p.load(in);}
        Draft d=new Draft();d.id=id;d.caption=p.getProperty("caption","");d.mime=p.getProperty("mime","");d.source=p.getProperty("source","");d.state=p.getProperty("state","");d.error=p.getProperty("error","");
        d.account=Integer.parseInt(p.getProperty("account"));d.owner=Long.parseLong(p.getProperty("owner"));d.peer=Long.parseLong(p.getProperty("peer"));d.storyId=Integer.parseInt(p.getProperty("story"));d.created=Long.parseLong(p.getProperty("created"));return d;
    }
    public synchronized Draft get(String id,int account,long owner){try{Draft d=read(id);return d.account==account&&d.owner==owner?d:null;}catch(Exception e){return null;}}
    private ArrayList<Draft> all(){ArrayList<Draft> result=new ArrayList<>();File[] dirs=root.listFiles();if(dirs!=null)for(File dir:dirs)try{if(dir.isDirectory())result.add(read(dir.getName()));}catch(Exception ignored){}return result;}
    public synchronized ArrayList<Draft> list(int account,long owner){ArrayList<Draft> result=new ArrayList<>();for(Draft d:all())if(d.account==account&&d.owner==owner&&!"closed".equals(d.state))result.add(d);result.sort((a,b)->Long.compare(b.created,a.created));return result;}
    public synchronized Draft create(int account,long owner,long peer,int storyId,String caption,String mime)throws IOException {
        if(owner==0||storyId<=0||!("image/jpeg".equals(mime)||"image/png".equals(mime)||"image/webp".equals(mime)||"video/mp4".equals(mime)))throw new IOException("Invalid X draft identity");
        ArrayList<Draft> items=all();int active=0;
        for(Draft d:items){if(d.account==account&&d.owner==owner&&d.peer==peer&&d.storyId==storyId)return d;if(!"closed".equals(d.state))active++;}
        if(active>=MAX_DRAFTS)throw new IOException("X draft queue is full. Remove a draft in the X tab first.");
        if(caption!=null&&caption.length()>32768)throw new IOException("Caption is too long for an X draft");
        Draft d=new Draft();d.id=UUID.randomUUID().toString().replace("-","");d.account=account;d.owner=owner;d.peer=peer;d.storyId=storyId;d.caption=caption==null?"":caption;d.mime=mime;d.state="preparing";d.created=System.currentTimeMillis();write(d);return d;
    }
    private static long bytes(File p){if(p.isFile())return p.length();long n=0;File[] files=p.listFiles();if(files!=null)for(File f:files)n+=bytes(f);return n;}
    public void copy(Draft d,InputStream input)throws IOException {
        File tmp=new File(folder(d.id),"media.tmp");long copied=0,budget=MAX_BYTES-bytes(root)+(tmp.isFile()?tmp.length():0);
        try(InputStream in=input;FileOutputStream out=new FileOutputStream(tmp)){
            byte[] buffer=new byte[65536];int n;while((n=in.read(buffer))!=-1){copied+=n;if(copied>MAX_FILE||copied>budget)throw new IOException("X draft media storage limit reached");out.write(buffer,0,n);}out.getFD().sync();
        }catch(IOException e){tmp.delete();throw e;}
        if(copied==0){tmp.delete();throw new IOException("X draft media is empty");}
        synchronized(this){Draft latest=read(d.id);if("closed".equals(latest.state)){tmp.delete();return;}if(!tmp.renameTo(media(latest)))throw new IOException("Cannot save X draft media");latest.state="ready";latest.error="";write(latest);}
    }
    public synchronized void source(Draft d,String path)throws IOException {Draft latest=read(d.id);if("closed".equals(latest.state))return;latest.source=path;write(latest);}
    public synchronized void fail(Draft d,String message)throws IOException {Draft latest=read(d.id);if("closed".equals(latest.state))return;latest.state="error";latest.error=message;write(latest);}
    public synchronized void close(String id,int account,long owner)throws IOException {Draft d=get(id,account,owner);if(d==null)return;d.state="closed";write(d);media(d).delete();}
}
