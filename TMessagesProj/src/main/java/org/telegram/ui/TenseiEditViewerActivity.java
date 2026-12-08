package org.telegram.ui;

import android.content.Context;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import org.telegram.messenger.*;
import org.telegram.ui.ActionBar.*;
import org.telegram.ui.Components.LayoutHelper;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;

public class TenseiEditViewerActivity extends BaseFragment {
    private final long dialogId;
    private final int mid, editDate;
    private final String current;
    private LinearLayout column;
    public TenseiEditViewerActivity(int account,long dialog,int message,String text,int date) {
        setCurrentAccount(account);dialogId=dialog;mid=message;current=text;editDate=date;
    }
    @Override
    public View createView(Context context) {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setAllowOverlayTitle(true);
        actionBar.setTitle("MESSAGE EDIT HISTORY");
        actionBar.createMenu().addItem(1,R.drawable.msg_info).setContentDescription("About Message Edit History");
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override public void onItemClick(int id) {
                if(id==-1) finishFragment();
                else if(id==1 && getParentActivity()!=null) {
                    showDialog(new AlertDialog.Builder(getParentActivity())
                            .setTitle("Message Edit History")
                            .setMessage("Saves text and caption revisions locally when this app receives an edit and already has the previous version. Versions this client never received cannot be recovered. The plugin engine is not required.\n\n"
                                    + "Timestamps show the original message or edit time in your local time zone. An original is labeled only when it was captured before any edit; other earlier text is labeled as a saved revision.\n\n"
                                    + "Storage limits per account: 8 revisions per message, 256 messages and 2 MiB of saved history, plus database overhead. The earliest saved version is kept while newer intermediate revisions may be removed; oldest message histories are removed at the overall limits.\n\n"
                                    + "Each revision saves up to 2,048 characters. Longer text is marked as truncated. Media files are not copied.")
                            .setPositiveButton(LocaleController.getString(R.string.OK),null).create());
                }
            }
        });
        FrameLayout root=new FrameLayout(context);
        root.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundGray));
        ScrollView scroll=new ScrollView(context);
        root.addView(scroll,LayoutHelper.createFrame(-1,-1));
        column=new LinearLayout(context);column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(AndroidUtilities.dp(14),AndroidUtilities.dp(14),AndroidUtilities.dp(14),AndroidUtilities.dp(14));
        scroll.addView(column,new FrameLayout.LayoutParams(-1,-2));
        notice(context,"Loading Saved Revisions…");
        fragmentView=root;
        final LinearLayout target=column;
        final MessagesStorage storage=MessagesStorage.getInstance(currentAccount);
        storage.getStorageQueue().postRunnable(() -> {
            ArrayList<TenseiEditHistoryData.Revision> revisions=TenseiEditHistory.get(storage.getDatabase(),dialogId,mid);
            AndroidUtilities.runOnUIThread(() -> {
                if(fragmentView!=root || column!=target) return;
                render(context,revisions);
            });
        });
        return root;
    }
    private void render(Context context,ArrayList<TenseiEditHistoryData.Revision> revisions) {
        column.removeAllViews();
        boolean hasEarlier=revisions.size()>1;
        TenseiEditHistoryData.append(revisions,TenseiEditHistoryData.revision(current,editDate,false));
        if(!hasEarlier) notice(context,"No Earlier Version Saved");
        for(int i=0;i<revisions.size();i++) {
            TenseiEditHistoryData.Revision revision=revisions.get(i);
            LinearLayout card=new LinearLayout(context);card.setOrientation(LinearLayout.VERTICAL);
            card.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
            card.setPadding(AndroidUtilities.dp(16),AndroidUtilities.dp(12),AndroidUtilities.dp(16),AndroidUtilities.dp(12));
            boolean last=i==revisions.size()-1;
            String label=last?"Current Message":revision.original?"Original Message":"Saved Revision "+(i+1);
            if(revision.date>0) label+=" · "+DateFormat.getDateTimeInstance(DateFormat.MEDIUM,DateFormat.SHORT).format(new Date((long)revision.date*1000));
            TextView title=new TextView(context);title.setText(label);title.setTextSize(12);
            title.setTypeface(AndroidUtilities.bold());title.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlueHeader));card.addView(title);
            TextView text=new TextView(context);text.setText(revision.text.isEmpty()?"(Empty Text or Caption)":revision.text);
            text.setTextSize(15);text.setTextIsSelectable(true);text.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
            text.setPadding(0,AndroidUtilities.dp(6),0,0);card.addView(text);
            if(revision.truncated) {
                TextView truncation=new TextView(context);truncation.setText("Text Truncated · 2,048-Character Limit");
                truncation.setTextSize(12);truncation.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText));card.addView(truncation);
            }
            LinearLayout.LayoutParams params=LayoutHelper.createLinear(-1,-2);params.bottomMargin=AndroidUtilities.dp(10);column.addView(card,params);
        }
    }
    private void notice(Context context,String text) {
        TextView view=new TextView(context);view.setText(text);view.setTextSize(13);
        view.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText));
        view.setPadding(0,0,0,AndroidUtilities.dp(12));column.addView(view,LayoutHelper.createLinear(-1,-2));
    }
    @Override public void onFragmentDestroy() { super.onFragmentDestroy();column=null; }
}
