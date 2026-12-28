package org.telegram.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.text.*;
import android.text.style.*;
import android.view.*;
import android.widget.*;
import androidx.core.graphics.PathParser;

/** Shared native player presentation; contains no network or storage operations. */
final class ColdStoragePlaybackSurface extends FrameLayout {
    static final int BLUE = 0xff56c2ff, WHITE = 0xfff2f6fc, MUTED = 0xff9eadc1;
    static final String PLAY="M9 5l11 7-11 7Z", PREVIOUS="M6 5v14M19 5L8 12l11 7Z", NEXT="M18 5v14M5 5l11 7L5 19Z";
    static final String BACK="M15 5l-7 7 7 7M8 12h13", CAST="M3 15a6 6 0 0 1 6 6M3 10a11 11 0 0 1 11 11M3 20h1M3 6V3h18v14h-5";
    static final String INFO="M12 17v-5M12 8h.1M12 3a9 9 0 1 0 .1 0", SPEED="M4 17a9 9 0 1 1 16 0M12 13l5-5M11 16h2";
    static final String RESIZE="M3 9V3h6M15 3h6v6M21 15v6h-6M9 21H3v-6", VOLUME="M3 9h4l5-4v14l-5-4H3ZM16 8a6 6 0 0 1 0 8M19 5a10 10 0 0 1 0 14";
    static final String SUN="M12 3V1M12 23v-2M3 12H1M23 12h-2M4 4l2 2M18 18l2 2M4 20l2-2M18 6l2-2M12 7a5 5 0 1 0 .1 0";
    static final String QUEUE="M4 5h16M4 11h11M4 17h7M18 15l5 3-5 3Z", CLOSE="M6 6l12 12M18 6L6 18", SEARCH="M10 3a7 7 0 1 0 .1 0M15 15l6 6";
    final FrameLayout screen, chrome;
    final LinearLayout sheet;
    final ImageButton back, previous, toggle, next, cast, error;
    final TextView title, counter, time, total, hint, speed, scale, volume, light, queue, repeat, empty;
    final EditText search;
    final SeekBar seek;
    final ListView list;
    private final ColdStorageSurface style;

    ColdStoragePlaybackSurface(Context context, ColdStorageSurface style, int count) {
        super(context); this.style=style;
        setBackgroundColor(Color.BLACK);
        screen=new FrameLayout(context); addView(screen,new LayoutParams(-1,-1));
        chrome=new FrameLayout(context); addView(chrome,new LayoutParams(-1,-1));
        LinearLayout header=row(); header.setPadding(dp(8),dp(12),dp(8),dp(38)); header.setBackground(fade(true));
        back=button(BACK,"Close Player"); header.addView(back,new LinearLayout.LayoutParams(dp(44),dp(52)));
        LinearLayout names=column(); names.setPadding(dp(4),0,dp(8),0);
        title=text(18,WHITE); title.setTypeface(style.heading); title.setSingleLine();title.setEllipsize(TextUtils.TruncateAt.END);
        counter=text(12,MUTED);counter.setSingleLine();counter.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        names.addView(title,new LinearLayout.LayoutParams(-1,dp(27)));names.addView(counter,new LinearLayout.LayoutParams(-1,dp(20)));
        header.addView(names,new LinearLayout.LayoutParams(0,-2,1));
        error=button(INFO,"Playback Error Details");error.setVisibility(GONE);header.addView(error,new LinearLayout.LayoutParams(dp(40),dp(48)));
        cast=button(CAST,"Cast");header.addView(cast,new LinearLayout.LayoutParams(dp(44),dp(48)));
        chrome.addView(header,new LayoutParams(-1,-2,Gravity.TOP));

        LinearLayout transport=row(); transport.setGravity(Gravity.CENTER);
        previous=button(PREVIOUS,"Previous File");next=button(NEXT,"Next File");toggle=button(PLAY,"Play");
        GradientDrawable disc=rounded(0xffe9f6ff,40);toggle.setBackground(new RippleDrawable(ColorStateList.valueOf(0x2256c2ff),disc,null));
        toggle.setColorFilter(0xff102239);toggle.setElevation(dp(5));toggle.setPadding(dp(17),dp(17),dp(17),dp(17));
        transport.addView(previous,new LinearLayout.LayoutParams(dp(64),dp(64)));
        LinearLayout.LayoutParams playParams=new LinearLayout.LayoutParams(dp(72),dp(72));playParams.setMargins(dp(25),0,dp(25),0);transport.addView(toggle,playParams);
        transport.addView(next,new LinearLayout.LayoutParams(dp(64),dp(64)));
        chrome.addView(transport,new LayoutParams(-2,dp(88),Gravity.CENTER));

        LinearLayout bottom=column();bottom.setPadding(dp(16),dp(42),dp(16),dp(16));bottom.setBackground(fade(false));
        LinearLayout timeline=row();time=text(13,WHITE);time.setTypeface(style.bold);total=text(13,MUTED);total.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
        hint=text(12,BLUE);hint.setGravity(Gravity.CENTER);hint.setSingleLine();hint.setEllipsize(TextUtils.TruncateAt.END);
        timeline.addView(time,new LinearLayout.LayoutParams(dp(76),dp(26)));timeline.addView(hint,new LinearLayout.LayoutParams(0,dp(26),1));timeline.addView(total,new LinearLayout.LayoutParams(dp(76),dp(26)));bottom.addView(timeline);
        seek=new SeekBar(context);seek.setMax(1000);seek.setContentDescription("Seek Playback");seek.setPadding(dp(4),0,dp(4),0);
        seek.setProgressTintList(ColorStateList.valueOf(BLUE));seek.setSecondaryProgressTintList(ColorStateList.valueOf(0xff7a9ab6));seek.setProgressBackgroundTintList(ColorStateList.valueOf(0xff344254));
        GradientDrawable thumb=rounded(BLUE,8);thumb.setSize(dp(12),dp(12));seek.setThumb(thumb);seek.setThumbOffset(dp(6));seek.setSplitTrack(false);
        bottom.addView(seek,new LinearLayout.LayoutParams(-1,dp(34)));
        LinearLayout tools=row();tools.setPadding(0,dp(6),0,0);
        speed=tool(SPEED,"1×","Speed");scale=tool(RESIZE,"Fit","Resize");volume=tool(VOLUME,"100%","Volume");light=tool(SUN,"Auto","Brightness");queue=tool(QUEUE,Integer.toString(count),"Queue");
        for(TextView tool:new TextView[]{speed,scale,volume,light,queue}) tools.addView(tool,new LinearLayout.LayoutParams(0,dp(76),1));
        bottom.addView(tools);LayoutParams bottomParams=new LayoutParams(-1,-2,Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);chrome.addView(bottom,bottomParams);

        sheet=column();GradientDrawable panel=rounded(0xff131e2b,0);panel.setCornerRadii(new float[]{dp(24),dp(24),dp(24),dp(24),0,0,0,0});panel.setStroke(dp(1),0xff29384a);sheet.setBackground(panel);
        View handle=new View(context);handle.setBackground(rounded(0xff445267,3));LinearLayout.LayoutParams handleParams=new LinearLayout.LayoutParams(dp(36),dp(4));handleParams.gravity=Gravity.CENTER_HORIZONTAL;handleParams.setMargins(0,dp(10),0,dp(10));sheet.addView(handle,handleParams);
        LinearLayout queueHeading=row();queueHeading.setPadding(dp(20),0,dp(8),dp(4));LinearLayout queueNames=column();TextView queueTitle=text(20,WHITE);queueTitle.setTypeface(style.heading);queueTitle.setText("Play Queue");TextView queueMeta=text(12,MUTED);queueMeta.setText(count+(count==1?" File":" Files")+" · Same Folder");queueNames.addView(queueTitle);queueNames.addView(queueMeta);queueHeading.addView(queueNames,new LinearLayout.LayoutParams(0,-2,1));
        repeat=text(12,MUTED);repeat.setText("Repeat Off");repeat.setPadding(dp(12),0,dp(12),0);repeat.setBackground(rounded(0xff1f2e40,20));repeat.setContentDescription("Repeat Mode");queueHeading.addView(repeat,new LinearLayout.LayoutParams(-2,dp(36)));
        ImageButton done=button(CLOSE,"Close Queue");done.setTag("close_queue");queueHeading.addView(done,new LinearLayout.LayoutParams(dp(44),dp(48)));sheet.addView(queueHeading);
        search=new EditText(context);search.setSingleLine();search.setTextSize(14);search.setTypeface(style.regular);search.setTextColor(WHITE);search.setHintTextColor(MUTED);search.setHint("Search in Queue");search.setPadding(dp(14),0,dp(14),0);search.setBackground(rounded(0xff1e2b3c,14));
        Drawable searchIcon=glyph(SEARCH,MUTED,18);search.setCompoundDrawables(searchIcon,null,null,null);search.setCompoundDrawablePadding(dp(10));
        LinearLayout.LayoutParams searchParams=new LinearLayout.LayoutParams(-1,dp(46));searchParams.setMargins(dp(16),dp(8),dp(16),dp(10));sheet.addView(search,searchParams);
        empty=text(15,MUTED);empty.setGravity(Gravity.CENTER);empty.setText("No Matching Files");sheet.addView(empty,new LinearLayout.LayoutParams(-1,dp(54)));
        list=new ListView(context);list.setDivider(null);list.setClipToPadding(false);list.setPadding(dp(8),0,dp(8),dp(12));list.setFastScrollEnabled(true);sheet.addView(list,new LinearLayout.LayoutParams(-1,0,1));sheet.setVisibility(GONE);sheet.setClickable(true);addView(sheet,new LayoutParams(-1,-1,Gravity.BOTTOM));
        addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
            int height=Math.round((b-t)*((r-l)>(b-t)?.9f:.76f));ViewGroup.LayoutParams p=sheet.getLayoutParams();if(p.height!=height){p.height=height;sheet.setLayoutParams(p);}
            int width=Math.min(r-l,dp(780));if(bottomParams.width!=width){bottomParams.width=width;bottom.setLayoutParams(bottomParams);}
        });
        setOnApplyWindowInsetsListener((v,insets)->{
            if(android.os.Build.VERSION.SDK_INT>=28&&insets.getDisplayCutout()!=null){android.view.DisplayCutout cut=insets.getDisplayCutout();chrome.setPadding(cut.getSafeInsetLeft(),cut.getSafeInsetTop(),cut.getSafeInsetRight(),cut.getSafeInsetBottom());}
            return insets;
        });
    }

    final class QueueRow {
        final LinearLayout root=row(); final FrameLayout thumb=new FrameLayout(getContext());
        final TextView name=text(15,WHITE), meta=text(12,MUTED), number=text(12,MUTED);
        QueueRow(){
            root.setPadding(dp(12),dp(10),dp(8),dp(10));root.setMinimumHeight(dp(68));root.setTag(this);
            thumb.setBackground(rounded(0xff263c52,10));thumb.setClipToOutline(true);root.addView(thumb,new LinearLayout.LayoutParams(dp(66),dp(46)));
            LinearLayout labels=column();labels.setPadding(dp(12),0,dp(4),0);name.setTypeface(style.bold);name.setSingleLine();name.setEllipsize(TextUtils.TruncateAt.END);meta.setSingleLine();meta.setEllipsize(TextUtils.TruncateAt.END);labels.addView(name);labels.addView(meta);root.addView(labels,new LinearLayout.LayoutParams(0,-2,1));number.setGravity(Gravity.CENTER);root.addView(number,new LinearLayout.LayoutParams(dp(28),dp(40)));
        }
    }
    QueueRow queueRow(int index,String name,String meta,boolean selected,boolean audio,View recycled){
        QueueRow row=recycled!=null&&recycled.getTag() instanceof ColdStoragePlaybackSurface.QueueRow?(QueueRow)recycled.getTag():new QueueRow();
        GradientDrawable card=rounded(selected?0xff203b53:Color.TRANSPARENT,14);if(selected)card.setStroke(dp(1),0xff355d7d);row.root.setBackground(card);
        row.name.setText(name);row.meta.setText(meta);row.meta.setTextColor(selected?BLUE:MUTED);row.number.setText(String.format(java.util.Locale.ROOT,"%02d",index+1));row.number.setTextColor(selected?BLUE:0xff8192a7);
        row.thumb.removeAllViews();ImageView icon=new ImageView(getContext());icon.setImageDrawable(glyph(audio?"M8 17V5l12-3v13M8 17a3 3 0 1 1-1-2M20 15a3 3 0 1 1-1-2":"M3 4h18v16H3ZM10 8l6 4-6 4Z",0xff93b5d3,24));row.thumb.addView(icon,new FrameLayout.LayoutParams(dp(26),dp(26),Gravity.CENTER));
        return row;
    }

    android.app.Dialog slider(String heading, String description, int value, int maximum, int reset,
                              java.util.function.IntConsumer change, Runnable dismissed) {
        android.app.Dialog dialog=new android.app.Dialog(getContext());
        LinearLayout body=column();body.setPadding(dp(24),dp(22),dp(24),dp(22));body.setBackground(rounded(0xff172436,24));
        LinearLayout header=row();TextView name=text(20,WHITE);name.setTypeface(style.heading);name.setText(heading);header.addView(name,new LinearLayout.LayoutParams(0,dp(36),1));
        TextView amount=text(20,BLUE);amount.setTypeface(style.bold);amount.setText(value+"%");header.addView(amount);body.addView(header);
        TextView detail=text(13,MUTED);detail.setText(description);detail.setPadding(0,dp(5),0,dp(20));body.addView(detail);
        SeekBar bar=new SeekBar(getContext());bar.setMax(maximum);bar.setProgress(value);bar.setContentDescription(heading);bar.setProgressTintList(ColorStateList.valueOf(BLUE));bar.setThumbTintList(ColorStateList.valueOf(BLUE));body.addView(bar,new LinearLayout.LayoutParams(-1,dp(46)));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar b){}
            public void onStopTrackingTouch(SeekBar b){}
            public void onProgressChanged(SeekBar b,int n,boolean user){if(user){change.accept(n);amount.setText(n+"%");}}
        });
        LinearLayout buttons=row();buttons.setGravity(Gravity.END);buttons.setPadding(0,dp(18),0,0);
        TextView restore=text(14,MUTED);restore.setText("Reset");restore.setGravity(Gravity.CENTER);restore.setBackground(rounded(0xff25364b,24));
        restore.setOnClickListener(v->{bar.setProgress(reset<0?value:reset);amount.setText(reset<0?"Auto":reset+"%");change.accept(reset);});buttons.addView(restore,new LinearLayout.LayoutParams(dp(96),dp(46)));
        TextView done=text(14,0xff092339);done.setText("Done");done.setTypeface(style.bold);done.setGravity(Gravity.CENTER);done.setBackground(rounded(BLUE,24));done.setOnClickListener(v->dialog.dismiss());LinearLayout.LayoutParams doneParams=new LinearLayout.LayoutParams(dp(108),dp(46));doneParams.setMargins(dp(12),0,0,0);buttons.addView(done,doneParams);body.addView(buttons);
        dialog.setContentView(body);dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));dialog.getWindow().setDimAmount(.3f);dialog.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND);dialog.getWindow().setGravity(Gravity.BOTTOM);
        dialog.setOnDismissListener(d->dismissed.run());dialog.show();dialog.getWindow().setLayout(Math.min(getResources().getDisplayMetrics().widthPixels-dp(20),dp(520)),-2);
        return dialog;
    }

    void times(long position,long duration){time.setText(clock(position));total.setText(clock(duration));}
    void toolValue(TextView view,String value,String caption){
        String text=value+"\n"+caption;SpannableString span=new SpannableString(text);span.setSpan(new StyleSpan(Typeface.BOLD),0,value.length(),0);span.setSpan(new ForegroundColorSpan(WHITE),0,value.length(),0);span.setSpan(new RelativeSizeSpan(1.12f),0,value.length(),0);view.setText(span);view.setContentDescription(caption+", "+value);
    }
    private TextView tool(String icon,String value,String caption){TextView v=text(11,MUTED);v.setGravity(Gravity.CENTER);v.setMaxLines(2);v.setAutoSizeTextTypeUniformWithConfiguration(8,11,1,android.util.TypedValue.COMPLEX_UNIT_SP);v.setLineSpacing(dp(3),1);v.setCompoundDrawables(null,glyph(icon,0xffc1d3e6,22),null,null);v.setCompoundDrawablePadding(dp(6));v.setPadding(dp(2),dp(3),dp(2),dp(3));v.setBackground(new RippleDrawable(ColorStateList.valueOf(0x20ffffff),null,rounded(Color.WHITE,14)));toolValue(v,value,caption);return v;}
    private ImageButton button(String icon,String description){ImageButton v=new ImageButton(getContext());v.setImageDrawable(glyph(icon,WHITE,26));v.setColorFilter(WHITE);v.setContentDescription(description);v.setScaleType(ImageView.ScaleType.FIT_CENTER);v.setPadding(dp(12),dp(12),dp(12),dp(12));v.setBackground(new RippleDrawable(ColorStateList.valueOf(0x25ffffff),null,rounded(Color.WHITE,40)));return v;}
    private TextView text(float size,int color){TextView v=new TextView(getContext());v.setTextSize(size);v.setTextColor(color);v.setTypeface(style.regular);v.setGravity(Gravity.CENTER_VERTICAL);return v;}
    private LinearLayout row(){LinearLayout v=new LinearLayout(getContext());v.setOrientation(LinearLayout.HORIZONTAL);v.setGravity(Gravity.CENTER_VERTICAL);return v;}
    private LinearLayout column(){LinearLayout v=new LinearLayout(getContext());v.setOrientation(LinearLayout.VERTICAL);return v;}
    private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private GradientDrawable rounded(int color,float radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
    private GradientDrawable fade(boolean top){return new GradientDrawable(top?GradientDrawable.Orientation.TOP_BOTTOM:GradientDrawable.Orientation.BOTTOM_TOP,new int[]{0xf208101c,0xcc08101c,0x0008101c});}
    private static String clock(long ms){long s=Math.max(0,ms/1000);return s>=3600?String.format(java.util.Locale.ROOT,"%d:%02d:%02d",s/3600,s/60%60,s%60):String.format(java.util.Locale.ROOT,"%d:%02d",s/60,s%60);}
    Drawable glyph(String data,int color,int size){Path path=PathParser.createPathFromPathData(data);Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(1.8f);paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeJoin(Paint.Join.ROUND);paint.setColor(color);Drawable d=new Drawable(){public void draw(Canvas c){c.save();c.translate(getBounds().left,getBounds().top);c.scale(getBounds().width()/24f,getBounds().height()/24f);c.drawPath(path,paint);c.restore();}public void setAlpha(int a){paint.setAlpha(a);}public void setColorFilter(ColorFilter f){paint.setColorFilter(f);}public int getOpacity(){return PixelFormat.TRANSLUCENT;}};d.setBounds(0,0,dp(size),dp(size));return d;}
}
