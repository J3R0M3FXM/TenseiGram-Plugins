package org.telegram.messenger;

import android.widget.Toast;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_stories;
import org.telegram.ui.LaunchActivity;
import org.telegram.ui.XServiceActivity;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.Components.XPostDraftStore;
import org.telegram.ui.Stories.recorder.StoryEntry;
import java.io.*;
import java.util.*;

/** Prepares local media for the user's X composer. Never publishes to X. */
public final class TenseiXCrossPost {
    private static XPostDraftStore store;
    private static final HashSet<String> preparing=new HashSet<>(),openWhenReady=new HashSet<>();
    public static synchronized XPostDraftStore store(){if(store==null)store=new XPostDraftStore(new File(ApplicationLoader.getFilesDirFixed(),"cache/x-crossposts"));return store;}
    private static boolean owns(XPostDraftStore.Draft d){return UserConfig.getInstance(d.account).getClientUserId()==d.owner;}
    public static String prepareLocal(int account, File file, boolean video, String caption, boolean open) {
        TL_stories.TL_storyItem item = new TL_stories.TL_storyItem();
        item.id = 1 + Utilities.random.nextInt(Integer.MAX_VALUE - 1);
        item.dialogId = Long.MIN_VALUE;
        item.caption = caption;
        item.attachPath = file.getAbsolutePath();
        StoryEntry entry = new StoryEntry(account); entry.caption = caption; entry.isVideo = video;
        String mime = video ? "video/mp4" : "image/jpeg";
        try (FileInputStream in = new FileInputStream(file)) {
            byte[] header = new byte[12]; int n = in.read(header);
            if (!video && n >= 8 && header[0] == (byte)137 && header[1] == 80 && header[2] == 78 && header[3] == 71) mime = "image/png";
            else if (!video && n >= 12 && header[0] == 82 && header[1] == 73 && header[2] == 70 && header[3] == 70 && header[8] == 87 && header[9] == 69 && header[10] == 66 && header[11] == 80) mime = "image/webp";
        } catch (IOException e) { FileLog.e(e); }
        return prepareWithMime(account, item, entry, open, mime);
    }
    public static String prepare(int account,TL_stories.StoryItem story,StoryEntry entry,boolean open){
        return prepareWithMime(account,story,entry,open,(entry.isVideo||story.media!=null&&story.media.document!=null)?"video/mp4":"image/jpeg");
    }
    private static String prepareWithMime(int account,TL_stories.StoryItem story,StoryEntry entry,boolean open,String mime){
        long owner=UserConfig.getInstance(account).getClientUserId();if(owner==0)return null;
        try{
            String caption=story.caption!=null?story.caption:entry.caption==null?"":entry.caption.toString();
            XPostDraftStore.Draft d=store().create(account,owner,story.dialogId==0?owner:story.dialogId,story.id,caption,mime);
            if("closed".equals(d.state))return d.id;
            if(story.dialogId==Long.MIN_VALUE)store().source(d,story.attachPath);
            if(open)openWhenReady.add(d.id);
            if("ready".equals(d.state)){ready(d);return d.id;}
            if("closed".equals(d.state)||!preparing.add(d.id))return d.id;
            begin(d,story);return d.id;
        }catch(Exception error){FileLog.e(error);notice("Could not prepare the X draft. Check draft storage in the X tab.");return null;}
    }
    public static void openWhenReady(String id,int account){if(id==null)return;openWhenReady.add(id);XPostDraftStore.Draft d=store().get(id,account,UserConfig.getInstance(account).getClientUserId());if(d!=null&&"ready".equals(d.state))ready(d);}
    public static void retry(XPostDraftStore.Draft d){if(d==null||!owns(d)||!preparing.add(d.id))return;if(d.peer==Long.MIN_VALUE){try{File source=new File(d.source);File allowed=new File(ApplicationLoader.getFilesDirFixed(),"composer");if(source.getCanonicalPath().startsWith(allowed.getCanonicalPath()+File.separator)&&copyIfPresent(d,source))return;}catch(Exception e){FileLog.e(e);}failed(d);return;}resolve(d);}
    private static void begin(XPostDraftStore.Draft d,TL_stories.StoryItem story){
        if(!owns(d)){preparing.remove(d.id);return;}
        if(story.attachPath!=null&&copyIfPresent(d,new File(story.attachPath)))return;
        if(story.media==null||(story.media.photo==null&&story.media.document==null)){resolve(d);return;}
        FileLoader loader=FileLoader.getInstance(d.account);
        if(story.media.document!=null){
            TLRPC.Document document=story.media.document;
            if(copyIfPresent(d,loader.getPathToAttach(document))||copyIfPresent(d,loader.getPathToAttach(document,true)))return;
            waitForFile(d,story,FileLoader.getAttachFileName(document),()->loader.loadFile(document,story,FileLoader.PRIORITY_NORMAL,1));
        }else{
            TLRPC.PhotoSize size=FileLoader.getClosestPhotoSizeWithSize(story.media.photo.sizes,Integer.MAX_VALUE);
            if(size==null){failed(d);return;}
            if(copyIfPresent(d,loader.getPathToAttach(size))||copyIfPresent(d,loader.getPathToAttach(size,true)))return;
            waitForFile(d,story,FileLoader.getAttachFileName(size),()->loader.loadFile(ImageLocation.getForPhoto(size,story.media.photo),story,"jpg",FileLoader.PRIORITY_NORMAL,1));
        }
    }
    private static boolean copyIfPresent(XPostDraftStore.Draft d,File source){
        if(source==null||!source.isFile())return false;
        try{
            // Open now: a story/scheduler cleanup may unlink the upload path before the copy runs.
            FileInputStream input=new FileInputStream(source);
            Utilities.globalQueue.postRunnable(()->{try{store().copy(d,input);AndroidUtilities.runOnUIThread(()->ready(d));}catch(Exception e){FileLog.e(e);AndroidUtilities.runOnUIThread(()->failed(d));}});return true;
        }catch(Exception e){return false;}
    }
    private static void resolve(XPostDraftStore.Draft d){
        if(!owns(d)){preparing.remove(d.id);return;}
        TL_stories.TL_stories_getStoriesByID request=new TL_stories.TL_stories_getStoriesByID();request.peer=MessagesController.getInstance(d.account).getInputPeer(d.peer);request.id.add(d.storyId);
        if(request.peer==null){failed(d);return;}
        ConnectionsManager.getInstance(d.account).sendRequest(request,(response,error)->AndroidUtilities.runOnUIThread(()->{
            if(!owns(d)){preparing.remove(d.id);return;}
            if(error==null&&response instanceof TL_stories.TL_stories_stories)for(TL_stories.StoryItem s:((TL_stories.TL_stories_stories)response).stories)if(s.id==d.storyId&&s.media!=null&&(s.media.photo!=null||s.media.document!=null)){s.dialogId=d.peer;begin(d,s);return;}
            failed(d);
        }));
    }
    private static void waitForFile(XPostDraftStore.Draft d,TL_stories.StoryItem story,String name,Runnable download){
        NotificationCenter center=NotificationCenter.getInstance(d.account);
        final class Observer implements NotificationCenter.NotificationCenterDelegate {
            boolean finished;
            void finish(){if(finished)return;finished=true;center.removeObserver(this,NotificationCenter.fileLoaded);center.removeObserver(this,NotificationCenter.fileLoadFailed);}
            @Override public void didReceivedNotification(int id,int account,Object... args){if(finished||args.length==0||!name.equals(args[0]))return;finish();
                if(id==NotificationCenter.fileLoaded&&owns(d)&&args.length>1&&args[1] instanceof File&&copyIfPresent(d,(File)args[1]))return;failed(d);}
        }
        Observer observer=new Observer();center.addObserver(observer,NotificationCenter.fileLoaded);center.addObserver(observer,NotificationCenter.fileLoadFailed);
        AndroidUtilities.runOnUIThread(()->{if(!observer.finished){observer.finish();failed(d);}},120000);
        download.run();
    }
    private static void ready(XPostDraftStore.Draft d){
        preparing.remove(d.id);if(!owns(d))return;
        XPostDraftStore.Draft current=store().get(d.id,d.account,d.owner);if(current==null||!"ready".equals(current.state))return;
        notice("X draft ready. Review it in X and tap Post.");
        if(openWhenReady.remove(d.id))AndroidUtilities.runOnUIThread(()->{
            if(!ApplicationLoader.mainInterfacePaused&&UserConfig.selectedAccount==d.account&&owns(d)){
                BaseFragment fragment=LaunchActivity.getLastFragment();if(fragment!=null&&!(fragment instanceof XServiceActivity))fragment.presentFragment(new XServiceActivity(d.id));
            }
        },600);
    }
    private static void failed(XPostDraftStore.Draft d){preparing.remove(d.id);openWhenReady.remove(d.id);if(!owns(d))return;try{store().fail(d,"Media could not be prepared. Tap Retry in the X tab.");}catch(Exception e){FileLog.e(e);}notice("X draft needs attention. Open the X tab to retry.");}
    private static void notice(String text){Toast.makeText(ApplicationLoader.applicationContext,text,Toast.LENGTH_LONG).show();}
    private TenseiXCrossPost(){}
}
