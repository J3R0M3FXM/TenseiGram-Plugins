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
        EditText e=new EditText(activity);e.setHint(hint);e.setSingleLine();e.setTextColor(theme.ink);e.setHintTextColor(theme.muted);e.setTypeface(theme.regular);e.setTextSize(15);e.setMinHeight(dp(48));
        if(password)e.setInputType(129);
        b.addView(e);return e;
    }
    private ColdStorageDialog dialog(String title){return new ColdStorageDialog(theme).setTitle(title).setNegativeButton("Close",null);}
    interface Task {Runnable run() throws Exception;}
    private void work(Task task){
        if(working)return;
        working=true;
        new Thread(()->{
            Runnable result;
            try{result=task.run();}catch(Exception e){result=()->{toast("Could not finish. Check the private channel before retrying. No invite was confirmed.");};}
            Runnable done=result;
            AndroidUtilities.runOnUIThread(()->{working=false;invalidateSnapshots();if(attached.getAsBoolean())done.run();});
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
        EditText name=field(b,"Collection Name",false);
        EditText ids=field(b,"Telegram IDs, comma separated",false),pin=field(b,"Optional PIN (6–12 digits)",true);
        Spinner expiry=new Spinner(activity);
        expiry.setAdapter(new ArrayAdapter<String>(activity,android.R.layout.simple_spinner_dropdown_item,new String[]{"1 Hour","24 Hours","7 Days","Custom Date And Time","No Expiry"}){
            @Override public View getView(int n,View v,ViewGroup g){return theme.dialogText(getItem(n),true);}
            @Override public View getDropDownView(int n,View v,ViewGroup g){TextView row=theme.dialogText(getItem(n),false);row.setBackgroundColor(theme.paper);row.setMinHeight(dp(48));return row;}
        });b.addView(expiry);
        CheckBox download=new CheckBox(activity);download.setText("Allow Download");download.setTextColor(theme.ink);download.setTypeface(theme.regular);b.addView(download);
        CheckBox notifyMembers=new CheckBox(activity);
        notifyMembers.setText("Notify Listed Members");
        notifyMembers.setTextColor(theme.ink);notifyMembers.setTypeface(theme.regular);b.addView(notifyMembers);
        ScrollView form=new ScrollView(activity);form.addView(b);
        dialog(title).setMessage("Creates a private channel, posts selected media and adds @"+BOT+" as invite and removal admin. Blank IDs allow anyone with the link and any required PIN. Use a unique PIN for each collection.")
          .setView(form).setPositiveButton("Create",(d,i)->{
            String collection=name.getText().toString().trim();
            if(collection.isEmpty()||collection.length()>100||ids.length()>1500){toast("Check collection name and recipient list");return;}
            String code=pin.getText().toString(),raw=ids.getText().toString().trim();
            if(!code.matches("([0-9]{6,12})?")||!raw.matches("([0-9]{1,16}( *, *[0-9]{1,16})*)?")){toast("Check IDs and PIN");return;}
            JSONArray users=new JSONArray();if(!raw.isEmpty())for(String id:raw.split(","))users.put(id.trim());
            int pos=expiry.getSelectedItemPosition();
            boolean allowDownload=download.isChecked(),sendInvites=notifyMembers.isChecked();
            if(sendInvites&&(users.length()==0||users.length()>10)){toast("Enter 1–10 recipient IDs for notifications.");return;}
            java.util.function.LongConsumer start=until->{
                if(until!=0&&until<=System.currentTimeMillis()){toast("Choose a future time");return;}
                toast("Creating link. Keep Cold Storage open.");
                work(()->publish(collection,files,users,code,until,allowDownload,sendInvites));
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
    private Runnable publish(String title,List<StorageItem> files,JSONArray users,String pin,long until,boolean download,boolean sendInvites)throws Exception{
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
        command(bot,"/csnew -100"+channel.id+" "+until/1000+" "+(pin.isEmpty()?"-":pin)+" "+users+(sendInvites?" notify":""));
        return ()->dialog("Collection Posted").setMessage("Check @"+BOT+" for the confirmed link. The entire channel is visible to approved members.").show();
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
    private ScrollView viewport;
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
        if(parent==body&&horizontal)b.setPadding(dp(16),0,dp(16),0);
        if(parent!=null)parent.addView(b,new LinearLayout.LayoutParams(-1,-2));
        return b;
    }
    private LinearLayout card(){
        LinearLayout b=block(body,false);
        b.setPadding(dp(20),dp(8),dp(20),dp(8));theme.rule(b);
        ((LinearLayout.LayoutParams)b.getLayoutParams()).bottomMargin=dp(2);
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
        int inset=b==body?dp(20):dp(2);p.setMargins(inset,dp(5),inset,0);
        v.setOnClickListener(x->{if(!loading&&!working)action.run();});return v;
    }
    void manage(){
        if(loading||working||sheet!=null&&sheet.isShowing())return;
        adding=null;page=filter=0;current=null;
        viewport=new ScrollView(activity);
        body=block(null,false);
        body.setBackgroundColor(theme.paper);
        body.setPadding(0,0,0,dp(8));
        viewport.addView(body);
        android.widget.FrameLayout container=new android.widget.FrameLayout(activity);
        container.addView(viewport,-1,-2);
        progress=new ProgressBar(activity,null,android.R.attr.progressBarStyleHorizontal);
        progress.setIndeterminate(true);
        progress.setVisibility(View.INVISIBLE);
        container.addView(progress,new android.widget.FrameLayout.LayoutParams(-1,dp(5),Gravity.TOP));
        sheet=new ColdStorageDialog(theme).setTitle("Shared Collections")
                .setView(container).setPositiveButton("Done",null).show();
        fetch("list 0 0");
    }
    private JSONObject exchange(String op)throws Exception{
        TLRPC.User b=bot();
        String tag=UUID.randomUUID().toString().replace("-","").substring(0,16);
        String prefix="CS2 "+tag+" ";
        command(b,"/csdash "+tag+" "+op);
        for(int i=0;i<9;i++){
            Thread.sleep(350+i*260L);
            TLRPC.TL_messages_getHistory q=new TLRPC.TL_messages_getHistory();
            q.peer=MessagesController.getInputPeer(b);q.limit=16;
            for(TLRPC.Message m:((TLRPC.messages_Messages)request(q)).messages){
                if(m.out||MessageObject.getDialogId(m)!=b.id||m.message==null||!m.message.startsWith(prefix))continue;
                JSONObject data=new JSONObject(m.message.substring(prefix.length()));
                TLRPC.TL_messages_deleteMessages del=new TLRPC.TL_messages_deleteMessages();
                del.id.add(m.id);del.revoke=true;
                org.telegram.tgnet.ConnectionsManager.getInstance(account).sendRequest(del,(r,e)->{});
                return data;
            }
        }
        throw new IOException();
    }
    // Owner-scoped memory only. Never cache commands, PINs or failed responses.
    private final LinkedHashMap<String,JSONObject> snapshots=new LinkedHashMap<>();
    private long freshUntil;
    private ProgressBar progress;
    private void invalidateSnapshots(){
        snapshots.clear();
        freshUntil=0;
    }
    private void remember(String path,JSONObject data){
        if(snapshots.size()>=40)snapshots.remove(snapshots.keySet().iterator().next());
        snapshots.put(path,data);
        long now=System.currentTimeMillis();
        if(freshUntil==0)freshUntil=now+45000;
        JSONArray rows=data.optJSONArray("rows");
        if(rows==null)rows=data.optJSONArray("entries");
        for(int i=0;i<(rows==null?1:rows.length());i++){
            JSONObject c=rows==null?data:rows.optJSONObject(i);
            if(c==null)continue;
            long end=c.optLong("expires")*1000L;
            if(end>now)freshUntil=Math.min(end,freshUntil);
        }
    }
    private JSONObject cached(String path){
        if(System.currentTimeMillis()>=freshUntil)invalidateSnapshots();
        if(snapshots.containsKey(path))return snapshots.get(path);
        JSONObject all=snapshots.get("list 0 0");
        if(all==null||!path.matches("list 0 [123]"))return null;
        int f=path.charAt(7)-'0';
        String state=new String[]{"","Active","Expired","Revoked"}[f];
        JSONArray rows=all.optJSONArray("rows"),kept=new JSONArray();
        if(rows==null)return null;
        for(int i=0;i<rows.length();i++){
            JSONObject c=rows.optJSONObject(i);
            if(c!=null&&state.equals(c.optString("state")))kept.put(c);
        }
        if(kept.length()!=all.optInt(state.toLowerCase(Locale.ROOT),-1))return null;
        try{return new JSONObject(all.toString()).put("rows",kept).put("more",false);}
        catch(JSONException e){return null;}
    }
    private void display(String path,JSONObject result){
        int offset=path.startsWith("edit ")&&current!=null&&body.getTag()==current?viewport.getScrollY():0;
        body.removeAllViews();
        if(result.has("rows")){
            filter=path.charAt(path.length()-1)-'0';
            overview(result);
        }else if(result.has("entries"))entries(result);
        else detail(result);
        body.setTag(result);
        viewport.post(()->viewport.scrollTo(0,offset));
    }
    private void fetch(String op){
        if(loading||working||UserConfig.getInstance(account).getClientUserId()!=owner)return;
        boolean edit=op.startsWith("edit ");
        if(edit)invalidateSnapshots();
        else{
            JSONObject hit=cached(op);
            if(hit!=null){display(op,hit);return;}
        }
        loading=true;
        final Dialog active=sheet;
        final ProgressBar bar=progress;
        if(body.getChildCount()==0){
            LinearLayout initial=card();
            initial.setMinimumHeight(dp(112));
            initial.setGravity(Gravity.CENTER);
            initial.addView(new ProgressBar(activity),dp(30),dp(30));
        }else bar.setVisibility(View.VISIBLE);
        new Thread(()->{
            JSONObject data=null;
            try{data=exchange(op);}catch(Exception ignored){}
            JSONObject result=data;
            AndroidUtilities.runOnUIThread(()->{
                loading=false;
                bar.setVisibility(View.INVISIBLE);
                if(!attached.getAsBoolean()||sheet!=active||!active.isShowing()||
                   UserConfig.getInstance(account).getClientUserId()!=owner)return;
                if(result==null||result.has("error")){
                    String error=result==null?"No response. Refresh before retrying.":result.optString("error");
                    if(body.getTag()==null){
                        body.removeAllViews();
                        label(card(),error,15,theme.error,false);
                        key(body,"Retry",true,()->fetch("list 0 0"));
                    }else toast(error);
                    return;
                }
                remember(edit?"view "+result.optString("channel"):op,result);
                display(op,result);
            });
        },"CollectionSync").start();
    }
    private String date(long seconds){
        return new java.text.SimpleDateFormat("MMM d, yyyy · h:mm a",Locale.getDefault()).format(new Date(seconds*1000L));
    }
    private void expiry(LinearLayout b,JSONObject c){
        long end=c.optLong("expires");
        TextView t=label(b,"",13,theme.muted,false);
        Runnable tick=new Runnable(){public void run(){
            long left=end-System.currentTimeMillis()/1000;
            t.setText(c.optBoolean("closed")?"Link revoked":end==0?"No Expiration":left<=0?"Expired · "+date(end):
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
        label(b,c.optInt("count")+ " Joined  ·  "+(c.optBoolean("pin")?"PIN Required":"No PIN")+"  ·  "+(c.optInt("limit")==0?"Unlimited":c.optInt("limit")+" Max"),13,theme.muted,false);
    }
    private void overview(JSONObject data){
        current=null;
        int a=data.optInt("active"),e=data.optInt("expired"),r=data.optInt("revoked");
        body.addView(theme.overview(ColdStorageSurface.count(a+e+r,"collection"),"Access Overview",
            new String[]{"Active","Expired","Revoked"},new long[]{a,e,r},
            new String[]{""+a,""+e,""+r},new int[]{0xff13a997,0xffe79533,0xffdb5860},true));
        LinearLayout actions=block(body,true);
        key(actions,"＋ New Collection",true,()->{sheet.dismiss();pick.run();});
        key(actions,"Refresh",false,()->{invalidateSnapshots();fetch("list 0 "+filter);});
        LinearLayout tabs=block(body,true);
        String[] names={"All","Active","Expired","Revoked"};
        for(int i=0;i<4;i++){final int f=i;TextView tab=key(tabs,names[i],filter==i,()->{fetch("list 0 "+f);});tab.setTextSize(12);tab.setPadding(0,dp(5),0,dp(5));}
        JSONArray rows=data.optJSONArray("rows");
        label(body," ",4,theme.muted,false);
        if(rows==null||rows.length()==0)label(card(),"No collections here yet. Select files in Cold Storage to start sharing.",15,theme.muted,false);
        if(rows!=null)for(int i=0;i<rows.length();i++){
            JSONObject c=rows.optJSONObject(i);
            LinearLayout b=card();title(b,c);
            key(b,"Manage Collection  ›",false,()->fetch("view "+c.optString("channel")));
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
        dialog("Confirm Change").setMessage(text).setPositiveButton("Continue",(d,i)->yes.run()).show();
    }
    private void change(String op){fetch("edit "+current.optString("channel")+" "+op);}
    private void duration(String op){
        dialog("Access Duration from Now").setItems(new String[]{"1 Hour","24 Hours","7 Days","Custom Minutes","No Expiry"},(d,i)->{
            if(i==3)ask("Access from Now","Minutes",false,v->change(op+" "+v));
            else change(op+" "+new int[]{60,1440,10080,0,0}[i]);
        }).show();
    }
    private long channel(){return Long.parseLong(current.optString("channel").substring(4));}
    private void detail(JSONObject c){
        current=c;
        key(body,"‹   All Collections",false,()->fetch("list "+page+" "+filter));
        LinearLayout b=card();title(b,c);
        if(c.has("notice"))label(b,c.optString("notice"),14,theme.blue,true);
        if(!c.optString("link").isEmpty())key(b,"Copy Sharing Link",true,()->{
            android.content.ClipboardManager clip=(android.content.ClipboardManager)activity.getSystemService(Context.CLIPBOARD_SERVICE);
            clip.setPrimaryClip(android.content.ClipData.newPlainText("Collection",c.optString("link")));toast("Link copied");
        });
        key(b,"Open Channel  ·  View or Remove Posts",false,()->{long id=channel();sheet.dismiss();open.accept(id);});
        key(b,"Add Media",false,()->{adding=c;sheet.dismiss();pick.run();});
        LinearLayout access=card();label(access,"Access & Activity",16,theme.ink,true);
        label(access,c.optInt("failures")+" Failed PIN Attempts\nLast Join: "+(c.optLong("last")==0?"None":date(c.optLong("last"))),13,theme.muted,false);
        key(access,"Members & Permissions",false,()->fetch("members "+c.optString("channel")+" 0"));
        key(access,"Access History",false,()->fetch("history "+c.optString("channel")+" 0"));
        key(access,"Grant Access",false,()->ask("Authorize a Recipient","Telegram User ID",false,v->change("grant "+v)));
        if(c.optString("state").equals("Active")&&!c.optString("link").isEmpty())
            key(access,"Notify Member",false,()->ask("Send Access Notification","Authorized Telegram User ID",false,
                v->{if(v.matches("[1-9][0-9]{0,15}"))confirm("Send the collection invitation to "+v+"?",()->change("notify "+v));else toast("Check the Telegram ID");}));
        LinearLayout settings=card();label(settings,"Collection Settings",16,theme.ink,true);
        key(settings,"Rename",false,()->ask("Rename Collection","New Channel Title",false,v->change("rename "+v)));
        key(settings,"Change PIN",false,()->ask("Change PIN for New Access","6–12 digits",true,v->change("pin "+v)));
        key(settings,"Maximum Subscribers",false,()->ask("Subscriber Limit","0 for Unlimited",false,v->change("limit "+v)));
        key(settings,"Renew / Change Expiration",false,()->confirm("Renewal replaces the sharing link. Previously removed members need a new grant.",()->duration("renew")));
        key(settings,"Regenerate Link",false,()->confirm("Replace the current link? Existing members keep access.",()->change("rotate")));
        key(settings,"One-Time Link",false,()->confirm("Replace the current link with one valid for a single new join? Existing members keep access.",()->change("once")));
        key(settings,"Revoke Everyone",false,()->confirm("Close the link and remove managed recipients?",()->change("close"))).setTextColor(theme.error);
        key(settings,"Delete Collection",false,()->confirm("Permanently delete this private channel and all its posts for everyone? Cold Storage originals stay intact.",()->deleteCollection(c))).setTextColor(theme.error);
    }
    private String statusTitle(String value){
        StringBuilder out=new StringBuilder();
        for(String part:value.split(" "))if(!part.isEmpty()){
            if(out.length()>0)out.append(' ');
            out.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
        }
        return out.toString();
    }
    private void entries(JSONObject data){
        String kind=data.optString("kind");
        key(body,"‹   "+current.optString("title"),false,()->fetch("view "+current.optString("channel")));
        JSONArray entries=data.optJSONArray("entries");
        if(entries.length()==0)label(card(),"No records yet",14,theme.muted,false);
        for(int i=0;i<entries.length();i++){
            JSONObject m=entries.optJSONObject(i);String id=m.optString("uid");
            LinearLayout b=card();label(b,id,16,theme.ink,true);
            if(kind.equals("history"))label(b,statusTitle(m.optString("action"))+" · "+date(m.optLong("at")),14,theme.muted,false);
            else{
                label(b,statusTitle(m.optString("state"))+" · "+(m.optLong("expires")==0?"Collection Expiry":date(m.optLong("expires"))),14,theme.muted,false);
                LinearLayout r=block(b,true);
                key(r,"Duration",false,()->duration("until "+id));
                key(r,"Revoke",false,()->confirm("Remove "+id+" from this collection?",()->change("remove "+id))).setTextColor(theme.error);
                if(!current.optString("link").isEmpty()&&!"removed".equals(m.optString("state"))&&!"removing".equals(m.optString("state")))
                    key(b,"Notify Member",false,()->confirm("Send an access notification to "+id+"?",()->change("notify "+id)));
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
