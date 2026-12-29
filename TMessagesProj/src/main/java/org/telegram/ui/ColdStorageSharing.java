package org.telegram.ui;

import android.app.*;
import android.content.*;

import android.widget.*;
import android.view.*;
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
    ColdStorageSharing(Activity activity,int account,long owner,java.util.function.BooleanSupplier attached,ColdStorageSurface theme,Runnable pick,java.util.function.LongConsumer open) {
        this.theme=theme;this.pick=pick;this.open=open;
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
        if(adding!=null&&!working){
            JSONObject c=adding;adding=null;
            confirm("Post "+title+" to "+c.optString("title")+" for all current members?",()->work(()->{
                TLRPC.Chat chat=owned(Long.parseLong(c.optString("channel").substring(4)));
                postFiles(files,MessagesController.getInputPeer(chat),!chat.noforwards);
                return ()->toast("Media added");
            }));
            return;
        }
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
        req.silent=true;req.message=text;req.no_webpage=true;request(req);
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
        postFiles(files,peer,download);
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

    private void postFiles(List<StorageItem> files,TLRPC.InputPeer peer,boolean download)throws Exception{
        MessagesController controller=MessagesController.getInstance(account);
        for(StorageItem file:files){
            TLRPC.TL_inputMediaDocument media=new TLRPC.TL_inputMediaDocument();
            media.id=controller.getInputDocument(resolve(file));
            TLRPC.TL_messages_sendMedia post=new TLRPC.TL_messages_sendMedia();
            post.peer=peer;post.media=media;post.message="";post.noforwards=!download;
            post.random_id=Utilities.random.nextLong();post.silent=true;request(post);
        }
    }
    private final ColdStorageSurface theme;
    private final Runnable pick;
    private final java.util.function.LongConsumer open;
    private JSONObject adding;
    private Dialog sheet;
    private LinearLayout body;
    private JSONObject current;
    private int page, filter;
    private boolean loading;
    void cancelAdd(){adding=null;}
    private int dp(int x){return AndroidUtilities.dp(x);}
    private void round(View v,int color,int radius){
        android.graphics.drawable.GradientDrawable bg=new android.graphics.drawable.GradientDrawable();
        bg.setColor(color);bg.setCornerRadius(dp(radius));v.setBackground(bg);
    }
    private LinearLayout block(LinearLayout parent,boolean horizontal){
        LinearLayout b=new LinearLayout(activity);
        b.setOrientation(horizontal?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
        if(horizontal)b.setGravity(Gravity.CENTER_VERTICAL);
        if(parent!=null)parent.addView(b,new LinearLayout.LayoutParams(-1,-2));
        return b;
    }
    private LinearLayout card(){
        LinearLayout b=block(body,false);
        b.setPadding(dp(14),dp(12),dp(14),dp(12));round(b,theme.paper,18);
        ((LinearLayout.LayoutParams)b.getLayoutParams()).bottomMargin=dp(10);
        return b;
    }
    private TextView label(LinearLayout b,String s,int size,int color,boolean bold){
        TextView t=new TextView(activity);t.setText(s);t.setTextColor(color);t.setTextSize(size);
        t.setTypeface(bold?theme.bold:theme.regular);t.setPadding(0,dp(3),0,dp(3));
        b.addView(t);return t;
    }
    private void stretch(View v){v.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));}
    private TextView key(LinearLayout b,String text,boolean primary,Runnable action){
        TextView v=label(b,text,14,primary?theme.buttonText:theme.blue,true);
        v.setGravity(Gravity.CENTER);v.setMinHeight(dp(44));v.setPadding(dp(8),dp(6),dp(8),dp(6));
        round(v,primary?theme.blue:theme.selected,12);
        if(b.getOrientation()==LinearLayout.HORIZONTAL)stretch(v);
        else v.setLayoutParams(new LinearLayout.LayoutParams(-1,-2));
        LinearLayout.LayoutParams p=(LinearLayout.LayoutParams)v.getLayoutParams();
        p.setMargins(dp(2),dp(5),dp(2),0);
        v.setOnClickListener(x->{if(!loading&&!working)action.run();});return v;
    }
    void manage(){
        if(loading||working||sheet!=null&&sheet.isShowing())return;
        adding=null;page=filter=0;current=null;
        sheet=new Dialog(activity);sheet.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout panel=block(null,false);round(panel,theme.base,22);
        panel.setPadding(dp(14),dp(12),dp(14),dp(10));
        LinearLayout head=block(panel,true);
        stretch(label(head,"Shared Collections",20,theme.ink,true));
        TextView close=label(head,"Done",15,theme.blue,true);close.setMinHeight(dp(44));close.setGravity(Gravity.CENTER);
        close.setOnClickListener(v->sheet.dismiss());
        ScrollView scroll=new ScrollView(activity);
        panel.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        body=block(null,false);scroll.addView(body);
        sheet.setContentView(panel);sheet.show();
        Window w=sheet.getWindow();w.setBackgroundDrawableResource(android.R.color.transparent);
        w.setLayout(Math.min(dp(520),activity.getResources().getDisplayMetrics().widthPixels-dp(16)),
          (int)(activity.getResources().getDisplayMetrics().heightPixels*.82));
        fetch("list 0");
    }
    private JSONObject exchange(String op)throws Exception{
        TLRPC.User b=bot();
        String tag=UUID.randomUUID().toString().replace("-","").substring(0,16);
        String prefix="CS2 "+tag+" ";
        command(b,"/csdash "+tag+" "+op);
        for(int i=0;i<9;i++){
            Thread.sleep(800+i*180L);
            TLRPC.TL_messages_getHistory q=new TLRPC.TL_messages_getHistory();
            q.peer=MessagesController.getInputPeer(b);q.limit=16;
            for(TLRPC.Message m:((TLRPC.messages_Messages)request(q)).messages){
                if(m.out||MessageObject.getDialogId(m)!=b.id||m.message==null||!m.message.startsWith(prefix))continue;
                JSONObject data=new JSONObject(m.message.substring(prefix.length()));
                TLRPC.TL_messages_deleteMessages del=new TLRPC.TL_messages_deleteMessages();
                del.id.add(m.id);del.revoke=true;
                try{request(del);}catch(Exception ignored){}
                return data;
            }
        }
        throw new IOException();
    }
    private void fetch(String op){
        if(loading)return;
        loading=true;
        final Dialog active=sheet;
        body.removeAllViews();label(card(),"Syncing with @"+BOT+"…",15,theme.muted,false);
        new Thread(()->{
            JSONObject data=null;
            try{data=exchange(op);}catch(Exception ignored){}
            JSONObject result=data;
            AndroidUtilities.runOnUIThread(()->{
                loading=false;
                if(!attached()||sheet!=active||!active.isShowing())return;
                body.removeAllViews();
                if(result==null||result.has("error")){
                    label(card(),result==null?"No confirmation. Check the dashboard bot update and refresh before retrying.":result.optString("error"),15,theme.error,false);
                    key(body,"Refresh collections",true,()->fetch("list 0"));return;
                }
                if(result.has("rows"))overview(result);
                else if(result.has("entries"))entries(result);
                else detail(result);
            });
        },"CollectionSync").start();
    }
    private void metric(LinearLayout row,String name,int value){
        LinearLayout col=block(row,false);stretch(col);
        label(col,String.valueOf(value),24,theme.headerText,true);
        label(col,name,12,theme.headerText,false);
    }
    private String date(long seconds){
        return new java.text.SimpleDateFormat("MMM d, yyyy · h:mm a",Locale.getDefault()).format(new Date(seconds*1000L));
    }
    private void expiry(LinearLayout b,JSONObject c){
        long end=c.optLong("expires");
        TextView t=label(b,"",13,theme.muted,false);
        Runnable tick=new Runnable(){public void run(){
            long left=end-System.currentTimeMillis()/1000;
            t.setText(c.optBoolean("closed")?"Link revoked":end==0?"No expiration":left<=0?"Expired · "+date(end):
              "Ends "+date(end)+"\n"+(left/86400>0?left/86400+"d ":"")+String.format(Locale.US,"%02d:%02d:%02d left",left/3600%24,left/60%60,left%60));
            if(left>0&&!c.optBoolean("closed")&&t.isAttachedToWindow())t.postDelayed(this,1000);
        }};
        t.post(tick);
    }
    private void title(LinearLayout b,JSONObject c){
        LinearLayout h=block(b,true);
        TextView name=label(h,c.optString("title"),17,theme.ink,true);stretch(name);
        String state=c.optString("state");int color=state.equals("Active")?theme.green:state.equals("Revoked")?theme.error:theme.muted;
        TextView badge=label(h,state,12,color,true);round(badge,(color&0xffffff)|0x18000000,10);
        badge.setPadding(dp(9),dp(4),dp(9),dp(4));
        expiry(b,c);
        label(b,c.optInt("count")+" joined  ·  "+(c.optBoolean("pin")?"PIN required":"No PIN")+"  ·  "+(c.optInt("limit")==0?"Unlimited":c.optInt("limit")+" max"),13,theme.muted,false);
    }
    private void overview(JSONObject data){
        current=null;
        LinearLayout hero=card();round(hero,theme.header,18);
        label(hero,"COLLECTION OVERVIEW",11,theme.headerIcon,true);
        LinearLayout stats=block(hero,true);
        metric(stats,"Active",data.optInt("active"));metric(stats,"Expired",data.optInt("expired"));metric(stats,"Revoked",data.optInt("revoked"));
        LinearLayout actions=block(body,true);
        key(actions,"＋ New collection",true,()->{sheet.dismiss();pick.run();});
        key(actions,"Refresh",false,()->fetch("list 0"));
        LinearLayout tabs=block(body,true);
        String[] names={"All","Active","Expired","Revoked"};
        for(int i=0;i<4;i++){final int f=i;key(tabs,names[i],filter==i,()->{filter=f;fetch("list 0 "+f);});}
        JSONArray rows=data.optJSONArray("rows");
        label(body," ",4,theme.muted,false);
        if(rows==null||rows.length()==0)label(card(),"No collections here yet. Select files in Cold Storage to start sharing.",15,theme.muted,false);
        if(rows!=null)for(int i=0;i<rows.length();i++){
            JSONObject c=rows.optJSONObject(i);
            LinearLayout b=card();title(b,c);
            key(b,"Manage collection  ›",false,()->fetch("view "+c.optString("channel")));
        }
        pages(data,"list "," "+filter);
    }
    private void pages(JSONObject data,String prefix,String suffix){
        int n=data.optInt("page");
        if(prefix.equals("list "))page=n;
        LinearLayout row=block(body,true);
        if(n>0)key(row,"Previous",false,()->fetch(prefix+(n-1)+suffix));
        if(data.optBoolean("more"))key(row,"Next",false,()->fetch(prefix+(n+1)+suffix));
    }
    private void ask(String title,String hint,boolean secret,java.util.function.Consumer<String> action){
        LinearLayout b=box();EditText e=field(b,hint,secret);
        if(secret)e.setInputType(18);
        dialog(title).setView(b).setPositiveButton("Apply",(d,i)->{
            String s=e.getText().toString().trim();e.setText("");
            if(s.isEmpty()||s.length()>100||s.contains("\n"))toast("Check the value");else action.accept(s);
        }).show();
    }
    private void confirm(String text,Runnable yes){
        dialog("Confirm change").setMessage(text).setPositiveButton("Continue",(d,i)->yes.run()).show();
    }
    private void change(String op){fetch("edit "+current.optString("channel")+" "+op);}
    private void duration(String op){
        dialog("Access duration from now").setItems(new String[]{"1 hour","24 hours","7 days","Custom minutes","No expiry"},(d,i)->{
            if(i==3)ask("Access from now","Minutes",false,v->change(op+" "+v));
            else change(op+" "+new int[]{60,1440,10080,0,0}[i]);
        }).show();
    }
    private long channel(){return Long.parseLong(current.optString("channel").substring(4));}
    private void detail(JSONObject c){
        current=c;
        key(body,"‹   All collections",false,()->fetch("list "+page+" "+filter));
        LinearLayout b=card();title(b,c);
        if(c.has("notice"))label(b,c.optString("notice"),14,theme.blue,true);
        if(c.optString("state").equals("Active"))key(b,"Copy sharing link",true,()->{
            android.content.ClipboardManager clip=(android.content.ClipboardManager)activity.getSystemService(Context.CLIPBOARD_SERVICE);
            clip.setPrimaryClip(android.content.ClipData.newPlainText("Collection",c.optString("link")));toast("Link copied");
        });
        key(b,"Open channel  ·  View or remove posts",false,()->{long id=channel();sheet.dismiss();open.accept(id);});
        key(b,"Add media",false,()->{adding=c;sheet.dismiss();pick.run();});
        LinearLayout access=card();label(access,"Access & activity",16,theme.ink,true);
        label(access,c.optInt("failures")+" failed PIN attempts\nLast join: "+(c.optLong("last")==0?"None":date(c.optLong("last"))),13,theme.muted,false);
        key(access,"Members & permissions",false,()->fetch("members "+c.optString("channel")+" 0"));
        key(access,"Access history",false,()->fetch("history "+c.optString("channel")+" 0"));
        key(access,"Grant access",false,()->ask("Authorize a recipient","Telegram user ID",false,v->change("grant "+v)));
        LinearLayout settings=card();label(settings,"Collection settings",16,theme.ink,true);
        key(settings,"Rename",false,()->ask("Rename collection","New channel title",false,v->change("rename "+v)));
        key(settings,"Change PIN",false,()->ask("Change PIN for new access","6–12 digits",true,v->change("pin "+v)));
        key(settings,"Maximum subscribers",false,()->ask("Subscriber limit","0 for unlimited",false,v->change("limit "+v)));
        key(settings,"Renew / change expiration",false,()->duration("renew"));
        key(settings,"Regenerate link",false,()->confirm("Replace the current link? Existing members keep access.",()->change("rotate")));
        key(settings,"One-time link",false,()->confirm("Replace the current link with one valid for a single new join? Existing members keep access.",()->change("once")));
        key(settings,"Revoke everyone",false,()->confirm("Close the link and remove managed recipients?",()->change("close"))).setTextColor(theme.error);
        key(settings,"Delete collection",false,()->confirm("Permanently delete this private channel and all its posts for everyone? Cold Storage originals stay intact.",()->deleteCollection(c))).setTextColor(theme.error);
    }
    private void entries(JSONObject data){
        String kind=data.optString("kind");
        key(body,"‹   "+current.optString("title"),false,()->fetch("view "+current.optString("channel")));
        JSONArray entries=data.optJSONArray("entries");
        if(entries.length()==0)label(card(),"No records yet",14,theme.muted,false);
        for(int i=0;i<entries.length();i++){
            JSONObject m=entries.optJSONObject(i);String id=m.optString("uid");
            LinearLayout b=card();label(b,id,16,theme.ink,true);
            if(kind.equals("history"))label(b,m.optString("action")+" · "+date(m.optLong("at")),14,theme.muted,false);
            else{
                label(b,m.optString("state")+" · "+(m.optLong("expires")==0?"Collection expiry":date(m.optLong("expires"))),14,theme.muted,false);
                LinearLayout r=block(b,true);
                key(r,"Duration",false,()->duration("until "+id));
                key(r,"Revoke",false,()->confirm("Remove "+id+" from this collection?",()->change("remove "+id))).setTextColor(theme.error);
            }
        }
        pages(data,kind+" "+current.optString("channel")+" ","");
    }
    private void deleteCollection(JSONObject c){
        long id=channel();
        work(()->{
            TLRPC.Chat chat=owned(id);
            JSONObject closed=exchange("edit "+c.optString("channel")+" close");
            if(closed.has("error"))throw new IOException();
            TLRPC.TL_channels_deleteChannel req=new TLRPC.TL_channels_deleteChannel();
            req.channel=MessagesController.getInputChannel(chat);request(req);
            JSONObject ack=exchange("edit "+c.optString("channel")+" archive");
            return ()->{sheet.dismiss();toast(ack.has("error")?"Channel removed. Refresh the list.":"Collection deleted");};
        });
    }
    private TLRPC.Chat owned(long id)throws Exception{
        TLRPC.TL_channels_getChannels q=new TLRPC.TL_channels_getChannels();
        q.id.add(MessagesController.getInstance(account).getInputChannel(id));
        for(TLRPC.Chat chat:((TLRPC.messages_Chats)request(q)).chats)
            if(chat.id==id&&chat.broadcast&&chat.creator&&android.text.TextUtils.isEmpty(chat.username))return chat;
        throw new IOException();
    }
}
