package com.exteragram.messenger.plugins;

import android.content.SharedPreferences;
import android.net.Uri;
import com.chaquo.python.PyObject;
import com.chaquo.python.Python;
import com.chaquo.python.android.AndroidPlatform;
import com.exteragram.hook.ExteraHook;
import com.exteragram.hook.HookHandle;
import com.exteragram.messenger.plugins.hooks.HookRecord;
import com.exteragram.messenger.plugins.hooks.PartialHookRecord;
import com.exteragram.messenger.plugins.hooks.XposedHookRecord;
import de.robv.android.xposed.XC_MethodHook;
import org.json.JSONArray;
import org.json.JSONObject;
import org.lsposed.hiddenapibypass.HiddenApiBypass;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.SendMessagesHelper;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/** Independent SDK host. Plugins execute trusted code with the client's access. */
public final class PluginsController {
    private static class Holder { static final PluginsController INSTANCE = new PluginsController(); }
    public static PluginsController getInstance() { return Holder.INSTANCE; }
    public final File pluginsDir = new File(ApplicationLoader.getFilesDirFixed(), "plugins");
    public final ConcurrentHashMap<String, Plugin> plugins = new ConcurrentHashMap<>();
    public final Object watchdog = null;
    private final SharedPreferences preferences = ApplicationLoader.applicationContext.getSharedPreferences("pluginlab", 0);
    private final ConcurrentHashMap<String, CopyOnWriteArrayList<HookRecord>> nativeHooks = new ConcurrentHashMap<>();
    private final CopyOnWriteArrayList<EventHook> eventHooks = new CopyOnWriteArrayList<>();
    private final CopyOnWriteArrayList<MenuItem> menuItems = new CopyOnWriteArrayList<>();
    private volatile PyObject runtime;
    private volatile boolean enabled;
    private volatile String lastError = "";
    private boolean sdkStarted;
    private static final int MAX_FILE = 2 * 1024 * 1024;
    private static final int MAX_TOTAL = 32 * 1024 * 1024;
    public interface Result { void complete(String error); }
    public interface TextResult { void complete(String text, String error); }
    private static class EventHook {
        final String pluginId, name; final boolean substring; final int priority;
        EventHook(String p, String n, boolean s, int v) { pluginId=p; name=n; substring=s; priority=v; }
    }
    public static final class MenuItem {
        public final String pluginId, id, text, type;
        public final PyObject callback;
        public final int priority;
        private final java.io.Serializable condition;
        MenuItem(String p, String i, PyObject data) {
            pluginId=p; id=i; text=value(data,"text",i); type=value(data,"menu_type","");
            callback=data.callAttr("get","on_click");
            String expression=value(data,"condition","");
            condition=expression.isEmpty()?null:org.mvel2.MVEL.compileExpression(expression);
            PyObject rank=data.callAttr("get","priority");priority=rank==null?0:rank.toInt();
            if(callback==null||text.isEmpty()||type.isEmpty()) throw new IllegalArgumentException("Plugin menu item requires text, type and callback");
        }
        public boolean applies(Map<String,Object> context) {
            return condition==null||Boolean.TRUE.equals(org.mvel2.MVEL.executeExpression(condition,context,Boolean.class));
        }
    }
    private PluginsController() {
        pluginsDir.mkdirs();
        boolean crashed = org.telegram.messenger.OneGramEngineRecovery.previousStartupCrashed(preferences);
        if (crashed) {
            String interrupted=preferences.getString("loading_plugin", "");
            if (!interrupted.isEmpty()) {
                preferences.edit().putBoolean("enabled_"+interrupted,false).commit();
                lastError="A plugin crashed during initialization and was disabled. Other enabled plugins will restore.";
            } else {
                preferences.edit().putBoolean("recovery_pause",true).commit();
                lastError="Engine startup previously crashed. Start the engine manually to retry; saved choices are retained.";
            }
        }
        preferences.edit().remove("engine_starting").remove("loading_plugin").commit();
    }
    public boolean isAutoStartEnabled() { return preferences.getBoolean("auto_start", false); }
    public void setAutoStartEnabled(boolean value) {
        preferences.edit().putBoolean("auto_start",value).remove("recovery_pause").commit();
    }
    public void startAutomatically() {
        if (!isAutoStartEnabled() || preferences.getBoolean("recovery_pause",false)) return;
        org.telegram.messenger.OneGramEngineRecovery.begin(preferences);
        refresh(error -> {
            if (error != null) {
                preferences.edit().remove("engine_starting").commit();
            } else if (isAutoStartEnabled()) changeEngine(true,true,null);
            else preferences.edit().remove("engine_starting").commit();
        });
    }
    public File getPluginsDir() { return pluginsDir; }
    public boolean isEnabled() { return enabled; }
    public String getLastError() { return lastError; }
    public boolean isPluginRequested(String id) { return preferences.getBoolean("enabled_"+id,false); }
    public boolean isPluginActive(String id) {
        Plugin plugin=plugins.get(id);
        return enabled && plugin != null && plugin.enabled;
    }
    public static boolean isPluginEngineAvailable() { return getInstance().enabled; }
    public static void runOnPluginsQueue(Runnable runnable) { Utilities.pluginsQueue.postRunnable(runnable); }
    private static void reply(Result result, String error) {
        if (result != null) AndroidUtilities.runOnUIThread(() -> result.complete(error));
    }
    private static String error(Throwable t) {
        String text=t.getMessage();
        if (text==null) text=t.getClass().getSimpleName();
        return text.length()>2000 ? text.substring(0,2000) : text;
    }
    private synchronized PyObject runtime() {
        if (runtime==null) {
            if (!Python.isStarted()) Python.start(new AndroidPlatform(ApplicationLoader.applicationContext));
            runtime=Python.getInstance().getModule("pluginlab_runtime");
        }
        return runtime;
    }
    public void refresh(Result done) {
        runOnPluginsQueue(() -> {
            try {
                File[] files=pluginsDir.listFiles((dir,name)->name.matches("[A-Za-z][A-Za-z0-9_]{0,63}\\.py"));
                if (files!=null) for (File file:files) readMetadata(file);
                reply(done,null);
            } catch(Throwable t) { lastError=error(t); reply(done,lastError); }
        });
    }
    private Plugin readMetadata(File file) throws Exception {
        JSONObject metadata=new JSONObject(runtime().callAttr("inspect_file",file.getAbsolutePath()).toString());
        String id=metadata.getString("id");
        Plugin plugin=plugins.get(id);
        if (plugin==null) { plugin=new Plugin(id); plugins.put(id,plugin); }
        plugin.name=metadata.optString("name",id); plugin.version=metadata.optString("version","");
        plugin.description=metadata.optString("description",""); plugin.author=metadata.optString("author","");
        if (id.equals("pluginlab_hello") || id.equals("pluginlab_hooks") || id.equals("pluginlab_story_scheduler")) {
            plugin.name=plugin.name.replace("Plugin Lab","OneGram");
            plugin.description=plugin.description.replace("Plugin Lab","OneGram");
            if ("Plugin Lab".equals(plugin.author)) plugin.author="OneGram";
        }
        return plugin;
    }
    public void setEngineEnabled(boolean value, Result done) {
        setAutoStartEnabled(value);
        changeEngine(value,false,done);
    }
    private void changeEngine(boolean value, boolean automatic, Result done) {
        runOnPluginsQueue(() -> {
            if (value && automatic && !isAutoStartEnabled()) { preferences.edit().remove("engine_starting").commit(); reply(done,null); return; }
            try {
                if (!value) {
                    preferences.edit().remove("engine_starting").commit();
                    try {
                        if (sdkStarted) runtime().callAttr("app_event", "app_stop");
                    } finally {
                        enabled=false;
                        try {
                            if (sdkStarted) runtime().callAttr("stop");
                        } finally {
                            for (String id:new ArrayList<>(plugins.keySet())) cleanupPlugin(id);
                            sdkStarted=false;
                        }
                    }
                } else if (!enabled) {
                    org.telegram.messenger.OneGramEngineRecovery.begin(preferences);
                    HiddenApiBypass.addHiddenApiExemptions("");
                    if (!ExteraHook.initialize()) throw new IllegalStateException("Java hook engine failed to initialize");
                    runtime().callAttr("start",pluginsDir.getAbsolutePath());
                    sdkStarted=true; enabled=true;
                    for (Plugin plugin:plugins.values()) {
                        if (preferences.getBoolean("enabled_"+plugin.id,false)) enable(plugin.id,true);
                    }
                    runtime().callAttr("app_event", "app_start");
                }
                preferences.edit().remove("engine_starting").commit();
                reply(done,null);
            } catch(Throwable t) {
                enabled=false; lastError=error(t);
                preferences.edit().remove("engine_starting").commit();
                for (String id:new ArrayList<>(plugins.keySet())) cleanupPlugin(id);
                reply(done,lastError);
            }
        });
    }
    private void enable(String id, boolean value) {
        Plugin plugin=plugins.get(id);
        if (plugin==null) return;
        try {
            preferences.edit().putBoolean("enabled_"+id,value).commit();
            if (value) {
                if (!enabled) throw new IllegalStateException("Start the plugin engine first");
                preferences.edit().putString("loading_plugin",id).commit();
                plugin.enabled=true; plugin.error=null;
                runtime().callAttr("enable",id);
                preferences.edit().putBoolean("enabled_"+id,true).remove("loading_plugin").commit();
            } else {
                plugin.enabled=false;
                if(sdkStarted) runtime().callAttr("disable",id);
                cleanupPlugin(id);
                preferences.edit().putBoolean("enabled_"+id,false).apply();
            }
        } catch(Throwable t) {
            plugin.enabled=false; plugin.error=error(t); lastError=plugin.error;
            cleanupPlugin(id);
            preferences.edit().remove("loading_plugin").commit();
        }
    }
    public void setPluginEnabled(String id, boolean value, Result done) {
        runOnPluginsQueue(() -> {
            if (value) org.telegram.messenger.OneGramEngineRecovery.begin(preferences);
            try { enable(id,value); Plugin p=plugins.get(id); reply(done,p==null?"Plugin not found":p.error); }
            finally { preferences.edit().remove("engine_starting").commit(); }
        });
    }
    public void install(Uri uri, Result done) {
        runOnPluginsQueue(() -> {
            File temporary=new File(ApplicationLoader.getFilesDirFixed(),"pluginlab-import.tmp");
            try {
                long total=0; File[] files=pluginsDir.listFiles();
                if(files!=null) for(File f:files) if(f.isFile()) total+=f.length();
                try(InputStream input=ApplicationLoader.applicationContext.getContentResolver().openInputStream(uri);
                    FileOutputStream output=new FileOutputStream(temporary)) {
                    if(input==null) throw new IllegalArgumentException("Cannot open selected file");
                    byte[] buffer=new byte[8192]; int count, size=0;
                    while((count=input.read(buffer))!=-1) {
                        size+=count;
                        if(size>MAX_FILE) throw new IllegalArgumentException("Plugin exceeds 2 MiB");
                        output.write(buffer,0,count);
                    }
                    if(total+size>MAX_TOTAL) throw new IllegalArgumentException("Installed plugin sources exceed 32 MiB");
                }
                JSONObject metadata=new JSONObject(runtime().callAttr("inspect_file",temporary.getAbsolutePath()).toString());
                String id=metadata.getString("id");
                if(plugins.containsKey(id)) enable(id,false);
                Files.move(temporary.toPath(),new File(pluginsDir,id+".py").toPath(),StandardCopyOption.REPLACE_EXISTING);
                readMetadata(new File(pluginsDir,id+".py"));
                reply(done,null);
            } catch(Throwable t) { reply(done,error(t)); }
            finally { temporary.delete(); }
        });
    }
    public void deletePlugin(String id, Result done) {
        runOnPluginsQueue(() -> {
            try {
                if(!plugins.containsKey(id)) throw new IllegalArgumentException("Unknown plugin");
                enable(id,false);
                Files.deleteIfExists(new File(pluginsDir,id+".py").toPath());
                File pycache=new File(pluginsDir,"__pycache__");
                File[] files=pycache.listFiles((d,n)->n.startsWith(id+"."));
                if(files!=null) for(File f:files) f.delete();
                plugins.remove(id); preferences.edit().remove("enabled_"+id).apply();
                reply(done,null);
            } catch(Throwable t) { reply(done,error(t)); }
        });
    }
    public void cleanupPlugin(String id) {
        Plugin plugin=plugins.get(id); if(plugin!=null) plugin.enabled=false;
        eventHooks.removeIf(h->h.pluginId.equals(id));
        menuItems.removeIf(h->h.pluginId.equals(id));
        List<HookRecord> records=nativeHooks.remove(id);
        if(records!=null) for(HookRecord record:records) record.cleanup();
    }
    public void addEventHook(String id,String name,boolean substring,int priority) {
        if(!isPluginActive(id)) return;
        removeEventHook(id,name); eventHooks.add(new EventHook(id,name,substring,priority));
        eventHooks.sort(Comparator.comparingInt((EventHook h)->h.priority).reversed());
    }
    public void removeEventHook(String id,String name) { eventHooks.removeIf(h->h.pluginId.equals(id)&&h.name.equals(name)); }
    private void addNative(String id,HookRecord record) {
        if(!isPluginActive(id)) { record.cleanup(); return; }
        nativeHooks.computeIfAbsent(id,k->new CopyOnWriteArrayList<>()).add(record);
    }
    public void addXposedHook(String id,XC_MethodHook.Unhook unhook) { addNative(id,new XposedHookRecord(unhook)); }
    public void addXposedHooks(String id,ArrayList<XC_MethodHook.Unhook> hooks) { for(XC_MethodHook.Unhook h:hooks) addXposedHook(id,h); }
    public void addPartialHook(String id,HookHandle handle) { addNative(id,new PartialHookRecord(handle)); }
    private void removeNative(String id,Object criteria) {
        List<HookRecord> hooks=nativeHooks.get(id); if(hooks==null)return;
        for(HookRecord h:hooks) if(h.matches(criteria)) { hooks.remove(h); h.cleanup(); }
    }
    public void removeXposedHook(String id,XC_MethodHook.Unhook hook) { removeNative(id,hook); }
    public void removePartialHook(String id,HookHandle hook) { removeNative(id,hook); }
    private static String value(PyObject data,String key,String fallback) {
        PyObject object=data.callAttr("get",key); return object==null?fallback:object.toString();
    }
    public String addMenuItem(String id,PyObject data) {
        if(!isPluginActive(id))return null;
        String itemId=value(data,"item_id",java.util.UUID.randomUUID().toString());
        menuItems.removeIf(item->item.pluginId.equals(id)&&item.id.equals(itemId));
        menuItems.add(new MenuItem(id,itemId,data));
        menuItems.sort(Comparator.comparingInt((MenuItem item)->item.priority).reversed());
        return itemId;
    }
    public boolean removeMenuItem(String id,String itemId) { return menuItems.removeIf(item->item.pluginId.equals(id)&&item.id.equals(itemId)); }
    public List<MenuItem> getMenuItems(String type) {
        ArrayList<MenuItem> result=new ArrayList<>();
        for(MenuItem item:menuItems) if(isPluginActive(item.pluginId)&&(item.type.equals(type) || (type.equals("main_menu") && item.type.equals("drawer_menu"))))result.add(item);
        return result;
    }
    public interface MenuResult { void complete(List<MenuItem> items,String error); }
    public void visibleMenuItems(String type,Map<String,Object> context,MenuResult done) {
        runOnPluginsQueue(()->{
            ArrayList<MenuItem> result=new ArrayList<>();
            for(MenuItem item:getMenuItems(type)) {
                try {
                    if(item.applies(context))result.add(item);
                }catch(Throwable t){lastError=error(t);}
            }
            AndroidUtilities.runOnUIThread(()->done.complete(result,null));
        });
    }
    public void invokeMenu(MenuItem item,Map<String,Object> context,Result done) {
        runOnPluginsQueue(()->{
            try {
                if(isPluginActive(item.pluginId)&&item.callback!=null &&
                    item.applies(context))
                    runtime().callAttr("menu_callback",item.pluginId,item.callback,context);
                reply(done,null);
            }catch(Throwable t){reply(done,error(t));}
        });
    }
    public void loadPluginSettings(String id) { /* Recomputed whenever settings are opened. */ }
    public void getSettings(String id,TextResult done) {
        runOnPluginsQueue(()->{
            try {String text=runtime().callAttr("settings_json",id).toString(); AndroidUtilities.runOnUIThread(()->done.complete(text,null));}
            catch(Throwable t){String text=error(t);AndroidUtilities.runOnUIThread(()->done.complete(null,text));}
        });
    }
    public void changeSetting(String id,int index,String json,Result done) {
        runOnPluginsQueue(()->{try{runtime().callAttr("change_setting",id,index,json);reply(done,null);}catch(Throwable t){reply(done,error(t));}});
    }
    public void clickSetting(String id,int index,android.view.View view,Result done) {
        runOnPluginsQueue(()->{try{runtime().callAttr("click_setting",id,index,view);reply(done,null);}catch(Throwable t){reply(done,error(t));}});
    }
    public void onAppEvent(String event) {
        if(enabled) runOnPluginsQueue(()->{try{runtime().callAttr("app_event",event);}catch(Throwable t){lastError=error(t);}});
    }
    private Object execute(String name,String method,String field,Object initial,Object... args) {
        if(!enabled)return initial;
        Object value=initial;
        for(EventHook hook:eventHooks) {
            if(!isPluginActive(hook.pluginId) || !(hook.substring?name.contains(hook.name):name.equals(hook.name)))continue;
            try {
                Object[] callArgs=new Object[args.length+2]; callArgs[0]=hook.pluginId;callArgs[1]=method;
                System.arraycopy(args,0,callArgs,2,args.length);
                callArgs[callArgs.length-1]=value;
                PyObject result=runtime().callAttr("invoke",callArgs);
                if(result==null)continue;
                PyObject strategy=result.get("strategy");
                String action=strategy==null?"DEFAULT":strategy.get("value").toString();
                if(action.equals("CANCEL"))return null;
                if(action.equals("MODIFY")||action.equals("MODIFY_FINAL")) {
                    PyObject modified=result.get(field);
                    Object candidate=modified==null?null:modified.toJava(Object.class);
                    boolean compatible=candidate==null ||
                            (initial instanceof SendMessagesHelper.SendMessageParams ? candidate instanceof SendMessagesHelper.SendMessageParams :
                            initial instanceof TLRPC.Updates ? candidate instanceof TLRPC.Updates :
                            initial instanceof TLRPC.Update ? candidate instanceof TLRPC.Update : candidate instanceof TLObject);
                    if(!compatible) throw new IllegalArgumentException("Hook returned an incompatible object type");
                    value=candidate;
                    if(action.equals("MODIFY_FINAL"))break;
                }
            }catch(Throwable t){lastError="Plugin "+hook.pluginId+": "+error(t);}
        }
        return value;
    }
    public TLObject preRequest(int account,TLObject request) {
        return (TLObject)execute(request.getClass().getSimpleName(),"pre_request_hook","request",request,request.getClass().getSimpleName(),account,request);
    }
    public SendMessagesHelper.SendMessageParams sendMessage(int account,SendMessagesHelper.SendMessageParams params) {
        return (SendMessagesHelper.SendMessageParams)execute("send_message_hook","on_send_message_hook","params",params,account,params);
    }
    public TLRPC.Updates updates(int account,TLRPC.Updates updates) {
        return (TLRPC.Updates)execute(updates.getClass().getSimpleName(),"on_updates_hook","updates",updates,updates.getClass().getSimpleName(),account,updates);
    }
    public TLRPC.Update update(int account,TLRPC.Update update) {
        return (TLRPC.Update)execute(update.getClass().getSimpleName(),"on_update_hook","update",update,update.getClass().getSimpleName(),account,update);
    }
    public static class PostRequestResult {
        public final TLObject response; public final TLRPC.TL_error error;
        PostRequestResult(TLObject r,TLRPC.TL_error e){response=r;error=e;}
    }
    public PostRequestResult postRequest(int account,String name,TLObject response,TLRPC.TL_error error) {
        if(!enabled)return new PostRequestResult(response,error);
        for(EventHook hook:eventHooks) {
            if(!isPluginActive(hook.pluginId)||!(hook.substring?name.contains(hook.name):name.equals(hook.name)))continue;
            try {
                PyObject result=runtime().callAttr("invoke",hook.pluginId,"post_request_hook",name,account,response,error);
                if(result==null)continue;
                String action=result.get("strategy").get("value").toString();
                if(action.equals("CANCEL"))return new PostRequestResult(null,null);
                if(action.equals("MODIFY")||action.equals("MODIFY_FINAL")) {
                    PyObject r=result.get("response"),e=result.get("error");
                    response=r==null?null:r.toJava(TLObject.class);error=e==null?null:e.toJava(TLRPC.TL_error.class);
                    if(action.equals("MODIFY_FINAL"))break;
                }
            } catch(Throwable t){lastError="Plugin "+hook.pluginId+": "+error(t);}
        }
        return new PostRequestResult(response,error);
    }
}
