package org.telegram.ui;

import android.app.Dialog;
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
    private final TextView title, counter, toggle, time, previous, next;
    private final SeekBar seek;
    private VideoPlayer video;
    private int position, generation;
    private boolean prepared, dragging;

    ColdStoragePlayer(Context context, ColdStorageSurface style, ArrayList<StorageItem> queue, Loader loader) {
        super(context, android.R.style.Theme_Material_NoActionBar);
        this.style = style;
        this.queue = queue;
        this.loader = loader;
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xff10151e);
        LinearLayout bar = new LinearLayout(context);
        counter = label(15);
        bar.addView(counter, new LinearLayout.LayoutParams(0, -1, 1));
        bar.addView(button("Close", this::dismiss), new LinearLayout.LayoutParams(-2, -1));
        root.addView(bar, -1, dp(50));
        screen = new FrameLayout(context);
        screen.setBackgroundColor(Color.BLACK);
        root.addView(screen, new LinearLayout.LayoutParams(-1, 0, 4));
        title = label(20);
        title.setTypeface(style.heading);
        root.addView(title, -1, dp(40));
        LinearLayout timeline = new LinearLayout(context);
        seek = new SeekBar(context);
        seek.setMax(1000);
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onStartTrackingTouch(SeekBar bar) { dragging = true; }
            public void onStopTrackingTouch(SeekBar bar) {
                dragging = false;
                if (prepared) video.seekTo(video.getDuration() * bar.getProgress() / 1000);
            }
            public void onProgressChanged(SeekBar bar, int value, boolean user) {}
        });
        time = label(13);
        timeline.addView(seek, new LinearLayout.LayoutParams(0, -1, 1));
        timeline.addView(time, -2, -1);
        root.addView(timeline, -1, dp(38));
        LinearLayout controls = new LinearLayout(context);
        previous = button("Previous", () -> play(position - 1));
        next = button("Next", () -> play(position + 1));
        toggle = button("Play", () -> {
            if (!prepared) { play(position); return; }
            if (video.isPlaying()) video.pause();
            else video.play();
            update();
        });
        for (View control : new View[]{previous, toggle, next})
            controls.addView(control, new LinearLayout.LayoutParams(0, -1, 1));
        root.addView(controls, -1, dp(50));
        list = new ListView(context);
        list.setAdapter(new BaseAdapter() {
            public int getCount() { return queue.size(); }
            public Object getItem(int i) { return queue.get(i); }
            public long getItemId(int i) { return i; }
            public View getView(int i, View recycled, ViewGroup parent) {
                TextView row = recycled == null ? label(16) : (TextView) recycled;
                row.setMinHeight(dp(50));
                row.setText((i + 1) + "    " + queue.get(i).name);
                row.setTextColor(i == position ? 0xff83ccff : Color.WHITE);
                row.setBackgroundColor(i == position ? 0xff1d3045 : Color.TRANSPARENT);
                return row;
            }
        });
        list.setOnItemClickListener((parent, view, i, id) -> play(i));
        root.addView(list, new LinearLayout.LayoutParams(-1, 0, 3));
        setContentView(root);
    }

    private TextView label(int size) {
        TextView text = new TextView(getContext());
        text.setSingleLine();
        text.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        text.setGravity(Gravity.CENTER_VERTICAL);
        text.setTextColor(Color.WHITE);
        text.setTypeface(style.regular);
        text.setTextSize(size);
        text.setPadding(dp(16), 0, dp(16), 0);
        return text;
    }

    private TextView button(String name, Runnable action) {
        TextView button = label(16);
        button.setText(name);
        button.setGravity(Gravity.CENTER);
        button.setTextColor(0xff83ccff);
        button.setOnClickListener(v -> action.run());
        return button;
    }

    private void reset() {
        generation++;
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
        counter.setText("Play Queue   ·   " + (i + 1) + " / " + queue.size());
        title.setText(item.name);
        previous.setEnabled(i > 0);
        next.setEnabled(i + 1 < queue.size());
        for (View v : new View[]{previous, next}) v.setAlpha(v.isEnabled() ? 1f : .4f);
        toggle.setEnabled(false);
        toggle.setText("Loading…");
        list.invalidateViews();
        list.setSelection(i);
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
        screen.addView(texture, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
        engine.setTextureView(texture);
        engine.handleAudioFocus(true);
        if (source != null) engine.setMemoryStreamSource(source);
        TextView status = label(17);
        status.setGravity(Gravity.CENTER);
        status.setText("Buffering…");
        status.setBackgroundColor(0x80000000);
        screen.addView(status, -1, -1);
        engine.setDelegate(new VideoPlayer.VideoPlayerDelegate() {
            private boolean hasPicture;
            private float ratio;

            @Override public void onStateChanged(boolean playing, int state) {
                if (token != generation) return;
                if (state == Player.STATE_ENDED) {
                    screen.post(() -> advance(token, false));
                    return;
                }
                screen.setKeepScreenOn(playing);
                if (state == Player.STATE_BUFFERING) {
                    status.setVisibility(View.VISIBLE);
                    status.setText("Buffering…");
                } else if (state == Player.STATE_READY) {
                    prepared = true;
                    toggle.setEnabled(true);
                    seek.setEnabled(engine.getDuration() > 0);
                    status.setText("♫   " + item.name);
                    status.setVisibility(hasPicture ? View.GONE : View.VISIBLE);
                    update();
                }
            }

            @Override public void onError(VideoPlayer source, Exception error) {
                screen.post(() -> advance(token, true));
            }

            private void fit() {
                if (generation != token || ratio <= 0 || screen.getWidth() == 0 || screen.getHeight() == 0) return;
                int width = Math.min(screen.getWidth(), Math.round(screen.getHeight() * ratio));
                texture.setLayoutParams(new FrameLayout.LayoutParams(width, Math.round(width / ratio), Gravity.CENTER));
            }

            @Override public void onVideoSizeChanged(int w, int h, int rotation, float pixelRatio) {
                if (token != generation || w <= 0 || h <= 0) return;
                ratio = w * pixelRatio / h;
                if (rotation == 90 || rotation == 270) ratio = 1f / ratio;
                texture.post(this::fit);
            }

            @Override public void onRenderedFirstFrame() {
                if (generation != token) return;
                hasPicture = true;
                status.setVisibility(View.GONE);
            }
        });
        try {
            engine.preparePlayer(uri, "other");
            engine.play();
        } catch (RuntimeException error) {
            advance(token, true);
        }
    }

    private void advance(int token, boolean failed) {
        if (token != generation || !isShowing()) return;
        reset();
        toggle.setEnabled(true);
        toggle.setText("Replay");
        time.setText(failed ? "Unavailable" : "Finished");
        if (position + 1 < queue.size()) {
            int expected = generation;
            screen.postDelayed(() -> {
                if (expected == generation) play(position + 1);
            }, failed ? 800 : 0);
        }
    }

    private static String clock(long millis) {
        long seconds = Math.max(0L, millis / 1000);
        return String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60);
    }

    private final Runnable tick = this::update;

    private void update() {
        if (!prepared) return;
        long duration = video.getDuration(), current = video.getCurrentPosition();
        seek.setSecondaryProgress(video.getBufferedPercentage() * 10);
        time.setText(clock(current) + " / " + clock(duration));
        if (!dragging && duration > 0) seek.setProgress((int) (current * 1000L / duration));
        toggle.setText(video.isPlaying() ? "Pause" : "Play");
        screen.removeCallbacks(tick);
        screen.postDelayed(tick, 500);
    }

    @Override protected void onStop() {
        reset();
        super.onStop();
    }
}
