package org.telegram.ui;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.widget.*;
import org.json.*;
import org.telegram.messenger.*;
import org.telegram.tgnet.TLRPC;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import androidx.media3.datasource.DataSourceInputStream;
import androidx.media3.datasource.DataSpec;
import org.telegram.ui.ColdStorageIndex.StorageItem;

final class ColdStorageSharing {
    private final Activity activity;
    private final int account;
    private final long owner;
    private final java.util.function.BooleanSupplier attached;
    private String host, secret;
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
    private void connect(Runnable next){
        if(working){toast("Sharing request in progress");return;}
        if(secret!=null){next.run();return;}
        LinearLayout b=box();
        EditText url=field(b,"https://your-sharing-server",false),key=field(b,"Owner key",true);
        dialog("Connect sharing server").setMessage("Use your own server for Telegram ID "+owner+". Credentials stay in memory for this screen.")
            .setView(b).setPositiveButton("Connect",(d,i)->{
                String h=url.getText().toString().trim();
                if(!h.matches("https://[a-zA-Z0-9.-]+(:[0-9]+)?")||key.length()<32){toast("Check server address and key");return;}
                host=h;secret=key.getText().toString();next.run();
            }).show();
    }
    private String call(String path,String method,JSONObject body,TLRPC.Document doc)throws Exception{
        if (UserConfig.getInstance(account).getClientUserId()!=owner) throw new IOException();
        HttpURLConnection c=(HttpURLConnection)new URL(host+"/owner"+path).openConnection();
        try{
            c.setInstanceFollowRedirects(false);c.setConnectTimeout(15000);c.setReadTimeout(60000);
            c.setRequestMethod(method);c.setRequestProperty("Authorization","Bearer "+secret);
            c.setRequestProperty("X-Owner",Long.toString(owner));
            if(doc!=null){
                c.setDoOutput(true);c.setFixedLengthStreamingMode(doc.size);
                try(InputStream in=new DataSourceInputStream(new ColdStorageStream(account,doc),new DataSpec(Uri.parse("memory://share/"+doc.id)));
                    OutputStream out=c.getOutputStream()){
                    byte[] buf=new byte[65536];int n;
                    while((n=in.read(buf))!=-1){if(Thread.currentThread().isInterrupted() || UserConfig.getInstance(account).getClientUserId()!=owner)throw new InterruptedIOException();out.write(buf,0,n);}
                }
            }else if(body!=null){
                c.setDoOutput(true);try(OutputStream out=c.getOutputStream()){out.write(body.toString().getBytes("UTF-8"));}
            }
            if(c.getResponseCode()!=200)throw new IOException();
            try(BufferedReader reader=new BufferedReader(new InputStreamReader(c.getInputStream(),"UTF-8"))){return reader.readLine();}
        }finally{c.disconnect();}
    }
    interface Task {Runnable run() throws Exception;}
    private void work(Task task){
        if(working)return;
        working=true;
        new Thread(()->{
            Runnable result;
            try{result=task.run();}catch(Exception e){result=()->{secret=null;toast("Sharing failed. Check access, connection and expiry.");};}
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
        connect(()->configure(files,title));
    }
    private void configure(ArrayList<StorageItem> files,String title){
        LinearLayout b=box();
        EditText ids=field(b,"Telegram IDs, comma separated",false),pin=field(b,"Optional PIN (6–12 digits)",true);
        Spinner expiry=new Spinner(activity);
        expiry.setAdapter(new ArrayAdapter<>(activity,android.R.layout.simple_spinner_dropdown_item,new String[]{"1 hour","24 hours","7 days","Custom date and time","No expiry"}));b.addView(expiry);
        CheckBox download=new CheckBox(activity);download.setText("Allow download");b.addView(download);
        dialog(title).setMessage("Copy this selection to "+host+"? Blank IDs allow any Telegram user with the link. Stream only by default.")
          .setView(b).setPositiveButton("Continue",(d,i)->{
            String code=pin.getText().toString(),raw=ids.getText().toString().trim();
            if(!code.matches("([0-9]{6,12})?")||!raw.matches("([0-9]{1,16}( *, *[0-9]{1,16})*)?")){toast("Check IDs and PIN");return;}
            JSONArray users=new JSONArray();if(!raw.isEmpty())for(String id:raw.split(","))users.put(id.trim());
            int pos=expiry.getSelectedItemPosition();
            boolean allowDownload=download.isChecked();
            java.util.function.LongConsumer start=until->{
                if(until!=0&&until<=System.currentTimeMillis()){toast("Choose a future time");return;}
                toast("Creating link. Keep Cold Storage open.");
                work(()->publish(files,users,code,until,allowDownload));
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
    private Runnable publish(List<StorageItem> files,JSONArray users,String pin,long until,boolean download)throws Exception{
        JSONArray list=new JSONArray();
        for(StorageItem f:files)list.put(new JSONObject().put("name",f.name).put("mime",f.mime).put("size",f.size));
        JSONObject config=new JSONObject().put("files",list).put("users",users).put("pin",pin).put("until",until).put("download",download);
        String path="/"+new JSONObject(call("","POST",config,null)).getString("id");
        try{
            for(int i=0;i<files.size();i++)call(path+"/"+i,"PUT",null,resolve(files.get(i)));
            String url=new JSONObject(call(path,"POST",null,null)).getString("url");
            return ()->link(url);
        }catch(Exception e){call(path,"DELETE",null,null);throw e;}
    }
    private void link(String url){
        dialog("Share link").setMessage(url).setPositiveButton("Copy",(d,i)->AndroidUtilities.addToClipboard(url))
            .setNeutralButton("Share",(d,i)->activity.startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,url),"Share link"))).show();
    }
    void manage(){
        connect(()->work(()->{
            JSONArray rows=new JSONArray(call("","GET",null,null));String[] labels=new String[rows.length()];
            for(int i=0;i<labels.length;i++){
                JSONObject r=rows.getJSONObject(i);
                labels[i]=(r.getBoolean("live")?"Active · ":"Inactive · ")+r.getInt("count")+" · "+r.getString("name");
            }
            return ()->{
                if(labels.length==0){toast("No links yet");return;}
                dialog("Shared links").setItems(labels,(d,i)->{
                    JSONObject row=rows.optJSONObject(i);String path="/"+row.optString("id");
                    AlertDialog.Builder menu=dialog(labels[i]).setPositiveButton("History",(v,j)->work(()->{
                        JSONArray events=new JSONArray(call(path,"GET",null,null));StringBuilder log=new StringBuilder();
                        for(int k=0;k<events.length();k++){
                            JSONObject event=events.getJSONObject(k);
                            log.append(new Date(event.getLong("time"))).append(" · ").append(event.getString("uid")).append(" · ").append(event.getString("action")).append(" ").append(event.getString("file")).append("\n");
                        }
                        return ()->dialog("Last 100 access events").setMessage(log.length()==0?"No access yet":log.toString()).show();
                    }));
                    if(row.optBoolean("live"))menu.setNeutralButton("Link",(v,j)->link(row.optString("url")))
                        .setNegativeButton("Revoke",(v,j)->dialog("Revoke this link?").setPositiveButton("Revoke",(x,y)->work(()->{
                            call(path,"DELETE",null,null);return ()->toast("Access revoked");
                        })).show());
                    menu.show();
                }).show();
            };
        }));
    }
}
