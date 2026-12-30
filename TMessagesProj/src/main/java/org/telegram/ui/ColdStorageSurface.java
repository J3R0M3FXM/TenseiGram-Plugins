package org.telegram.ui;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.*;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import androidx.core.graphics.PathParser;
import org.telegram.ui.ActionBar.Theme;


/** Native presentation shared by the file browser and Android layout checks. */
final class ColdStorageSurface extends LinearLayout {
    static final int NAVY = 0xff102942;
    static final String CLOUD = "M7 19H6a5 5 0 0 1-.2-10A7 7 0 0 1 19 10a4.5 4.5 0 0 1-.5 9H7Z M8.5 13l2.4 2.4 4.7-5";
    static final String UP = "M12 16V3M7 8l5-5 5 5M4 15v5h16v-5";
    static final String DOWN = "M12 3v13M7 11l5 5 5-5M4 15v5h16v-5";
    static final String FOLDER = "M2 6Q2 4 4 4H9L12 7H20Q22 7 22 9V18Q22 20 20 20H4Q2 20 2 18Z";
    static final String STAR = "M12 2l3 6.5 7 1-5 5 1.2 7-6.2-3.4-6.2 3.4L7 14.5l-5-5 7-1Z";
    static final String GRID = "M3 3h7v7H3ZM14 3h7v7h-7ZM3 14h7v7H3ZM14 14h7v7h-7Z";
    static final String LIST = "M3 5h2M9 5h12M3 12h2M9 12h12M3 19h2M9 19h12";
    static final String SORT = "M3 6h12M3 11h9M3 16h5M18 5v14m-4-4 4 4 4-4";
    static final String FILTER = "M3 6h8M15 6h6M3 18h3M10 18h11M11 4h4v4h-4ZM6 16h4v4H6Z";
    static final String MORE = "M5 12h.2M12 12h.2M19 12h.2";
    static final String CHECK = "M4 12l5 5 11-11";
    static final String SQUARE = "M3 3h18v18H3Z";
    static final String CYCLE = "M21 10a9 9 0 0 0-16-4L3 9M3 4v5h5M3 14a9 9 0 0 0 16 4l2-3M21 20v-5h-5";
    static final String ARROWS = "M7 20V4M3 8l4-4 4 4M17 4v16m-4-4 4 4 4-4";
    static final String[] ICONS = {FOLDER, "M12 3a9 9 0 1 0 .1 0M12 7v5l4 2", STAR, ARROWS, DOWN,
            "M3 6h18M9 6V3h6v3M5 6l1 15h12l1-15M10 10v7M14 10v7"};
    static final String[] TABS = {"Files","Recent","Starred","Transfers","Offline","Trash"};

    final int paper, ink, muted, blue, line, base, selected, green;
    final int header, headerText, headerIcon, buttonText, error;
    final Typeface regular, bold, heading;
    final boolean dark;
    final EditText search;
    final TextView summary, amount, path, upload, transferSpeed;
    final ImageView shared, sync, sort, filter, viewMode, select, newFolder;
    final ImageView[] navIcons = new ImageView[6];
    final TextView[] tabs = new TextView[6];
    final LinearLayout list, nav, commands;
    final ScrollView browser;

    private int dp(int value) {
        return Math.round(getResources().getDisplayMetrics().density * value);
    }

    private Drawable glyph(String data, int color, int size) {
        Path path = PathParser.createPathFromPathData(data);
        Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG);
        pen.setColor(color);
        pen.setStyle(Paint.Style.STROKE);
        pen.setStrokeWidth(MORE.equals(data) ? 3.5f : 1.85f);
        pen.setStrokeJoin(Paint.Join.ROUND);
        pen.setStrokeCap(Paint.Cap.ROUND);
        Drawable d = new Drawable() {
            public void draw(Canvas c) {
                c.save();
                c.translate(getBounds().left, getBounds().top);
                c.scale(getBounds().width()/24f, getBounds().height()/24f);
                c.drawPath(path, pen);
                c.restore();
            }
            public void setAlpha(int v) { pen.setAlpha(v); }
            public void setColorFilter(ColorFilter f) { pen.setColorFilter(f); }
            public int getOpacity() { return PixelFormat.TRANSLUCENT; }
            public int getIntrinsicWidth() { return dp(size); }
            public int getIntrinsicHeight() { return dp(size); }
        };
        d.setBounds(0,0,dp(size),dp(size));
        return d;
    }

    private LinearLayout row() {
        LinearLayout r = new LinearLayout(getContext());
        r.setGravity(Gravity.CENTER_VERTICAL);
        return r;
    }

    private LinearLayout column() {
        LinearLayout c = row();
        c.setOrientation(VERTICAL);
        return c;
    }

    private LayoutParams fill() { return new LayoutParams(0, -2, 1f); }

    private TextView text(String label, int size, int color, Typeface face) {
        TextView t = new TextView(getContext());
        t.setText(label);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setTypeface(face);
        t.setIncludeFontPadding(false);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setGravity(Gravity.CENTER_VERTICAL);
        return t;
    }

    private void inset(View v, int x, int y) { v.setPadding(dp(x),dp(y),dp(x),dp(y)); }

    private GradientDrawable panel(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        return d;
    }

    private ImageView tool(LinearLayout parent, String icon, String name, int color) {
        ImageView v = new ImageView(getContext());
        v.setContentDescription(name);
        v.setScaleType(ImageView.ScaleType.CENTER);
        v.setImageDrawable(glyph(icon,color,21));
        v.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(selected),null,panel(Color.TRANSPARENT,4)));
        parent.addView(v,dp(44),dp(46));
        return v;
    }

    ColdStorageSurface(Context c, boolean night) {
        super(c);
        dark = night;
        base = Theme.getColor(Theme.key_windowBackgroundGray);
        paper = Theme.getColor(Theme.key_windowBackgroundWhite);
        ink = Theme.getColor(Theme.key_windowBackgroundWhiteBlackText);
        muted = Theme.getColor(Theme.key_windowBackgroundWhiteGrayText);
        blue = Theme.getColor(Theme.key_windowBackgroundWhiteBlueText);
        selected = Theme.getColor(Theme.key_listSelector);
        green = Theme.getColor(Theme.key_windowBackgroundWhiteGreenText);
        line = Theme.getColor(Theme.key_divider);
        header = Theme.getColor(Theme.key_actionBarDefault);
        headerText = Theme.getColor(Theme.key_actionBarDefaultTitle);
        headerIcon = Theme.getColor(Theme.key_actionBarDefaultIcon);
        buttonText = Theme.getColor(Theme.key_featuredStickers_buttonText);
        error = Theme.getColor(Theme.key_text_RedRegular);
        regular = Typeface.createFromAsset(c.getAssets(),"fonts/Lato-Regular.ttf");
        bold = Typeface.createFromAsset(c.getAssets(),"fonts/Lato-Bold.ttf");
        heading = Typeface.createFromAsset(c.getAssets(),"fonts/RobotoCondensed-Variable.ttf");
        setOrientation(VERTICAL);
        setBackgroundColor(base);

        LinearLayout head = row();
        head.setBackgroundColor(header);
        head.setPadding(dp(14),dp(6),dp(4),dp(10));
        LinearLayout usage = column();
        usage.setMinimumHeight(dp(48));
        amount = text("",21,headerText,heading);
        summary = text("",12,headerText,regular);
        transferSpeed = text("↑ 0 B/s    ·    ↓ 0 B/s",12,headerIcon,regular);
        transferSpeed.setBackgroundColor(header);
        transferSpeed.setPadding(dp(14),0,dp(14),0);
        transferSpeed.setGravity(Gravity.CENTER_VERTICAL);
        usage.addView(amount);
        usage.addView(summary);
        shared = tool(head,"M8 11l8-5M8 13l8 5M5 9a3 3 0 1 0 .1 0M18 2a3 3 0 1 0 .1 0M18 16a3 3 0 1 0 .1 0","Shared Collections",headerIcon);
        head.addView(usage,fill());
        tabs[3] = text("Transfers",13,headerText,bold);
        tabs[3].setCompoundDrawables(glyph(ARROWS,headerIcon,18),null,null,null);
        tabs[3].setCompoundDrawablePadding(dp(4));
        inset(tabs[3],5,0);
        tabs[3].setMinHeight(dp(46));
        head.addView(tabs[3]);
        sync = tool(head,CYCLE,"Sync Now",headerIcon);
        addView(head);
        addView(transferSpeed,new LayoutParams(-1,dp(26)));
        commands = row();
        commands.setBackgroundColor(paper);
        inset(commands,12,8);
        search = new EditText(c);
        search.setHint("Search Files");
        search.setSingleLine(true);
        search.setTextSize(14);
        search.setTypeface(regular);
        search.setTextColor(ink);
        search.setHintTextColor(muted);
        search.setCompoundDrawables(glyph("M10 3a7 7 0 1 0 .1 0M15 15l6 6",muted,18),null,null,null);
        search.setCompoundDrawablePadding(dp(6));
        search.setBackground(panel(base,6));
        inset(search,10,0);
        commands.addView(search,new LayoutParams(0,dp(44),1));
        newFolder = tool(commands,FOLDER+" M12 10v7M8.5 13.5h7","New Folder",blue);
        upload = text("Upload",14,buttonText,bold);
        upload.setCompoundDrawables(glyph(UP,buttonText,18),null,null,null);
        upload.setCompoundDrawablePadding(dp(6));
        upload.setBackground(panel(Theme.getColor(Theme.key_windowBackgroundWhiteBlueButton),6));
        inset(upload,12,0);
        commands.addView(upload,-2,dp(44));
        addView(commands);
        LinearLayout tools = row();
        tools.setBackgroundColor(paper);
        tools.setPadding(dp(14),0,dp(4),0);
        path = text("",17,ink,heading);
        path.setEllipsize(TextUtils.TruncateAt.START);
        path.setMinHeight(dp(46));
        tools.addView(path,fill());
        filter = tool(tools,FILTER,"Filter by Type",muted);
        sort = tool(tools,SORT,"Sort by Name",muted);
        viewMode = tool(tools,GRID,"Grid View",muted);
        select = tool(tools,SQUARE+" M7 12l3 3 7-7","Select",muted);
        addView(tools);
        rule(this);
        browser = new ScrollView(c);
        list = column();
        list.setGravity(Gravity.TOP);
        list.setPadding(dp(12),dp(10),dp(12),dp(12));
        browser.addView(list);
        addView(browser,new LayoutParams(-1,0,1));
        rule(this);
        nav = row();
        nav.setBackgroundColor(paper);
        for (int i=0;i<tabs.length;i++) {
            if (i==3) continue;
            tabs[i] = text(TABS[i],12,muted,bold);
            tabs[i].setHorizontallyScrolling(false);
            LinearLayout destination = column();
            destination.setGravity(Gravity.CENTER);
            destination.setMinimumHeight(dp(58));
            navIcons[i] = new ImageView(c);
            navIcons[i].setScaleType(ImageView.ScaleType.CENTER);
            destination.addView(navIcons[i],-1,dp(26));
            destination.addView(tabs[i],-2,-2);
            nav.addView(destination,fill());
        }
        addView(nav);
    }

    View tabTarget(int index) { return index==3 ? tabs[3] : (View) tabs[index].getParent(); }

    void state(int section, boolean grid, String type, String order, int transfers, boolean failure) {
        for (int i=0;i<tabs.length;i++) {
            tabs[i].setSelected(i==section);
            if (i==3) continue;
            int tint = i==section ? blue : muted;
            tabs[i].setTextColor(tint);
            navIcons[i].setImageDrawable(glyph(ICONS[i],tint,21));
            tabTarget(i).setSelected(i==section);
            tabTarget(i).setBackgroundColor(i==section ? selected : paper);
        }
        tabs[3].setText(transfers>0 ? "Transfers ("+transfers+")" : "Transfers");
        tabs[3].setTextColor(failure ? error : headerText);
        filter.setContentDescription("Filter by Type, "+type);
        filter.setBackgroundColor("All Types".equals(type) ? Color.TRANSPARENT : selected);
        sort.setContentDescription("Sort by "+order);
        sort.setEnabled(section!=1);
        sort.setAlpha(section==1 ? .4f : 1);
        viewMode.setImageDrawable(glyph(grid ? LIST : GRID,blue,21));
        viewMode.setContentDescription(grid ? "List View" : "Grid View");
    }

    void syncState(boolean active, boolean retry) {
        sync.setContentDescription(active ? "Syncing" : retry ? "Retry Sync" : "Sync Now");
        sync.setEnabled(!active);
        sync.setImageDrawable(glyph(CYCLE,retry ? error : headerIcon,21));
        sync.clearAnimation();
        if (active) {
            android.view.animation.RotateAnimation spin = new android.view.animation.RotateAnimation(0,360,1,.5f,1,.5f);
            spin.setDuration(1200);
            spin.setRepeatCount(-1);
            sync.startAnimation(spin);
        }
    }

    void rule(LinearLayout parent) {
        View v = new View(getContext());
        v.setBackgroundColor(line);
        parent.addView(v,-1,Math.max(1,dp(1)));
    }

    static String count(int n, String unit) { return n + " " + unit + (n==1 ? "" : "s"); }

    void totals(String size, int files, int folders) {
        amount.setText(size);
        summary.setText(count(files,"file")+"  ·  "+count(folders,"folder"));
    }

    final class Entry {
        final LinearLayout root;
        final FrameLayout tile;
        final TextView status, detail;
        final ImageView more, download;
        Entry(boolean grid, boolean folder, boolean choosing, boolean checked, boolean starred,
                String name, String meta, String state, int tint, boolean downloadable) {
            root = grid ? column() : row();
            root.setGravity(grid ? Gravity.TOP : Gravity.CENTER_VERTICAL);
            root.setBackground(panel(checked ? selected : paper,6));
            root.setClipToOutline(true);
            root.setSelected(checked);
            tile = new FrameLayout(getContext()) {
                @Override protected void onMeasure(int width, int height) {
                    if (grid) height = MeasureSpec.makeMeasureSpec(Math.round(MeasureSpec.getSize(width)*.62f),MeasureSpec.EXACTLY);
                    super.onMeasure(width,height);
                }
            };
            tile.setBackgroundColor(folder ? Color.TRANSPARENT : base);
            if (grid) root.addView(tile,-1,-2);
            else {
                root.setPadding(dp(10),dp(8),dp(2),dp(8));
                root.addView(tile,dp(folder ? 36 : 54),dp(folder ? 36 : 54));
            }
            TextView title = text(name,grid ? 14 : 15,ink,bold);
            title.setEllipsize(TextUtils.TruncateAt.MIDDLE);
            if (starred) {
                title.setCompoundDrawables(glyph(STAR,dark ? 0xffffca58 : 0xffa56700,14),null,null,null);
                title.setCompoundDrawablePadding(dp(3));
            }
            detail = text(meta,grid ? 11 : 12,muted,regular);
            status = text(state,12,tint,bold);
            if (grid && state.equals("Awaiting Confirmation")) {
                status.setText("Pending");
                status.setContentDescription(state);
            }
            status.setVisibility(state.isEmpty() ? GONE : VISIBLE);
            LinearLayout controls;
            if (grid) {
                title.setPadding(dp(9),dp(8),dp(9),0);
                root.addView(title,-1,-2);
                controls = row();
                controls.setPadding(dp(9),0,0,0);
                LinearLayout info = column();
                detail.setMaxLines(2);
                detail.setHorizontallyScrolling(false);
                info.addView(detail);
                if (state.equals("Synced")) {
                    status.setVisibility(GONE);
                    title.setCompoundDrawables(title.getCompoundDrawables()[0], null, glyph(CHECK,tint,14), null);
                    title.setCompoundDrawablePadding(dp(3));
                    detail.setContentDescription(meta+", synced");
                }
                info.addView(status);
                controls.addView(info,fill());
                root.addView(controls);
            } else {
                LinearLayout names = column();
                names.setPadding(dp(10),0,0,0);
                names.addView(title);
                detail.setPadding(0,dp(3),0,0);
                names.addView(detail);
                names.addView(status);
                root.addView(names,fill());
                controls = root;
            }
            download = tool(controls,DOWN,"Download "+name,blue);
            if (!downloadable || choosing || folder) download.setVisibility(GONE);
            more = tool(controls,choosing ? checked ? CHECK : SQUARE : MORE,
                    (choosing ? checked ? "Deselect " : "Select " : "Actions for ")+name,choosing ? blue : muted);
        }
    }

    void folderIcon(FrameLayout tile) {
        View art = new View(getContext()) {
            final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            final Path back = PathParser.createPathFromPathData("M1 6Q1 3 4 3H9L12 6H21Q23 6 23 9V18Q23 21 20 21H4Q1 21 1 18Z");
            @Override protected void onDraw(Canvas c) {
                c.scale(getWidth()/24f,getHeight()/24f);
                paint.setColor(blue);
                c.drawPath(back,paint);
                paint.setColor(selected);
                c.drawRoundRect(3,8,21,17,1,1,paint);
                paint.setColor(blue);
                c.drawRoundRect(1,10,23,21,2,2,paint);
            }
        };
        tile.addView(art,-1,-1);
    }

    void addPair(View left, View right) {
        LinearLayout row = row();
        row.setGravity(Gravity.TOP);
        LayoutParams first = new LayoutParams(0,-1,1);
        first.rightMargin = dp(5);
        row.addView(left,first);
        LayoutParams second = new LayoutParams(0,-1,1);
        second.leftMargin = dp(5);
        row.addView(right==null ? new View(getContext()) : right,second);
        addRow(row);
    }

    void addRow(View view) {
        LayoutParams lp = new LayoutParams(-1,-2);
        lp.bottomMargin = dp(9);
        list.addView(view,lp);
    }

    private void metric(LinearLayout parent, String label, String value, int color) {
        LinearLayout r = row();
        r.setMinimumHeight(dp(34));
        if (color!=0) {
            View swatch = new View(getContext());
            swatch.setBackground(panel(color,2));
            LayoutParams lp = new LayoutParams(dp(10),dp(10));
            lp.rightMargin = dp(9);
            r.addView(swatch,lp);
        }
        r.addView(text(label,14,muted,regular),fill());
        r.addView(text(value,14,ink,bold));
        parent.addView(r);
    }

    void fileControl(Entry entry,String title,String symbol,Runnable action) {
        entry.download.setVisibility(View.VISIBLE);
        entry.download.setEnabled(true);
        entry.download.setAlpha(1f);
        entry.download.setContentDescription(title);
        entry.download.setImageDrawable(glyph(symbol,blue,21));
        entry.download.setOnClickListener(v -> action.run());
    }

    LinearLayout actionPanel(java.util.List<String> options, java.util.function.Consumer<String> choose) {
        LinearLayout body=column(); inset(body,16,8); body.setBackgroundColor(paper);
        body.setGravity(Gravity.TOP);
        java.util.ArrayList<String> more=new java.util.ArrayList<>();more.add("More Options…");
        LinearLayout buttons=null;int count=0;
        for(String action:options) {
            boolean main=action.startsWith("Pause ")||action.startsWith("Resume ")||action.startsWith("Cancel ")
                    ||action.equals("Download")||action.equals("Save Offline")||action.equals("Upload")
                    ||action.equals("Retry Upload")||action.equals("Open")||action.equals("Play");
            if(!main || count>=6){more.add(action);continue;}
            if(count%2==0){
                buttons=row(); buttons.setOrientation(HORIZONTAL); buttons.setBaselineAligned(false);
                body.addView(buttons,new LayoutParams(-1,dp(52)));
            }
            TextView button=new TextView(getContext()) {
                @Override protected void onDraw(Canvas canvas) {
                    // Weighted dialog rows can be measured at zero width before
                    // their final pass. Paint the single-line label at the final
                    // bounds rather than retaining that intermediate text layout.
                    android.text.TextPaint paint=getPaint();
                    paint.setColor(getCurrentTextColor());
                    paint.setTypeface(getTypeface());
                    String label=TextUtils.ellipsize(getText(),paint,Math.max(0,getWidth()-dp(16)),TextUtils.TruncateAt.END).toString();
                    canvas.drawText(label,(getWidth()-paint.measureText(label))/2f,
                            (getHeight()-paint.ascent()-paint.descent())/2f,paint);
                }
            };
            button.setText(action); button.setTextSize(14); button.setTextColor(blue); button.setTypeface(bold);
            button.setContentDescription(action); button.setGravity(Gravity.CENTER);
            button.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(selected),panel(base,8),null));
            LayoutParams size=new LayoutParams(0,dp(46),1f);size.setMargins(dp(3),dp(3),dp(3),dp(3));
            buttons.addView(button,size);button.setOnClickListener(v->choose.accept(action));count++;
        }
        if(more.size()>1){
            Spinner menu=new Spinner(getContext(),Spinner.MODE_DROPDOWN);
            menu.setAdapter(new ArrayAdapter<String>(getContext(),android.R.layout.simple_spinner_dropdown_item,more) {
                private View themed(View view) {
                    TextView label = (TextView) view;
                    label.setTextColor(ink); label.setBackgroundColor(paper);
                    label.setTextSize(14); label.setTypeface(regular);
                    label.setMinHeight(dp(44));
                    return label;
                }
                @Override public View getView(int position, View convert, android.view.ViewGroup parent) {
                    return themed(super.getView(position,convert,parent));
                }
                @Override public View getDropDownView(int position, View convert, android.view.ViewGroup parent) {
                    return themed(super.getDropDownView(position,convert,parent));
                }
            });
            menu.setContentDescription("More file actions");
            menu.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
                public void onNothingSelected(AdapterView<?> parent){}
                public void onItemSelected(AdapterView<?> parent,View view,int position,long id){if(position>0)choose.accept(more.get(position));}
            });body.addView(menu,new LayoutParams(-1,dp(48)));
        }
        return body;
    }

    void transferControl(Entry entry, boolean upload, boolean paused, Runnable action) {
        entry.download.setEnabled(true);
        entry.download.setAlpha(1f);
        entry.download.setContentDescription((paused ? "Resume " : "Pause ") + (upload ? "Upload" : "Download"));
        entry.download.setImageDrawable(glyph(paused ? "M8 5l11 7-11 7Z" : "M8 5v14M16 5v14",blue,21));
        entry.download.setOnClickListener(v -> action.run());
    }

    LinearLayout itemDetails(String size, String type, String[] labels, String[] values) {
        LinearLayout body = column();
        body.setGravity(Gravity.TOP);
        inset(body,20,8);
        body.setBackgroundColor(paper);
        body.addView(text(size,29,ink,heading));
        body.addView(text(type,14,muted,regular));
        rule(body);
        for (int i=0;i<labels.length;i++) {
            TextView label = text(labels[i],12,muted,regular);
            label.setPadding(0,dp(10),0,dp(4));
            body.addView(label);
            TextView value = text(values[i],14,ink,bold);
            value.setSingleLine(false);
            value.setEllipsize(null);
            value.setTextIsSelectable(true);
            body.addView(value);
        }
        rule(body);
        return body;
    }

    TextView dialogText(String value, boolean option) {
        TextView v=text(value,14,option?blue:ink,option?bold:regular);
        v.setSingleLine(false);
        v.setEllipsize(null);
        inset(v,20,10);
        if(option){
            v.setMinHeight(dp(48));
            v.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(selected),panel(paper,0),null));
        }
        return v;
    }

    LinearLayout overview(String total,String counts,String[] labels,long[] sizes,String[] values,int[] colors,boolean includeZero) {
        LinearLayout body = column();
        body.setGravity(Gravity.TOP);
        inset(body,20,8);
        body.setBackgroundColor(paper);
        body.addView(text(total,29,ink,heading));
        TextView caption=text(counts,14,muted,regular);
        caption.setSingleLine(false);
        body.addView(caption);
        LinearLayout bar = row();
        bar.setBackgroundColor(line);
        LayoutParams lp = new LayoutParams(-1,dp(9));
        lp.setMargins(0,dp(16),0,dp(8));
        body.addView(bar,lp);
        for (int i=0;i<sizes.length;i++) {
            if (sizes[i]>0) {
                View segment = new View(getContext());
                segment.setBackgroundColor(colors[i]);
                bar.addView(segment,new LayoutParams(0,-1,(float)sizes[i]));
            }
            if(includeZero||sizes[i]>0)metric(body,labels[i],values[i],colors[i]);
        }
        rule(body);
        return body;
    }

    LinearLayout audit(int matched,int missing,int unknown,String size,String checked) {
        int total=matched+missing+unknown;
        LinearLayout body=overview(count(total,"file"),"In Trash  ·  "+size,
                new String[]{"Exact Matches","No Match Found","Unverified"},
                new long[]{matched,missing,unknown},
                new String[]{""+matched,""+missing,""+unknown},
                new int[]{0xff13a997,0xff3584ef,0xffe79533},true);
        metric(body,"Match Rate",total==0?"—":String.format(java.util.Locale.getDefault(),"%.1f%%",100d*matched/total),0);
        metric(body,"Last Check",checked,0);
        rule(body);
        TextView note=text("Includes files inside folders. Matches use saved SHA-256 and byte size of synced files. Nothing was removed.",12,muted,regular);
        note.setSingleLine(false);
        note.setPadding(0,dp(10),0,0);
        body.addView(note);
        return body;
    }

    LinearLayout breakdown(String total, String counts, String[] labels, long[] sizes, String[] values,
                           String offline, String last, int synced, int pending, int failed) {
        LinearLayout body=overview(total,counts,labels,sizes,values,
                new int[]{0xff3584ef,0xff13a997,0xff9763da,0xffe79533,0xff8295ac},false);
        metric(body,"Available Offline",offline,0);
        metric(body,"Synced",String.valueOf(synced),0);
        metric(body,"Pending",String.valueOf(pending),0);
        if (failed>0) metric(body,"Failed",String.valueOf(failed),0);
        metric(body,"Last Check",last,0);
        rule(body);
        TextView note = text("Folder changes, stars and Trash stay on this device. Copies share the original cloud file.",12,muted,regular);
        note.setSingleLine(false);
        note.setPadding(0,dp(10),0,0);
        body.addView(note);
        return body;
    }
}
