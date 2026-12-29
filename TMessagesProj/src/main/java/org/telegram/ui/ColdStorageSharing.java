package org.telegram.ui;

import android.app.*;
import android.content.*;

import android.widget.*;
import org.json.*;
import org.telegram.messenger.*;
import org.telegram.tgnet.TLRPC;
import java.io.*;
import org.telegram.tgnet.TLObject;
import java.util.*;
import java.util.concurrent.*;


import org.telegram.ui.ColdStorageIndex.StorageItem;

final class ColdStorageSharing {
    private final Activity activity;
    private final int account;
    private final long owner;
    private final java.util.function.BooleanSupplier attached;
    private static final String BOT="PrimeNetworkPHbot";
    private boolean working;
    ColdStorageSharing(Activity activity,int account,long owner,java.util.function.BooleanSupplier attached) {
        this.activity=activity;this.account=account;this.owner=owner;this.attached=attached;
    }
    private void toast(String s){Toast.makeText(activity,s,Toast.LENGTH_LONG).show();}
    private LinearLayout box(){
        LinearLayout b=new LinearLayout(activity); b.setOrientation(LinearLayout.VERTICAL);
        int p=AndroidUtilities.dp(20);b.setPadding(p,0,p,0);return b;
    }
    private EditText field(LinearLayout b,String hint,boolean password){
        EditText e=new EditText(activity);e.setHint(hint);e.setSingleLine();
        if(password)e.setInputType(129);
        b.addView(e);return e;
    }
    private AlertDialog.Builder dialog(String title){return new AlertDialog.Builder(activity).setTitle(title).setNegativeButton("Close",null);}
    interface Task {Runnable run() throws Exception;}
    private void work(Task task){
        if(working)return;
        working=true;
        new Thread(()->{
            Runnable result;
            try{result=task.run();}catch(Exception e){result=()->{toast("Could not finish. Check the private channel before retrying. No invite was confirmed.");};}
            Runnable done=result;
            AndroidUtilities.runOnUIThread(()->{working=false;if(attached.getAsBoolean())done.run();});
        },"ColdStorageSharing").start();
    }
    void share(List<StorageItem> selected,List<StorageItem> all){
        ArrayList<StorageItem> files=new ArrayList<>();
        long bytes=0;
        for(StorageItem file:all){
            if(file.folder||file.trashed!=0)continue;
            for(StorageItem root:selected)if(root==file||root.contains(file)){
                if(file.remoteId<=0||file.size<=0){toast("Wait for all selected uploads to sync first.");return;}
                StorageItem copy=file.duplicate();copy.remoteId=file.remoteId;copy.remotePath=file.remotePath;
                copy.name=root.folder?file.fullPath().substring(root.path.isEmpty()?0:root.path.length()+1):file.name;
                files.add(copy);bytes+=file.size;break;
            }
        }
        if(files.isEmpty()){toast("No files to share");return;}
        String title=files.size()+" files · "+AndroidUtilities.formatFileSize(bytes);
        if(!working)configure(files,title);else toast("Collection in progress");
    }
    private void configure(ArrayList<StorageItem> files,String title){
        LinearLayout b=box();
        EditText name=field(b,"Collection name",false);
        EditText ids=field(b,"Telegram IDs, comma separated",false),pin=field(b,"Optional PIN (6–12 digits)",true);
        Spinner expiry=new Spinner(activity);
        expiry.setAdapter(new ArrayAdapter<>(activity,android.R.layout.simple_spinner_dropdown_item,new String[]{"1 hour","24 hours","7 days","Custom date and time","No expiry"}));b.addView(expiry);
        CheckBox download=new CheckBox(activity);download.setText("Allow download");b.addView(download);
        ScrollView form=new ScrollView(activity);form.addView(b);
        dialog(title).setMessage("Creates a private channel, posts selected media and adds @"+BOT+" as invite and removal admin. Blank IDs allow anyone with the link and any required PIN. Configure the bot first.")
          .setView(form).setPositiveButton("Create",(d,i)->{
            String collection=name.getText().toString().trim();
            if(collection.isEmpty()||collection.length()>100||ids.length()>1500){toast("Check collection name and recipient list");return;}
            String code=pin.getText().toString(),raw=ids.getText().toString().trim();
            if(!code.matches("([0-9]{6,12})?")||!raw.matches("([0-9]{1,16}( *, *[0-9]{1,16})*)?")){toast("Check IDs and PIN");return;}
            JSONArray users=new JSONArray();if(!raw.isEmpty())for(String id:raw.split(","))users.put(id.trim());
            int pos=expiry.getSelectedItemPosition();
            boolean allowDownload=download.isChecked();
            java.util.function.LongConsumer start=until->{
                if(until!=0&&until<=System.currentTimeMillis()){toast("Choose a future time");return;}
                toast("Creating link. Keep Cold Storage open.");
                work(()->publish(collection,files,users,code,until,allowDownload));
            };
            if(pos!=3){start.accept(pos==4?0:System.currentTimeMillis()+new long[]{1,24,168}[pos]*3600000L);return;}
            Calendar cal=Calendar.getInstance();
            new DatePickerDialog(activity,(v,y,m,day)->new TimePickerDialog(activity,(t,h,min)->{
                cal.set(y,m,day,h,min,0);start.accept(cal.getTimeInMillis());
            },cal.get(11),cal.get(12),true).show(),cal.get(1),cal.get(2),cal.get(5)).show();
          }).show();
    }
    private TLRPC.Document resolve(StorageItem f)throws Exception{
        TLRPC.TL_messages_getMessages req=new TLRPC.TL_messages_getMessages();req.id.add(f.remoteId);
        ArrayBlockingQueue<Object> result=new ArrayBlockingQueue<>(1);
        org.telegram.tgnet.ConnectionsManager.getInstance(account).sendRequest(req,(r,e)->result.offer(r==null?Boolean.FALSE:r));
        Object response=result.poll(30,TimeUnit.SECONDS);
        if(response instanceof TLRPC.messages_Messages)for(TLRPC.Message m:((TLRPC.messages_Messages)response).messages){
            TLRPC.Document doc=MessageObject.getDocument(m);
            if(m.id==f.remoteId&&MessageObject.getDialogId(m)==owner&&("[Cold Storage] "+f.remotePath).equals(m.message)&&doc!=null&&doc.size==f.size)return doc;
        }
        throw new IOException();
    }
    private TLObject request(TLObject req)throws Exception{
        if(UserConfig.getInstance(account).getClientUserId()!=owner)throw new IOException();
        ArrayBlockingQueue<Object> replies=new ArrayBlockingQueue<>(1);
        org.telegram.tgnet.ConnectionsManager.getInstance(account).sendRequest(req,(r,e)->replies.offer(r==null?Boolean.FALSE:r));
        Object result=replies.poll(45,TimeUnit.SECONDS);
        if(!(result instanceof TLObject))throw new IOException();
        if(result instanceof TLRPC.Updates)MessagesController.getInstance(account).processUpdates((TLRPC.Updates)result,false);
        return (TLObject)result;
    }
    private TLRPC.User bot()throws Exception{
        TLRPC.TL_contacts_resolveUsername query=new TLRPC.TL_contacts_resolveUsername();
        query.username=BOT;
        TLRPC.TL_contacts_resolvedPeer resolved=(TLRPC.TL_contacts_resolvedPeer)request(query);
        for(TLRPC.User u:resolved.users)if(u.bot&&u.id==resolved.peer.user_id&&BOT.equalsIgnoreCase(u.username))return u;
        throw new IOException();
    }
    private void command(TLRPC.User bot,String text)throws Exception{
        TLRPC.TL_messages_sendMessage req=new TLRPC.TL_messages_sendMessage();
        req.peer=MessagesController.getInputPeer(bot);req.random_id=Utilities.random.nextLong();
        req.message=text;req.no_webpage=true;request(req);
    }
    private Runnable publish(String title,List<StorageItem> files,JSONArray users,String pin,long until,boolean download)throws Exception{
        TLRPC.User bot=bot();
        MessagesController controller=MessagesController.getInstance(account);
        TLRPC.TL_channels_createChannel create=new TLRPC.TL_channels_createChannel();
        create.broadcast=true;create.title=title;create.about="Private collection";
        TLRPC.Updates updates=(TLRPC.Updates)request(create);
        TLRPC.Chat channel=updates.chats.get(0);
        if(!channel.creator||!channel.broadcast||!android.text.TextUtils.isEmpty(channel.username))throw new IOException();
        TLRPC.InputPeer peer=MessagesController.getInputPeer(channel);
        if(!download){
            TLRPC.TL_messages_toggleNoForwards protect=new TLRPC.TL_messages_toggleNoForwards();
            protect.peer=peer;protect.enabled=true;request(protect);
        }
        for(StorageItem file:files){
            TLRPC.TL_inputMediaDocument media=new TLRPC.TL_inputMediaDocument();
            media.id=controller.getInputDocument(resolve(file));
            TLRPC.TL_messages_sendMedia post=new TLRPC.TL_messages_sendMedia();
            post.peer=peer;post.media=media;post.message="";post.noforwards=!download;
            post.random_id=Utilities.random.nextLong();post.silent=true;request(post);
        }
        TLRPC.TL_channels_editAdmin admin=new TLRPC.TL_channels_editAdmin();
        admin.channel=MessagesController.getInputChannel(channel);
        admin.user_id=controller.getInputUser(bot);admin.rank="";
        admin.admin_rights=new TLRPC.TL_chatAdminRights();
        admin.admin_rights.invite_users=true;admin.admin_rights.ban_users=true;
        request(admin);
        if(until!=0&&until<=System.currentTimeMillis())throw new IOException();
        command(bot,"/csnew -100"+channel.id+" "+until/1000+" "+(pin.isEmpty()?"-":pin)+" "+users);
        return ()->dialog("Collection posted").setMessage("Check @"+BOT+" for the confirmed link. The entire channel is visible to approved members.").show();
    }
    void manage(){
        dialog("Shared Collections").setMessage("Request active links, access history and revocation controls from @"+BOT+"?")
            .setPositiveButton("Request list",(d,i)->work(()->{
                command(bot(),"/cslist");
                return ()->toast("Check @"+BOT+" for your collections");
            })).show();
    }
}
