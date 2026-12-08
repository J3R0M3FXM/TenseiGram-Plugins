package org.telegram.ui;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;
import com.exteragram.messenger.plugins.Plugin;
import com.exteragram.messenger.plugins.PluginsController;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;

/** Compact plugin manager. Importing parses metadata; code runs only on enable. */
public final class TenseiPluginsActivity extends BaseFragment {
    private static final int IMPORT_PLUGIN = 6021;
    private final PluginsController controller=PluginsController.getInstance();
    private LinearLayout content;
    private boolean busy;
    private final String settingsId;
    public TenseiPluginsActivity(){this(null);}
    public TenseiPluginsActivity(String settingsId){this.settingsId=settingsId;}
    @Override public View createView(Context context){
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setTitle(settingsId==null?"Plugins":"Plugin settings");
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick(){
            @Override public void onItemClick(int id){if(id==-1)finishFragment();}
        });
        FrameLayout root=new FrameLayout(context);
        root.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundGray));
        ScrollView scroll=new ScrollView(context);scroll.setFillViewport(true);
        content=new LinearLayout(context);content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16),dp(12),dp(16),dp(24));
        scroll.addView(content,new ScrollView.LayoutParams(-1,-2));
        root.addView(scroll,LayoutHelper.createFrame(-1,-1));
        fragmentView=root;
        if(settingsId==null){render();controller.refresh(this::complete);}else loadSettings();
        return root;
    }
    private int dp(int value){return AndroidUtilities.dp(value);}
    private TextView label(String text,int size){
        TextView view=new TextView(getContext());view.setText(text);view.setTextSize(size);
        view.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
        view.setPadding(dp(12),dp(10),dp(12),dp(10));
        content.addView(view,LayoutHelper.createLinear(-1,-2));return view;
    }
    private TextView button(String text,View.OnClickListener click){
        TextView view=label(text,16);view.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlueText));
        view.setBackground(Theme.createSelectorDrawable(Theme.getColor(Theme.key_listSelector),2));
        view.setOnClickListener(v->{if(!busy)click.onClick(v);});return view;
    }
    private void message(String text){
        if(getParentActivity()==null)return;
        showDialog(new AlertDialog.Builder(getParentActivity()).setTitle("Plugin Lab").setMessage(text).setPositiveButton("OK",null).create());
    }
    private void complete(String error){busy=false;if(content==null||getParentActivity()==null)return;if(settingsId==null)render();if(error!=null)message(error);}
    private void render(){
        if(content==null||getParentActivity()==null)return;content.removeAllViews();
        label("Start the engine each time you open the app. Installed files and plugin preferences are retained.",14);
        Switch engine=new Switch(getContext());engine.setText("Plugin engine • this session");
        engine.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
        engine.setChecked(controller.isEnabled());engine.setPadding(dp(12),dp(12),dp(12),dp(12));
        engine.setOnCheckedChangeListener((v,on)->{if(busy)return;busy=true;controller.setEngineEnabled(on,this::complete);});
        content.addView(engine,LayoutHelper.createLinear(-1,-2));
        button("Import .plugin or .py file",v->{
            Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT);intent.setType("*/*");intent.addCategory(Intent.CATEGORY_OPENABLE);
            try{startActivityForResult(intent,IMPORT_PLUGIN);}catch(Exception e){message("No document picker is available.");}
        });
        if(!controller.getLastError().isEmpty())label(controller.getLastError(),13);
        ArrayList<Plugin> plugins=new ArrayList<>(controller.plugins.values());plugins.sort(Comparator.comparing(p->p.name));
        if(plugins.isEmpty())label("No plugins installed. Import a plugin, then enable it individually.",15);
        for(Plugin plugin:plugins){
            label(plugin.name+"  "+plugin.version,18);
            if(!plugin.description.isEmpty())label(plugin.description,14);
            if(!plugin.author.isEmpty())label(plugin.author,13);
            if(plugin.error!=null)label(plugin.error,13);
            Switch toggle=new Switch(getContext());toggle.setText("Enabled");toggle.setChecked(plugin.enabled);
            toggle.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));toggle.setEnabled(controller.isEnabled());
            toggle.setPadding(dp(12),dp(8),dp(12),dp(8));
            toggle.setOnCheckedChangeListener((v,on)->{if(busy)return;busy=true;controller.setPluginEnabled(plugin.id,on,this::complete);});
            content.addView(toggle,LayoutHelper.createLinear(-1,-2));
            if(plugin.enabled)button("Settings",v->presentFragment(new TenseiPluginsActivity(plugin.id)));
            button("Remove",v->showDialog(new AlertDialog.Builder(getParentActivity()).setTitle("Remove "+plugin.name+"?")
                    .setMessage("The plugin will be disabled and its source removed.")
                    .setPositiveButton("Remove",(dialog,which)->{busy=true;controller.deletePlugin(plugin.id,this::complete);})
                    .setNegativeButton("Cancel",null).create()));
        }
        label("Based on exteraGram's plugin SDK. This independent experimental port does not yet implement the catalog, Elyx engine, or all app-specific interfaces.",13);
        button("exteraGram source and license",v->org.telegram.messenger.browser.Browser.openUrl(getParentActivity(),"https://github.com/exteraSquad/exteraGram"));
        label("Plugin sources: 2 MiB per file, 32 MiB combined. Python packages are bundled with the app; plugins cannot request automatic package downloads.",13);
    }
    @Override public void onActivityResultFragment(int requestCode,int resultCode,Intent data){
        if(getParentActivity()==null||requestCode!=IMPORT_PLUGIN||resultCode!=Activity.RESULT_OK||data==null||data.getData()==null)return;
        android.net.Uri uri=data.getData();
        showDialog(new AlertDialog.Builder(getParentActivity()).setTitle("Import plugin?")
                .setMessage("Plugins run inside this client and can access messages and account data. Only enable code you trust. Importing keeps it disabled until you choose to enable it.")
                .setPositiveButton("Import",(dialog,which)->{busy=true;controller.install(uri,this::complete);})
                .setNegativeButton("Cancel",null).create());
    }
    private void loadSettings(){
        controller.getSettings(settingsId,(text,error)->{
            if(getParentActivity()==null)return;
            if(error!=null){message(error);return;}if(content==null)return;content.removeAllViews();
            try{
                JSONArray rows=new JSONArray(text);
                if(rows.length()==0)label("This plugin has no settings.",15);
                for(int i=0;i<rows.length();i++)renderSetting(rows.getJSONObject(i));
            }catch(Exception e){message("Could not display plugin settings.");}
        });
    }
    private void renderSetting(JSONObject row)throws Exception{
        String type=row.getString("type"),text=row.optString("text","");int index=row.getInt("index");
        switch(type){
            case "header": label(text,18);break;
            case "divider": View line=new View(getContext());line.setBackgroundColor(Theme.getColor(Theme.key_divider));content.addView(line,LayoutHelper.createLinear(-1,1));break;
            case "switch":
                Switch toggle=new Switch(getContext());toggle.setText(text);toggle.setChecked(row.optBoolean("value",false));
                toggle.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));toggle.setPadding(dp(12),dp(10),dp(12),dp(10));
                toggle.setOnCheckedChangeListener((v,on)->controller.changeSetting(settingsId,index,Boolean.toString(on),this::settingDone));
                content.addView(toggle,LayoutHelper.createLinear(-1,-2));break;
            case "selector":
                JSONArray items=row.optJSONArray("items");if(items==null)break;
                String[] names=new String[items.length()];for(int j=0;j<names.length;j++)names[j]=items.getString(j);
                int selected=row.optInt("value",0);
                button(text+": "+(selected>=0&&selected<names.length?names[selected]:""),v->showDialog(new AlertDialog.Builder(getParentActivity())
                        .setTitle(text).setItems(names,(d,which)->controller.changeSetting(settingsId,index,Integer.toString(which),this::settingDone)).create()));break;
            case "input":case "edit_text":
                button(text+": "+row.optString("value",""),v->{
                    EditText input=new EditText(getContext());input.setText(row.optString("value",""));
                    showDialog(new AlertDialog.Builder(getParentActivity()).setTitle(text).setView(input)
                            .setPositiveButton("Save",(d,w)->controller.changeSetting(settingsId,index,JSONObject.quote(input.getText().toString()),this::settingDone))
                            .setNegativeButton("Cancel",null).create());
                });break;
            case "text":button(text,v->controller.clickSetting(settingsId,index,v,this::settingDone));break;
            default:label("This plugin uses a custom settings view that is not supported yet.",14);
        }
        String subtext=row.optString("subtext","");if(!subtext.isEmpty())label(subtext,13);
    }
    private void settingDone(String error){if(error!=null)message(error);else loadSettings();}
}
