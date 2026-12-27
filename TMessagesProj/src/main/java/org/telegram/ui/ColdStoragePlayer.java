package org.telegram.ui;

import android.app.Dialog;
import org.telegram.messenger.R;
import android.content.Context;
import android.graphics.Color;
import android.net.Uri;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.TextureView;
import androidx.media3.common.Player;
import org.telegram.ui.Components.VideoPlayer;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.*;
import java.util.ArrayList;
import java.util.Locale;
import org.telegram.ui.ColdStorageIndex.StorageItem;
import static org.telegram.messenger.AndroidUtilities.dp;

final class ColdStoragePlayer extends Dialog {
    interface Loader { void load(StorageItem item); }

    private final ArrayList<StorageItem> queue;
    private final Loader loader;
    private final ColdStorageSurface style;
    private final FrameLayout screen;
    private final ListView list;
    interface Preview { void bind(StorageItem item, FrameLayout target); }
    private static final int BLUE = 0xff78d4ff;
    private static final float[] SPEEDS = {.5f, .75f, 1f, 1.25f, 1.5f, 1.75f, 2f};
    private final FrameLayout chrome;
    private final LinearLayout sheet;
    private final EditText search;
    private final ArrayList<Integer> results = new ArrayList<>();
    private final TextView title, counter, time, speed, scale, repeat, hint, empty;
    private final ImageButton toggle, previous, next;
    private final SeekBar seek;
    private final Preview preview;
    private VideoPlayer video;
    private TextureView picture;
    private float aspect;
    private int position, generation, speedIndex = 2, repeatMode;
    private boolean prepared, dragging, crop, audio, failedTrack;

    ColdStoragePlayer(Context context, ColdStorageSurface style, ArrayList<StorageItem> queue,
                      Loader loader, Preview preview) {
        super(context, android.R.style.Theme_Material_NoActionBar);
        this.style = style;
        this.queue = queue;
        this.loader = loader;
        this.preview = preview;
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        FrameLayout root = new FrameLayout(context);
        root.setBackgroundColor(Color.BLACK);
        screen = new FrameLayout(context);
        root.addView(screen, -1, -1);
        screen.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob) -> fit());
        chrome = new FrameLayout(context);
        chrome.setBackgroundColor(0x42000000);
        root.addView(chrome, -1, -1);
        LinearLayout top = row();
        top.setPadding(dp(4), dp(4), dp(6), dp(32));
        top.setBackground(fade(true));
        top.addView(icon(R.drawable.ic_ab_back, "Close player", this::dismiss), dp(48), dp(52));
        LinearLayout names = column();
        title = label(19);
        title.setTypeface(style.heading);
        counter = label(13);
        counter.setTextColor(0xffc4cfdb);
        names.addView(title, -1, dp(27));
        names.addView(counter, -1, dp(21));
        top.addView(names, weight(1, -2));
        top.addView(icon(R.drawable.msg_speed, "Playback speed", this::chooseSpeed), dp(48), dp(52));
        chrome.addView(top, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));

        LinearLayout transport = row();
        previous = icon(R.drawable.ic_action_previous, "Previous file", () -> play(position - 1));
        next = icon(R.drawable.ic_action_next, "Next file", () -> play(position + 1));
        toggle = icon(R.drawable.ic_action_play, "Play", this::togglePlay);
        android.graphics.drawable.GradientDrawable disc = new android.graphics.drawable.GradientDrawable();
        disc.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        disc.setColor(0xeaffffff);
        toggle.setBackground(disc);
        toggle.setColorFilter(0xff0c1521);
        toggle.setPadding(dp(7), dp(7), dp(7), dp(7));
        toggle.setScaleType(ImageView.ScaleType.FIT_CENTER);
        transport.addView(previous, weight(1, dp(56)));
        transport.addView(jump(-10), weight(1, dp(56)));
        transport.addView(toggle, dp(62), dp(62));
        transport.addView(jump(10), weight(1, dp(56)));
        transport.addView(next, weight(1, dp(56)));
        chrome.addView(transport, new FrameLayout.LayoutParams(
                Math.min(dp(390), context.getResources().getDisplayMetrics().widthPixels), dp(72), Gravity.CENTER));

        LinearLayout bottom = column();
        bottom.setBackground(fade(false));
        bottom.setPadding(dp(12), dp(34), dp(12), dp(10));
        LinearLayout info = row();
        time = label(14);
        info.addView(time, weight(1, dp(30)));
        hint = label(13);
        hint.setTextColor(BLUE);
        info.addView(hint, -2, dp(30));
        bottom.addView(info);
        seek = new SeekBar(context);
        seek.setMax(1000);
        seek.setPadding(dp(9), 0, dp(9), 0);
        seek.setProgressTintList(android.content.res.ColorStateList.valueOf(BLUE));
        seek.setThumbTintList(android.content.res.ColorStateList.valueOf(Color.WHITE));
        seek.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(0x66ffffff));
        seek.setSecondaryProgressTintList(android.content.res.ColorStateList.valueOf(0xb0ffffff));
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onStartTrackingTouch(SeekBar bar) { dragging = true; cancelHide(); }
            public void onStopTrackingTouch(SeekBar bar) {
                dragging = false;
                if (prepared) video.seekTo(video.getDuration() * bar.getProgress() / 1000);
                showControls();
            }
            public void onProgressChanged(SeekBar bar, int value, boolean user) {
                if (user && prepared) time.setText(clock(video.getDuration() * value / 1000) + " / " + clock(video.getDuration()));
            }
        });
        bottom.addView(seek, -1, dp(34));
        LinearLayout tools = row();
        speed = action("1×", this::chooseSpeed);
        scale = action("Fill", () -> {
            crop = !crop;
            this.scaleLabel();
            fit();
        });
        repeat = action("Repeat Off", this::cycleRepeat);
        TextView queueButton = action("Queue", () -> showQueue(true));
        queueButton.setTextColor(BLUE);
        tools.addView(speed, weight(.8f, dp(48)));
        tools.addView(scale, weight(.8f, dp(48)));
        tools.addView(repeat, weight(1.55f, dp(48)));
        tools.addView(queueButton, weight(1.1f, dp(48)));
        bottom.addView(tools);
        chrome.addView(bottom, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));

        sheet = column();
        sheet.setBackgroundColor(0xff111821);
        LinearLayout heading = row();
        heading.setPadding(dp(8), 0, dp(8), 0);
        TextView queueTitle = label(21);
        queueTitle.setTypeface(style.heading);
        queueTitle.setText("Play Queue   ·   " + queue.size());
        heading.addView(queueTitle, weight(1, dp(54)));
        heading.addView(action("Done", () -> showQueue(false)), dp(66), dp(50));
        sheet.addView(heading);
        search = new EditText(context);
        search.setSingleLine();
        search.setTextSize(16);
        search.setTypeface(style.regular);
        search.setTextColor(Color.WHITE);
        search.setHint("Search files");
        search.setHintTextColor(0xffafbdcc);
        search.setPadding(dp(16), 0, dp(16), 0);
        search.setBackgroundColor(0xff1c2836);
        sheet.addView(search, -1, dp(46));
        empty = label(16);
        empty.setGravity(Gravity.CENTER);
        empty.setText("No matching files");
        sheet.addView(empty, -1, dp(54));
        list = new ListView(context);
        list.setDivider(null);
        list.setFastScrollEnabled(true);
        list.setAdapter(new BaseAdapter() {
            public int getCount() { return results.size(); }
            public Object getItem(int i) { return queue.get(results.get(i)); }
            public long getItemId(int i) { return results.get(i); }
            public View getView(int i, View recycled, ViewGroup parent) {
                return queueRow(results.get(i), recycled);
            }
        });
        list.setOnItemClickListener((parent, view, i, id) -> {
            int track = results.get(i);
            showQueue(false);
            if (track != position || video == null) play(track);
        });
        search.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) {}
            public void afterTextChanged(android.text.Editable value) { filter(); }
        });
        sheet.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));
        sheet.setVisibility(View.GONE);
        sheet.setClickable(true);
        root.addView(sheet, new FrameLayout.LayoutParams(-1, -1, Gravity.BOTTOM));
        root.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob) -> {
            int height = (int) ((b - t) * .72f);
            ViewGroup.LayoutParams params = sheet.getLayoutParams();
            if (params.height != height) { params.height = height; sheet.setLayoutParams(params); }
        });
        android.view.GestureDetector taps = new android.view.GestureDetector(context,
                new android.view.GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDown(android.view.MotionEvent e) { return true; }
            @Override public boolean onSingleTapConfirmed(android.view.MotionEvent e) {
                if (sheet.getVisibility() == View.VISIBLE) showQueue(false);
                else if (chrome.getVisibility() == View.VISIBLE) hideControls();
                else showControls();
                return true;
            }
            @Override public boolean onDoubleTap(android.view.MotionEvent e) {
                if (sheet.getVisibility() == View.VISIBLE) return true;
                float x = e.getX() / screen.getWidth();
                if (x < .36f || x > .64f) skip(x < .36f ? -10 : 10);
                else togglePlay();
                return true;
            }
        });
        screen.setOnTouchListener((v, e) -> { taps.onTouchEvent(e); return true; });
        getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        setContentView(root);
    }

    private LinearLayout row() {
        LinearLayout view = new LinearLayout(getContext());
        view.setGravity(Gravity.CENTER_VERTICAL);
        return view;
    }

    private LinearLayout column() {
        LinearLayout view = new LinearLayout(getContext());
        view.setOrientation(LinearLayout.VERTICAL);
        return view;
    }

    private LinearLayout.LayoutParams weight(float amount, int height) {
        return new LinearLayout.LayoutParams(0, height, amount);
    }

    private android.graphics.drawable.GradientDrawable fade(boolean top) {
        return new android.graphics.drawable.GradientDrawable(top ?
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM :
                android.graphics.drawable.GradientDrawable.Orientation.BOTTOM_TOP,
                new int[]{0xf2050a12, 0xa3050a12, 0x00050a12});
    }

    private TextView label(int size) {
        TextView text = new TextView(getContext());
        text.setSingleLine();
        text.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        text.setGravity(Gravity.CENTER_VERTICAL);
        text.setTextColor(Color.WHITE);
        text.setTypeface(style.regular);
        text.setTextSize(size);
        text.setPadding(dp(6), 0, dp(6), 0);
        return text;
    }

    private TextView action(String name, Runnable callback) {
        TextView view = label(15);
        view.setText(name);
        view.setGravity(Gravity.CENTER);
        view.setPadding(0, 0, 0, 0);
        view.setOnClickListener(v -> { showControls(); callback.run(); });
        return view;
    }

    private ImageButton icon(int id, String name, Runnable callback) {
        ImageButton view = new ImageButton(getContext());
        view.setBackgroundColor(Color.TRANSPARENT);
        view.setContentDescription(name);
        view.setImageResource(id);
        view.setColorFilter(Color.WHITE);
        view.setOnClickListener(v -> { showControls(); callback.run(); });
        return view;
    }

    private View jump(int seconds) {
        TextView view = new TextView(getContext()) {
            final android.graphics.Paint ink = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(android.graphics.Canvas canvas) {
                canvas.save();
                canvas.translate(getWidth() / 2f, getHeight() / 2f);
                if (seconds < 0) canvas.scale(-1, 1);
                ink.setColor(Color.WHITE);
                ink.setStrokeWidth(dp(2));
                ink.setStyle(android.graphics.Paint.Style.STROKE);
                canvas.drawArc(-dp(14), -dp(13), dp(14), dp(15), -45, 315, false, ink);
                canvas.drawLine(0, -dp(17), dp(5), -dp(13), ink);
                canvas.drawLine(dp(5), -dp(13), 0, -dp(9), ink);
                canvas.restore();
                super.onDraw(canvas);
            }
        };
        view.setText("10");
        view.setGravity(Gravity.CENTER);
        view.setTextSize(12);
        view.setTypeface(style.bold);
        view.setTextColor(Color.WHITE);
        view.setContentDescription(seconds < 0 ? "Back 10 seconds" : "Forward 10 seconds");
        view.setOnClickListener(v -> skip(seconds));
        return view;
    }

    private void skip(int seconds) {
        if (!prepared || video.getDuration() <= 0) return;
        video.seekTo(Math.max(0L, Math.min(video.getDuration(), video.getCurrentPosition() + seconds * 1000L)));
        showControls();
    }

    private void togglePlay() {
        if (!prepared) {
            if (video == null && toggle.isEnabled()) play(position);
            return;
        }
        if (video.isPlaying()) video.pause();
        else video.play();
        update();
        showControls();
    }

    private void chooseSpeed() {
        cancelHide();
        PopupMenu menu = new PopupMenu(getContext(), speed);
        for (int i = 0; i < SPEEDS.length; i++) {
            menu.getMenu().add(0, i, i, speedLabel(i)).setCheckable(true).setChecked(i == speedIndex);
        }
        menu.setOnMenuItemClickListener(item -> {
            speedIndex = item.getItemId();
            speed.setText(speedLabel(speedIndex));
            if (video != null) video.setPlaybackSpeed(SPEEDS[speedIndex]);
            return true;
        });
        menu.setOnDismissListener(p -> showControls());
        menu.show();
    }

    private String speedLabel(int i) {
        return Float.toString(SPEEDS[i]).replace(".0", "") + "×";
    }

    private void cycleRepeat() {
        repeatMode = (repeatMode + 1) % 3;
        repeat.setText(new String[]{"Repeat Off", "Repeat All", "Repeat One"}[repeatMode]);
        repeat.setTextColor(repeatMode == 0 ? Color.WHITE : BLUE);
    }

    private void scaleLabel() { scale.setText(crop ? "Fit" : "Fill"); }

    private void fit() {
        if (picture == null || aspect <= 0 || screen.getWidth() == 0 || screen.getHeight() == 0) return;
        int scaled = Math.round(screen.getHeight() * aspect);
        int width = crop ? Math.max(screen.getWidth(), scaled) : Math.min(screen.getWidth(), scaled);
        picture.setLayoutParams(new FrameLayout.LayoutParams(width, Math.round(width / aspect), Gravity.CENTER));
    }

    private final Runnable autoHide = () -> {
        if (prepared && video.isPlaying() && !dragging && !audio) hideControls();
    };

    private void cancelHide() { screen.removeCallbacks(autoHide); }

    private void showControls() {
        cancelHide();
        if (sheet.getVisibility() == View.VISIBLE) return;
        chrome.setVisibility(View.VISIBLE);
        if (prepared && video.isPlaying() && !audio) screen.postDelayed(autoHide, 3200);
    }

    private void hideControls() {
        cancelHide();
        if (prepared && !audio) chrome.setVisibility(View.GONE);
    }

    @Override public void onBackPressed() {
        if (sheet.getVisibility() == View.VISIBLE) showQueue(false);
        else super.onBackPressed();
    }

    private void showQueue(boolean open) {
        cancelHide();
        sheet.setVisibility(open ? View.VISIBLE : View.GONE);
        if (open) {
            chrome.setVisibility(View.GONE);
            search.setText("");
            list.setSelection(position);
        } else {
            org.telegram.messenger.AndroidUtilities.hideKeyboard(search);
            search.clearFocus();
            showControls();
        }
    }

    private void filter() {
        String q = search.getText().toString().trim().toLowerCase(Locale.ROOT);
        results.clear();
        for (int i = 0; i < queue.size(); i++) {
            if (q.isEmpty() || queue.get(i).name.toLowerCase(Locale.ROOT).contains(q)
                    || Integer.toString(i + 1).equals(q)) results.add(i);
        }
        empty.setVisibility(results.isEmpty() ? View.VISIBLE : View.GONE);
        ((BaseAdapter) list.getAdapter()).notifyDataSetChanged();
    }

    private View queueRow(int i, View recycled) {
        LinearLayout row = recycled == null ? row() : (LinearLayout) recycled;
        row.removeAllViews();
        StorageItem item = queue.get(i);
        row.setBackgroundColor(i == position ? 0xff1b3547 : Color.TRANSPARENT);
        row.setPadding(dp(14), dp(8), dp(12), dp(8));
        FrameLayout thumb = new FrameLayout(getContext());
        thumb.setBackgroundColor(0xff263546);
        ImageView media = new ImageView(getContext());
        media.setImageResource(isAudio(item) ? R.drawable.msg_filled_data_music : R.drawable.msg_video);
        media.setColorFilter(BLUE);
        thumb.addView(media, new FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER));
        preview.bind(item, thumb);
        row.addView(thumb, dp(68), dp(46));
        LinearLayout text = column();
        text.setPadding(dp(6), 0, 0, 0);
        TextView name = label(16);
        name.setText(item.name);
        TextView meta = label(13);
        meta.setTextColor(i == position ? BLUE : 0xffaebed0);
        meta.setText((i == position ? (failedTrack ? "Unavailable" : "Now Playing") : Integer.toString(i + 1))
                + (item.size > 0 ? "   ·   " + android.text.format.Formatter.formatShortFileSize(getContext(), item.size) : ""));
        text.addView(name, -1, dp(24));
        text.addView(meta, -1, dp(21));
        row.addView(text, weight(1, -2));
        return row;
    }

    private boolean isAudio(StorageItem item) {
        return item.mime != null && item.mime.startsWith("audio/") ||
                item.name.toLowerCase(Locale.ROOT).matches(".*\\.(mp3|flac|aac|m4a|wav|opus|ogg|amr|oga)");
    }

    private void reset() {
        generation++;
        cancelHide();
        picture = null;
        aspect = 0;
        screen.removeCallbacks(tick);
        prepared = dragging = false;
        if (video != null) video.releasePlayer(false);
        video = null;
        screen.removeAllViews();
        seek.setEnabled(false);
        seek.setProgress(0);
        seek.setSecondaryProgress(0);
        screen.setKeepScreenOn(false);
        time.setText("");
    }

    void play(int i) {
        if (!isShowing() || i < 0 || i >= queue.size()) return;
        reset();
        position = i;
        StorageItem item = queue.get(i);
        audio = isAudio(item);
        failedTrack = false;
        scale.setEnabled(!audio);
        scale.setAlpha(audio ? .4f : 1f);
        showControls();
        counter.setText((item.path.isEmpty() ? "My Files" : item.path) + "    ·    " + (i + 1) + " / " + queue.size());
        title.setText(item.name);
        previous.setEnabled(i > 0);
        next.setEnabled(i + 1 < queue.size());
        for (View v : new View[]{previous, next}) v.setAlpha(v.isEnabled() ? 1f : .4f);
        toggle.setEnabled(false);
        toggle.setImageResource(R.drawable.ic_action_play);
        toggle.setAlpha(.55f);
        hint.setText("Loading…");
        list.invalidateViews();

        loader.load(item);
    }

    boolean current(StorageItem item) {
        return isShowing() && queue.get(position) == item;
    }

    void stream(StorageItem item, int account, org.telegram.tgnet.TLRPC.Document document) {
        ready(item, Uri.parse("memory://media/" + item.id), () -> new ColdStorageStream(account, document));
    }

    void ready(StorageItem item, Uri uri) {
        ready(item, uri, null);
    }

    private void ready(StorageItem item, Uri uri, androidx.media3.datasource.DataSource.Factory source) {
        if (!isShowing() || queue.get(position) != item || video != null) return;
        int token = generation;
        if (uri == null) { advance(token, true); return; }
        VideoPlayer engine = new VideoPlayer();
        video = engine;
        TextureView texture = new TextureView(getContext());
        picture = texture;
        screen.addView(texture, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
        engine.setTextureView(texture);
        engine.handleAudioFocus(true);
        if (source != null) engine.setMemoryStreamSource(source);
        TextView status = label(17);
        status.setGravity(Gravity.CENTER_HORIZONTAL);
        status.setPadding(dp(20), dp(94), dp(20), 0);
        status.setText("Buffering…");
        status.setBackgroundColor(0x80000000);
        screen.addView(status, -1, -1);
        if (audio) {
            screen.setBackground(new android.graphics.drawable.GradientDrawable(
                    android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                    new int[]{0xff173a53, 0xff101c32, 0xff08101a}));
            status.setBackgroundColor(Color.TRANSPARENT);
        } else screen.setBackgroundColor(Color.BLACK);
        engine.setDelegate(new VideoPlayer.VideoPlayerDelegate() {
            private boolean hasPicture;


            @Override public void onStateChanged(boolean playing, int state) {
                if (token != generation) return;
                if (state == Player.STATE_ENDED) {
                    screen.post(() -> advance(token, false));
                    return;
                }
                screen.setKeepScreenOn(playing);
                if (state == Player.STATE_BUFFERING) {
                    hint.setText("Buffering…");
                    status.setVisibility(chrome.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
                    status.setText("Buffering…");
                } else if (state == Player.STATE_READY) {
                    prepared = true;
                    toggle.setAlpha(1f);
                    hint.setText("");
                    showControls();
                    toggle.setEnabled(true);
                    seek.setEnabled(engine.getDuration() > 0);
                    status.setText(audio ? "♫   " + item.name : "");
                    status.setVisibility(hasPicture ? View.GONE : View.VISIBLE);
                    update();
                }
            }

            @Override public void onError(VideoPlayer source, Exception error) {
                screen.post(() -> advance(token, true));
            }

            @Override public void onVideoSizeChanged(int w, int h, int rotation, float pixelRatio) {
                if (token != generation || w <= 0 || h <= 0) return;
                aspect = w * pixelRatio / h;
                if (rotation == 90 || rotation == 270) aspect = 1f / aspect;
                texture.post(ColdStoragePlayer.this::fit);
            }

            @Override public void onRenderedFirstFrame() {
                if (generation != token) return;
                hasPicture = true;
                status.setVisibility(View.GONE);
            }
        });
        try {
            engine.preparePlayer(uri, "other");
            engine.setPlaybackSpeed(SPEEDS[speedIndex]);
            engine.play();
        } catch (RuntimeException error) {
            advance(token, true);
        }
    }

    private void advance(int token, boolean failed) {
        if (token != generation || !isShowing()) return;
        reset();
        toggle.setEnabled(true);
        failedTrack = failed;
        toggle.setAlpha(1f);
        toggle.setImageResource(R.drawable.ic_action_play);
        toggle.setContentDescription(failed ? "Retry" : "Replay");
        hint.setText(failed ? "Tap Play to retry" : "Replay");
        showControls();
        time.setText(failed ? "Unavailable" : "Finished");
        int following = ColdStoragePlaylist.following(position, queue.size(), repeatMode, failed);
        if (following >= 0) {
            int expected = generation;
            screen.postDelayed(() -> {
                if (expected == generation) play(following);
            }, failed ? 800 : 0);
        }
    }

    private static String clock(long millis) {
        long seconds = Math.max(0L, millis / 1000);
        if (seconds >= 3600) return String.format(Locale.ROOT, "%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60);
        return String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60);
    }

    private final Runnable tick = this::update;

    private void update() {
        if (!prepared) return;
        long duration = video.getDuration(), current = video.getCurrentPosition();
        seek.setSecondaryProgress(video.getBufferedPercentage() * 10);
        if (!dragging) time.setText(clock(current) + " / " + clock(duration));
        if (!dragging && duration > 0) seek.setProgress((int) (current * 1000L / duration));
        toggle.setImageResource(video.isPlaying() ? R.drawable.ic_action_pause : R.drawable.ic_action_play);
        toggle.setContentDescription(video.isPlaying() ? "Pause" : "Play");
        screen.removeCallbacks(tick);
        screen.postDelayed(tick, 500);
    }

    @Override protected void onStop() {
        reset();
        super.onStop();
    }
}
