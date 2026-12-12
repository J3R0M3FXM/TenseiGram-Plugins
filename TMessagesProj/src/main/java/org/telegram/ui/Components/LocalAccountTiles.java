package org.telegram.ui.Components;

import android.content.Context;
import android.content.SharedPreferences;
import java.io.File;

/** Device-local presentation, keyed by slot AND Telegram identity to prevent reuse after logout. */
public final class LocalAccountTiles {
    private final Context context;
    private final SharedPreferences prefs;
    public LocalAccountTiles(Context context) {
        this.context=context.getApplicationContext();prefs=this.context.getSharedPreferences("onegram_local_account_tiles",Context.MODE_PRIVATE);
    }
    private String key(int account,long userId,String field){return account+"_"+userId+"_"+field;}
    public String displayName(int account,long userId,String fallback){String value=prefs.getString(key(account,userId,"name"),"");return value==null||value.isEmpty()?fallback:value;}
    public String type(int account,long userId,boolean bot){return bot?"Bot API":prefs.getBoolean(key(account,userId,"userbot"),false)?"Userbot":"Personal";}
    public File photoDirectory(){File dir=new File(context.getFilesDir(),"onegram-account-tiles");if(!dir.exists()&&!dir.mkdirs())throw new IllegalStateException("Local photo folder unavailable");return dir;}
    public String photo(int account,long userId){String value=prefs.getString(key(account,userId,"photo"),null);return value!=null&&new File(value).isFile()?value:null;}
    public void setName(int account,long userId,String value){prefs.edit().putString(key(account,userId,"name"),value.trim()).apply();}
    public void userbot(int account,long userId,boolean value){prefs.edit().putBoolean(key(account,userId,"userbot"),value).apply();}
    public void photo(int account,long userId,String value){String old=photo(account,userId);prefs.edit().putString(key(account,userId,"photo"),value).apply();deleteOwnedPhoto(old,value);}
    public void reset(int account,long userId){String old=photo(account,userId);prefs.edit().remove(key(account,userId,"name")).remove(key(account,userId,"photo")).remove(key(account,userId,"userbot")).apply();deleteOwnedPhoto(old,null);}
    private void deleteOwnedPhoto(String old,String keep){if(old==null||old.equals(keep))return;try{File file=new File(old);if(file.getCanonicalFile().getParentFile().equals(photoDirectory().getCanonicalFile()))file.delete();}catch(Exception ignored){}}
}
