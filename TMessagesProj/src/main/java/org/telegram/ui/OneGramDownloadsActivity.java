package org.telegram.ui;

import android.content.Context;
import android.view.View;
import android.widget.*;
import org.telegram.messenger.*;
import org.telegram.ui.ActionBar.*;
import org.telegram.ui.Components.*;
import java.util.*;

/** Account-scoped native inventory and individual/bulk transfer controls. */
public final class OneGramDownloadsActivity extends BaseFragment {
    public OneGramDownloadsActivity() { super(); }
    public OneGramDownloadsActivity(int account) { super(); setCurrentAccount(account); }
    private LinearLayout rows;
    private ScrollView scroll;
    private long owner;
    private boolean visible;
    private final Runnable refresh = new Runnable() { public void run() {
        if (!visible) return;
        render(); AndroidUtilities.runOnUIThread(this, 1000);
    }};
    @Override public View createView(Context context) {
        owner = UserConfig.getInstance(currentAccount).getClientUserId();
        actionBar.setTitle("Downloads"); actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() { public void onItemClick(int id) { if (id == -1) finishFragment(); }});
        LinearLayout root = new LinearLayout(context); root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
        LinearLayout controls = new LinearLayout(context);
        String[] labels = {"Pause All", "Resume All", "Cancel All"};
        for (int i = 0; i < labels.length; i++) {
            final int action = i;
            TextView button = text(labels[i], 14); button.setGravity(android.view.Gravity.CENTER); button.setPadding(0, AndroidUtilities.dp(16), 0, AndroidUtilities.dp(16));
            controls.addView(button, new LinearLayout.LayoutParams(0, -2, 1));
            button.setOnClickListener(v -> {
                if (!valid()) return;
                if (action == 2) showDialog(new AlertDialog.Builder(getParentActivity()).setTitle("Cancel All Downloads?").setMessage("Stop pending downloads and remove their partial files. Completed files are kept.").setPositiveButton("Cancel All", (d,w) -> { if(valid()) { OneGramDownloads.bulk(currentAccount, action); render(); } }).setNegativeButton("Keep Downloads", null).create());
                else { OneGramDownloads.bulk(currentAccount, action); render(); }
            });
        }
        root.addView(controls);
        TextView hint=text("Tap An Item For Download Controls Or Save To Folder",13);hint.setPadding(AndroidUtilities.dp(16),AndroidUtilities.dp(8),AndroidUtilities.dp(16),AndroidUtilities.dp(8));root.addView(hint);
        scroll = new ScrollView(context); rows = new LinearLayout(context); rows.setOrientation(LinearLayout.VERTICAL); scroll.addView(rows); root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        fragmentView = root; render(); return root;
    }
    private boolean valid() { return UserConfig.getInstance(currentAccount).isClientActivated() && UserConfig.getInstance(currentAccount).getClientUserId()==owner; }
    private TextView text(String value, int size) { TextView t=new TextView(getContext());t.setText(value);t.setTextSize(size);t.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));return t; }
    private void render() {
        if (rows == null) return;
        int offset=scroll.getScrollY();rows.removeAllViews();
        if (!valid()) { rows.addView(text("This Account Is Signed Out",16)); return; }
        ArrayList<MessageObject> list=OneGramDownloads.list(currentAccount);
        if (list.isEmpty()) { TextView empty=text("No Tracked Downloads Yet",16);empty.setPadding(24,24,24,24);rows.addView(empty); }
        for (int section=0; section<2; section++) {
            boolean header=false;
            for (MessageObject m:list) {
                boolean complete=OneGramDownloads.complete(currentAccount,m);
                if(complete)OneGramDownloads.markComplete(currentAccount,m);
                boolean pending=OneGramDownloads.pending(currentAccount,m);if((!pending)!=(section==1))continue;
                if(!header){TextView h=text(section==0?"Ongoing And Paused":"Downloaded",15);h.setPadding(20,20,20,8);rows.addView(h);header=true;}
                String name=m.getDocument()!=null?FileLoader.getDocumentFileName(m.getDocument()):"Photo "+m.getId();
                if(name==null||name.isEmpty())name=m.isVideo()?"Video":"File";
                String state=complete?"Downloaded":!pending?"File No Longer On Device":OneGramDownloads.loading(currentAccount,m)?"Downloading":"Paused Or Stopped";
                long[] progress=ImageLoader.getInstance().getFileProgressSizes(OneGramDownloads.fileName(m));
                if(!complete&&progress!=null&&progress[1]>0)state+=" · "+Math.min(100,progress[0]*100/progress[1])+"%";
                TextView row=text(name+"\n"+state,15);row.setPadding(20,16,20,16);rows.addView(row,new LinearLayout.LayoutParams(-1,-2));row.setOnClickListener(v->options(m));
            }
        }
        scroll.post(()->scroll.scrollTo(0,offset));
    }
    private void options(MessageObject m) {
        if(!valid())return;
        boolean complete=OneGramDownloads.complete(currentAccount,m),active=OneGramDownloads.loading(currentAccount,m);
        ArrayList<CharSequence> labels=new ArrayList<>();ArrayList<Runnable> actions=new ArrayList<>();
        if(OneGramDownloads.pending(currentAccount,m)){labels.add(active?"Pause":"Resume");actions.add(()->{if(active)OneGramDownloads.pause(currentAccount,m);else OneGramDownloads.resume(currentAccount,m);render();});
            labels.add("Cancel Download");actions.add(()->{OneGramDownloads.cancel(currentAccount,m);render();});}
        if(!complete && !OneGramDownloads.pending(currentAccount,m)){labels.add("Download Again");actions.add(()->{OneGramDownloads.resume(currentAccount,m);render();});}
        if(OneGramMediaExport.canOffer(currentAccount,m)){labels.add("Save To Folder");actions.add(()->new OneGramMediaExport(this).start(currentAccount,Collections.singletonList(m)));}
        if(complete){labels.add("Open");actions.add(()->{
            if(m.isPhoto()||m.isVideo()||m.canPreviewDocument()) {PhotoViewer.getInstance().setParentActivity(this);ArrayList<MessageObject> media=new ArrayList<>();media.add(m);PhotoViewer.getInstance().openPhoto(media,0,0,0,0,new PhotoViewer.EmptyPhotoViewerProvider());}
            else AndroidUtilities.openDocument(m,getParentActivity(),this);
        });}
        showDialog(new AlertDialog.Builder(getParentActivity()).setTitle("Download Actions").setItems(labels.toArray(new CharSequence[0]),(d,w)->{if(valid())actions.get(w).run();}).create());
    }
    @Override public void onResume(){super.onResume();visible=true;AndroidUtilities.cancelRunOnUIThread(refresh);AndroidUtilities.runOnUIThread(refresh);}
    @Override public void onPause(){super.onPause();visible=false;AndroidUtilities.cancelRunOnUIThread(refresh);}
    @Override public void onFragmentDestroy(){visible=false;AndroidUtilities.cancelRunOnUIThread(refresh);super.onFragmentDestroy();}
}
