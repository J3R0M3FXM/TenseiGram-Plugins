package com.exteragram.messenger.plugins;

import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.AlertDialog;
import java.util.HashMap;
import java.util.Map;
import java.util.ArrayList;

/** Routes plugin actions through their actual chat/profile/message context. */
public final class PluginMenus {
    public static final int ACTION_ID=901701;
    public static boolean has(String type){return !PluginsController.getInstance().getMenuItems(type).isEmpty();}
    public static Map<String,Object> context(BaseFragment fragment){
        HashMap<String,Object> map=new HashMap<>();
        map.put("fragment",fragment);map.put("account",fragment.getCurrentAccount());map.put("context",fragment.getParentActivity());
        return map;
    }
    public static void show(BaseFragment fragment,String type,Map<String,Object> context){
        PluginsController controller=PluginsController.getInstance();
        controller.visibleMenuItems(type,context,(items,error)->{
            if(fragment.getParentActivity()==null)return;
            if(error!=null||items.isEmpty()){
                fragment.showDialog(new AlertDialog.Builder(fragment.getParentActivity()).setTitle("Plugin actions")
                        .setMessage(error==null?"No plugin actions are available here.":error).setPositiveButton("OK",null).create());return;
            }
            String[] names=new String[items.size()];for(int i=0;i<names.length;i++)names[i]=items.get(i).text;
            fragment.showDialog(new AlertDialog.Builder(fragment.getParentActivity()).setTitle("Plugin actions").setItems(names,(d,which)->
                    controller.invokeMenu(items.get(which),context,problem->{
                        if(problem!=null&&fragment.getParentActivity()!=null)fragment.showDialog(new AlertDialog.Builder(fragment.getParentActivity())
                                .setTitle("Plugin error").setMessage(problem).setPositiveButton("OK",null).create());
                    })).create());
        });
    }
}
