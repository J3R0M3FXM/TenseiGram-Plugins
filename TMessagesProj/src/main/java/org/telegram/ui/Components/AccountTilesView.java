package org.telegram.ui.Components;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.os.Build;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

/** Two columns, at most two rows; account data and photo loading stay with the host. */
public final class AccountTilesView extends LinearLayout {
    public static final int PAGE_SIZE = 4, TILE_HEIGHT_DP = 88, PHOTO_WIDTH_DP = 72;
    public static final class Account {
        public final int index;
        public final long userId;
        public final String name, type;
        public Account(int index, long userId, String name, String type) {
            this.index=index; this.userId=userId; this.name=name; this.type=type;
        }
    }
    public interface Delegate {
        View photo(Account account);
        void select(Account account);
        void edit(Account account);
    }
    private final Delegate delegate;
    private final ArrayList<Account> accounts = new ArrayList<>();
    private int page, textColor=0xff17212b, mutedColor=0xff526171, surfaceColor=0xfff3f5f7, borderColor=0xffd7dfe7, accentColor=0xff2aabee;
    private float downX, downY;
    private boolean swiping;

    public AccountTilesView(Context context, Delegate delegate) {
        super(context); this.delegate=delegate;
        setOrientation(VERTICAL); setPadding(dp(12),dp(4),dp(12),dp(10));
    }
    private int dp(float value) { return Math.round(value*getResources().getDisplayMetrics().density); }
    public int getPage() { return page; }
    public int getPageCount() { return (accounts.size()+PAGE_SIZE-1)/PAGE_SIZE; }
    public void setAccounts(List<Account> values) {
        accounts.clear(); accounts.addAll(values);
        page=Math.min(page,Math.max(0,getPageCount()-1)); render();
    }
    public void setColors(int text, int muted, int surface, int border, int accent) {
        if(textColor==text&&mutedColor==muted&&surfaceColor==surface&&borderColor==border&&accentColor==accent)return;
        textColor=text; mutedColor=muted; surfaceColor=surface; borderColor=border; accentColor=accent; render();
    }
    public void showPage(int value) {
        int next=Math.max(0,Math.min(value,getPageCount()-1));
        if(page!=next){page=next;render();announceForAccessibility("Account page "+(page+1)+" of "+getPageCount());}
    }
    private TextView label(String value, float size, int color, boolean bold) {
        TextView text=new TextView(getContext()); text.setText(value); text.setTextSize(size);text.setTextColor(color);
        text.setTypeface(Typeface.create("sans-serif",bold?Typeface.BOLD:Typeface.NORMAL));
        text.setIncludeFontPadding(false);text.setEllipsize(TextUtils.TruncateAt.END);return text;
    }
    private void render() {
        removeAllViews();
        int start=page*PAGE_SIZE, end=Math.min(start+PAGE_SIZE,accounts.size());
        for(int offset=start;offset<start+Math.min(2,(accounts.size()+1)/2)*2;offset+=2){
            LinearLayout row=new LinearLayout(getContext());row.setOrientation(HORIZONTAL);
            LayoutParams rowParams=new LayoutParams(-1,dp(TILE_HEIGHT_DP));if(offset>start)rowParams.topMargin=dp(8);addView(row,rowParams);
            for(int column=0;column<2;column++){
                LayoutParams tileParams=new LayoutParams(0,-1,1);if(column==1)tileParams.leftMargin=dp(8);
                int index=offset+column;
                if(index>=end){View spacer=new View(getContext());row.addView(spacer,tileParams);continue;}
                Account account=accounts.get(index);
                LinearLayout tile=new LinearLayout(getContext());tile.setOrientation(HORIZONTAL);
                tile.setFocusable(true);tile.setTag(account);tile.setContentDescription(account.name+", ID "+account.userId+", "+account.type+". Hold to edit locally.");
                GradientDrawable background=new GradientDrawable();background.setColor(surfaceColor);background.setCornerRadius(dp(10));background.setStroke(dp(1),borderColor);
                tile.setBackground(background);tile.setClipToOutline(true);
                View photo=delegate.photo(account);tile.addView(photo,new LayoutParams(dp(PHOTO_WIDTH_DP),-1));
                LinearLayout info=new LinearLayout(getContext());info.setOrientation(VERTICAL);info.setGravity(Gravity.CENTER_VERTICAL);
                info.setPadding(dp(7),dp(6),dp(5),dp(6));tile.addView(info,new LayoutParams(0,-1,1));
                TextView name=label(account.name,13,textColor,true);name.setMaxLines(2);info.addView(name,new LayoutParams(-1,-2));
                TextView id=label("ID: "+account.userId,10,mutedColor,false);id.setSingleLine(true);id.setHorizontallyScrolling(false);if(Build.VERSION.SDK_INT>=26)id.setAutoSizeTextTypeUniformWithConfiguration(7,10,1,TypedValue.COMPLEX_UNIT_SP);LayoutParams idParams=new LayoutParams(-1,-2);idParams.topMargin=dp(4);info.addView(id,idParams);
                TextView type=label(account.type,11,accentColor,false);type.setSingleLine(true);LayoutParams typeParams=new LayoutParams(-1,-2);typeParams.topMargin=dp(3);info.addView(type,typeParams);
                tile.setOnClickListener(v->delegate.select(account));tile.setOnLongClickListener(v->{delegate.edit(account);return true;});
                row.addView(tile,tileParams);
            }
        }
        if(getPageCount()>1){
            LinearLayout controls=new LinearLayout(getContext());controls.setOrientation(HORIZONTAL);controls.setGravity(Gravity.CENTER);
            LayoutParams params=new LayoutParams(-1,dp(44));params.topMargin=dp(4);addView(controls,params);
            TextView previous=label("‹",28,accentColor,false);previous.setGravity(Gravity.CENTER);previous.setContentDescription("Previous account page");previous.setEnabled(page>0);previous.setAlpha(page>0?1:.3f);previous.setOnClickListener(v->showPage(page-1));controls.addView(previous,new LayoutParams(dp(48),-1));
            TextView indicator=label((page+1)+" / "+getPageCount(),12,mutedColor,false);indicator.setGravity(Gravity.CENTER);indicator.setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);controls.addView(indicator,new LayoutParams(dp(60),-1));
            TextView next=label("›",28,accentColor,false);next.setGravity(Gravity.CENTER);next.setContentDescription("Next account page");next.setEnabled(page+1<getPageCount());next.setAlpha(next.isEnabled()?1:.3f);next.setOnClickListener(v->showPage(page+1));controls.addView(next,new LayoutParams(dp(48),-1));
        }
    }
    @Override public boolean onInterceptTouchEvent(MotionEvent event) {
        if(event.getActionMasked()==MotionEvent.ACTION_DOWN){downX=event.getX();downY=event.getY();swiping=false;}
        else if(event.getActionMasked()==MotionEvent.ACTION_MOVE&&getPageCount()>1){
            float dx=Math.abs(event.getX()-downX),dy=Math.abs(event.getY()-downY);
            if(dx>ViewConfiguration.get(getContext()).getScaledTouchSlop()&&dx>dy*1.5f){swiping=true;getParent().requestDisallowInterceptTouchEvent(true);return true;}
        }
        return false;
    }
    @Override public boolean onTouchEvent(MotionEvent event) {
        if(!swiping)return super.onTouchEvent(event);
        if(event.getActionMasked()==MotionEvent.ACTION_UP){float dx=event.getX()-downX;if(Math.abs(dx)>dp(40))showPage(page+(dx<0?1:-1));swiping=false;getParent().requestDisallowInterceptTouchEvent(false);}
        else if(event.getActionMasked()==MotionEvent.ACTION_CANCEL){swiping=false;getParent().requestDisallowInterceptTouchEvent(false);}
        return true;
    }
}
