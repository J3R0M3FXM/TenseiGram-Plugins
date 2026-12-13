package org.telegram.ui;

import android.app.DownloadManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.webkit.CookieManager;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import org.telegram.messenger.R;
import org.telegram.ui.Components.glass.GlassTabView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import androidx.webkit.WebViewCompat;
import androidx.webkit.WebViewFeature;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.browser.Browser;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeDescription;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.XWebPolicy;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;

/** The normal mobile X website, in an origin-isolated WebView with a native proprietary footer. */
public class XServiceActivity extends BaseFragment {
    private WebView web;
    private FrameLayout root;
    private ProprietaryFooterView footer;
    private LinearLayout navigation;
    private TextView error;
    private ProgressBar progress;
    private ValueCallback<Uri[]> fileChooser;
    private String mediaScript="";
    private long lastTouch;
    private Uri pendingDownload;
    private static final int X_FILE_REQUEST=5484;

    @Override public ActionBar createActionBar(Context context) {
        ActionBar bar=super.createActionBar(context);bar.setAddToContainer(false);bar.setVisibility(View.GONE);return bar;
    }
    @Override public boolean isLightStatusBar(){return !Theme.isCurrentThemeDark();}
    @Override public View createView(Context context) {
        root=new FrameLayout(context);fragmentView=root;
        web=new WebView(context);
        WebSettings settings=web.getSettings();settings.setJavaScriptEnabled(true);settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(false);settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        if(Build.VERSION.SDK_INT>=26)settings.setSafeBrowsingEnabled(true);
        CookieManager.getInstance().setAcceptCookie(true);
        int dockHeight=56+ProprietaryFooterView.HEIGHT_DP+ProprietaryFooterView.NAVIGATION_HEADROOM_DP;
        FrameLayout.LayoutParams body=LayoutHelper.createFrame(-1,-1);body.topMargin=AndroidUtilities.statusBarHeight;body.bottomMargin=AndroidUtilities.dp(dockHeight);root.addView(web,body);
        error=new TextView(context);error.setText("X could not load. Tap to retry.");error.setGravity(Gravity.CENTER);error.setVisibility(View.GONE);error.setOnClickListener(v->{error.setVisibility(View.GONE);web.reload();});root.addView(error,new FrameLayout.LayoutParams(body));
        progress=new ProgressBar(context,null,android.R.attr.progressBarStyleHorizontal);FrameLayout.LayoutParams loading=LayoutHelper.createFrame(-1,2,Gravity.TOP);loading.topMargin=AndroidUtilities.statusBarHeight;root.addView(progress,loading);
        FrameLayout dock=new FrameLayout(context);
        root.addView(dock,LayoutHelper.createFrame(-1,dockHeight,Gravity.BOTTOM));
        navigation=new LinearLayout(context);navigation.setGravity(Gravity.CENTER_VERTICAL);
        GlassTabView.TabAnimation[] icons={GlassTabView.TabAnimation.CHATS,GlassTabView.TabAnimation.SETTINGS,GlassTabView.TabAnimation.PROFILE,GlassTabView.TabAnimation.X,GlassTabView.TabAnimation.WALLET,GlassTabView.TabAnimation.GIFT};
        int[] labels={R.string.MainTabsChats,R.string.Settings,R.string.MainTabsProfile,R.string.MainTabsX,R.string.MainTabsAdmin,R.string.MainTabsShopfront};
        for(int i=0;i<icons.length;i++){final int index=i;GlassTabView tab=GlassTabView.createMainTab(context,getResourceProvider(),icons[i],labels[i]);tab.setSelected(i==3,false);tab.setOnClickListener(v->selectTab(index));navigation.addView(tab,new LinearLayout.LayoutParams(0,-1,1f));}
        footer=ProprietaryFooterView.addBelowNavigation(dock,navigation,AndroidUtilities.dp(56));
        refreshTheme();
        try(InputStream input=context.getAssets().open("onegram-x-media.js");ByteArrayOutputStream output=new ByteArrayOutputStream()){
            byte[] buffer=new byte[8192];int count;while((count=input.read(buffer))!=-1)output.write(buffer,0,count);mediaScript=output.toString("UTF-8");
        }catch(Exception exception){FileLog.e(exception);}
        if(WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)){
            WebViewCompat.addDocumentStartJavaScript(web,mediaScript,new HashSet<>(Arrays.asList("https://x.com","https://*.x.com","https://twitter.com","https://*.twitter.com")));
        }
        web.setOnTouchListener((view,event)->{if(event.getActionMasked()==MotionEvent.ACTION_DOWN||event.getActionMasked()==MotionEvent.ACTION_UP)lastTouch=SystemClock.uptimeMillis();return false;});
        web.setWebViewClient(new WebViewClient(){
            @Override public boolean shouldOverrideUrlLoading(WebView view,WebResourceRequest request){return route(request.getUrl(),request.isForMainFrame(),request.hasGesture());}
            @Override public boolean shouldOverrideUrlLoading(WebView view,String url){return route(Uri.parse(url),true,SystemClock.uptimeMillis()-lastTouch<1500);}
            @Override public void onPageStarted(WebView view,String url,android.graphics.Bitmap favicon){error.setVisibility(View.GONE);progress.setVisibility(View.VISIBLE);}
            @Override public void onPageFinished(WebView view,String url){if(XWebPolicy.isXPage(url))view.evaluateJavascript(mediaScript,null);progress.setVisibility(View.GONE);}
            @Override public void onReceivedError(WebView view,WebResourceRequest request,WebResourceError failure){if(request.isForMainFrame()){error.setVisibility(View.VISIBLE);progress.setVisibility(View.GONE);}}
        });
        web.setWebChromeClient(new WebChromeClient(){
            @Override public void onProgressChanged(WebView view,int value){progress.setProgress(value);progress.setVisibility(value<100?View.VISIBLE:View.GONE);}
            @Override public boolean onShowFileChooser(WebView view,ValueCallback<Uri[]> callback,FileChooserParams params){
                if(fileChooser!=null)fileChooser.onReceiveValue(null);fileChooser=callback;
                try{startActivityForResult(params.createIntent(),X_FILE_REQUEST);}catch(Exception failure){fileChooser.onReceiveValue(null);fileChooser=null;}return true;
            }
        });
        web.loadUrl("https://x.com/home");return root;
    }
    private boolean route(Uri uri,boolean mainFrame,boolean gesture){
        if("onegram-x-download".equals(uri.getScheme())){
            if(mainFrame&&gesture&&SystemClock.uptimeMillis()-lastTouch<2000&&XWebPolicy.isXPage(web.getUrl()))download(uri);
            return true;
        }
        if(!mainFrame)return false;
        if(XWebPolicy.isXPage(uri.toString()))return false;
        if("https".equals(uri.getScheme())||"http".equals(uri.getScheme()))Browser.openUrl(getParentActivity(),uri);
        return true;
    }
    private void download(Uri action){
        String url=action.getQueryParameter("url"),username=action.getQueryParameter("username"),postId=action.getQueryParameter("postId");
        int mediaIndex,mediaCount;
        try{mediaIndex=Integer.parseInt(action.getQueryParameter("mediaIndex"));mediaCount=Integer.parseInt(action.getQueryParameter("mediaCount"));}catch(Exception invalid){return;}
        if(!XWebPolicy.hasPostId(postId)||mediaCount<1||mediaCount>100||mediaIndex<0||mediaIndex>=mediaCount)return;
        if(!XWebPolicy.isMedia(url))return;
        if(!XWebPolicy.hasAuthor(username)){Toast.makeText(getContext(),"The X author is still loading. Try again shortly.",Toast.LENGTH_SHORT).show();return;}
        if(Build.VERSION.SDK_INT<29 && getContext().checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)!=android.content.pm.PackageManager.PERMISSION_GRANTED){
            pendingDownload=action;
            getParentActivity().requestPermissions(new String[]{android.Manifest.permission.WRITE_EXTERNAL_STORAGE},5485);return;
        }
        try{
            Uri uri=Uri.parse(url);String extension="video.twimg.com".equals(uri.getHost())?"mp4":uri.getQueryParameter("format");
            if(extension==null){String path=uri.getPath();int dot=path.lastIndexOf('.');extension=dot>=0?path.substring(dot+1):"jpg";}
            extension=extension.toLowerCase(Locale.ROOT);if(!Arrays.asList("mp4","jpg","jpeg","png","webp","gif").contains(extension))extension="jpg";
            String filename=XWebPolicy.fileName(username,postId,mediaIndex,mediaCount,extension);
            DownloadManager.Request request=new DownloadManager.Request(uri);request.setTitle(filename);request.setDescription("X media");
            request.setMimeType("mp4".equals(extension)?"video/mp4":"image/"+("jpg".equals(extension)?"jpeg":extension));
            request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS,filename);
            request.addRequestHeader("User-Agent",web.getSettings().getUserAgentString());
            String cookies=CookieManager.getInstance().getCookie(url);if(cookies!=null&&!cookies.isEmpty())request.addRequestHeader("Cookie",cookies);
            ((DownloadManager)getContext().getSystemService(Context.DOWNLOAD_SERVICE)).enqueue(request);
            Toast.makeText(getContext(),"Downloading "+filename,Toast.LENGTH_SHORT).show();
        }catch(Exception failure){FileLog.e(failure);Toast.makeText(getContext(),"The media could not be downloaded.",Toast.LENGTH_SHORT).show();}
    }
    private void selectTab(int index){
        if(index==3)return;
        if(index>=4){Bundle args=new Bundle();args.putString(PrimeServiceActivity.ARG_MODE,index==4?PrimeServiceActivity.MODE_ADMIN:PrimeServiceActivity.MODE_SHOP);presentFragment(new PrimeServiceActivity(args),true);return;}
        if(getParentActivity() instanceof LaunchActivity){
            for(BaseFragment fragment:((LaunchActivity)getParentActivity()).getActionBarLayout().getFragmentStack()){
                if(fragment instanceof MainTabsActivity){MainTabsActivity main=(MainTabsActivity)fragment;finishFragment();AndroidUtilities.runOnUIThread(()->main.selectMainTabFromService(index),220);return;}
            }
        }
        finishFragment();
    }
    private void refreshTheme(){
        int surface=getThemedColor(Theme.key_windowBackgroundWhite),text=getThemedColor(Theme.key_dialogTextBlack);
        if(root!=null)root.setBackgroundColor(surface);
        if(navigation!=null){navigation.setBackgroundColor(surface);for(int i=0;i<navigation.getChildCount();i++)((GlassTabView)navigation.getChildAt(i)).updateColorsLottie();}
        if(error!=null){error.setTextColor(text);error.setBackgroundColor(surface);}
        if(footer!=null)footer.setThemeColors(surface,text,Theme.isCurrentThemeDark());
    }
    @Override public ArrayList<ThemeDescription> getThemeDescriptions(){ArrayList<ThemeDescription> values=super.getThemeDescriptions();ThemeDescription.ThemeDescriptionDelegate refresh=this::refreshTheme;for(int key:new int[]{Theme.key_windowBackgroundWhite,Theme.key_dialogTextBlack,Theme.key_glass_tabSelected,Theme.key_glass_tabUnselected,Theme.key_glass_tabSelectedText})values.add(new ThemeDescription(null,0,null,null,null,refresh,key));return values;}
    @Override public void onRequestPermissionsResultFragment(int request,String[] permissions,int[] results){
        super.onRequestPermissionsResultFragment(request,permissions,results);
        if(request==5485){Uri action=pendingDownload;pendingDownload=null;if(results.length>0&&results[0]==android.content.pm.PackageManager.PERMISSION_GRANTED&&action!=null)download(action);}
    }
    @Override public void onActivityResultFragment(int request,int result,Intent data){super.onActivityResultFragment(request,result,data);if(request==X_FILE_REQUEST&&fileChooser!=null){fileChooser.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(result,data));fileChooser=null;}}
    @Override public boolean onBackPressed(boolean invoked){if(web!=null&&web.canGoBack()){if(invoked)web.goBack();return false;}return super.onBackPressed(invoked);}
    @Override public void onPause(){super.onPause();if(web!=null)web.onPause();CookieManager.getInstance().flush();}
    @Override public void onResume(){super.onResume();if(web!=null)web.onResume();refreshTheme();}
    @Override public void onFragmentDestroy(){if(fileChooser!=null){fileChooser.onReceiveValue(null);fileChooser=null;}if(web!=null){web.stopLoading();AndroidUtilities.removeFromParent(web);web.destroy();web=null;}super.onFragmentDestroy();}
}
