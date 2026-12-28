package org.telegram.ui;

import android.app.Dialog;
import org.telegram.messenger.R;
import android.content.Context;
import android.graphics.Color;
import android.net.Uri;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.MotionEvent;
import com.google.android.gms.cast.framework.CastSession;
import com.google.android.gms.cast.framework.CastContext;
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
    private final ImageButton toggle, previous, next, errorDetails;
    private String lastFailure;
    private final ProgressBar seek;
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
        errorDetails = icon(R.drawable.msg_info, "Playback Error Details", this::showErrorDetails);
        errorDetails.setVisibility(View.GONE);
        top.addView(errorDetails, dp(48), dp(52));
        castButton = icon(R.drawable.menu_video_chromecast, "Cast", this::castMenu);
        top.addView(castButton, dp(48), dp(52));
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
        transport.addView(toggle, dp(62), dp(62));
        transport.addView(next, weight(1, dp(56)));
        chrome.addView(transport, new FrameLayout.LayoutParams(
                Math.min(dp(252), context.getResources().getDisplayMetrics().widthPixels), dp(72), Gravity.CENTER));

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
        seek = new ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal);
        seek.setMax(1000);
        seek.setPadding(dp(9), 0, dp(9), 0);
        seek.setProgressTintList(android.content.res.ColorStateList.valueOf(BLUE));
        seek.setIndeterminate(false);
        seek.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(0x66ffffff));
        seek.setSecondaryProgressTintList(android.content.res.ColorStateList.valueOf(0xb0ffffff));
        bottom.addView(seek, -1, dp(12));
        LinearLayout tools = row();
        speed = action("1×", this::chooseSpeed);
        scale = action("Fill", () -> {
            zoom = 1;
            panX = panY = 0;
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
        feedback = label(17);
        feedback.setBackgroundColor(0xcc0c1521);
        feedback.setGravity(Gravity.CENTER);
        feedback.setPadding(dp(16), dp(8), dp(16), dp(8));
        feedback.setVisibility(View.GONE);
        FrameLayout.LayoutParams notification = new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER_HORIZONTAL | Gravity.TOP);
        notification.topMargin = dp(86);
        root.addView(feedback, notification);
        screen.setOnTouchListener(new Touch(taps));
        screen.setContentDescription("Swipe left or right to seek. Use two fingers to pan or pinch to zoom.");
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

    private void immersive() {
        Window window = getWindow();
        if (window == null || !isShowing() || sheet.getVisibility() == View.VISIBLE) return;
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            android.view.WindowInsetsController bars = window.getInsetsController();
            if (bars != null) {
                bars.setSystemBarsBehavior(android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                bars.hide(android.view.WindowInsets.Type.systemBars());
            }
        } else {
            window.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
        }
    }

    @Override public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        if (focus && sheet != null) immersive();
    }

    private float zoom = 1, panX, panY, gain = 1;
    private TextView feedback;
    private final Runnable clearFeedback = () -> feedback.setVisibility(View.GONE);

    private void feedback(String text) {
        feedback.removeCallbacks(clearFeedback);
        feedback.setText(text);
        feedback.setVisibility(View.VISIBLE);
        feedback.postDelayed(clearFeedback, 950);
    }

    private void transform() {
        if (picture == null) return;
        panX = ColdStorageControls.pan(panX, picture.getWidth(), screen.getWidth(), zoom);
        panY = ColdStorageControls.pan(panY, picture.getHeight(), screen.getHeight(), zoom);
        picture.setScaleX(zoom);
        picture.setScaleY(zoom);
        picture.setTranslationX(panX);
        picture.setTranslationY(panY);
    }

    private float brightness() {
        float value = getWindow().getAttributes().screenBrightness;
        if (value >= 0) return value;
        return android.provider.Settings.System.getInt(getContext().getContentResolver(),
                android.provider.Settings.System.SCREEN_BRIGHTNESS, 128) / 255f;
    }

    private enum Gesture { NONE, SEEK, LIGHT, SOUND, MULTI, ZOOM, IGNORE }

    private final class Touch implements View.OnTouchListener {
        final android.view.GestureDetector taps;
        final int slop = android.view.ViewConfiguration.get(getContext()).getScaledTouchSlop();
        Gesture mode = Gesture.NONE;
        float x, y, base, startPanX, startPanY, span, initialZoom;
        long origin, target;
        int track;

        Touch(android.view.GestureDetector taps) { this.taps = taps; }

        private float distance(MotionEvent event) {
            return (float) Math.hypot(event.getX(0) - event.getX(1), event.getY(0) - event.getY(1));
        }

        private void preview(float dx, float width) {
            if (duration() <= 0) return;
            dragging = true;
            target = ColdStorageControls.seek(origin, duration(), dx, width);
            seek.setProgress((int) (target * 1000 / duration()));
            time.setText(clock(target) + " / " + clock(duration()));
            feedback(clock(target) + "   /   " + clock(duration()));
        }

        @Override public boolean onTouch(View view, MotionEvent e) {
            int action = e.getActionMasked();
            float width = view.getWidth(), height = view.getHeight();
            if (action == MotionEvent.ACTION_DOWN) {
                track = generation;
                mode = Gesture.NONE;
                x = e.getX();
                y = e.getY();
                startPanX = panX;
                startPanY = panY;
                origin = target = prepared ? elapsed() : 0;
            }
            if (track != generation) return true;
            taps.onTouchEvent(e);
            if (sheet.getVisibility() == View.VISIBLE || !prepared) return true;
            if (action == MotionEvent.ACTION_POINTER_DOWN && e.getPointerCount() == 2) {
                dragging = false;
                cancelHide();
                update();
                mode = Gesture.MULTI;
                x = (e.getX(0) + e.getX(1)) / 2;
                y = (e.getY(0) + e.getY(1)) / 2;
                initialZoom = zoom;
                span = Math.max(1, distance(e));
                startPanX = panX;
                startPanY = panY;
            } else if (action == MotionEvent.ACTION_MOVE && mode != Gesture.IGNORE) {
                float dx = e.getX() - x, dy = e.getY() - y;
                if (e.getPointerCount() >= 2) {
                    float current = distance(e);
                    dx = (e.getX(0) + e.getX(1)) / 2 - x;
                    dy = (e.getY(0) + e.getY(1)) / 2 - y;
                    if (mode == Gesture.MULTI) {
                        // Two fingers always transform the image. Keep seeking
                        // on one finger at every zoom level, without moving it.
                        if (!audio && (Math.abs(current - span) > slop
                                || Math.max(Math.abs(dx), Math.abs(dy)) > slop)) mode = Gesture.ZOOM;
                    }
                    if (mode == Gesture.ZOOM) {
                        zoom = ColdStorageControls.clamp(initialZoom * current / span, 1, 5);
                        float ratio = zoom / initialZoom;
                        panX = startPanX * ratio + (x - width / 2) * (1 - ratio) + dx;
                        panY = startPanY * ratio + (y - height / 2) * (1 - ratio) + dy;
                        transform();
                        feedback(String.format(Locale.ROOT, "%.1f×", zoom));
                    }
                    return true;
                }
                if (mode == Gesture.NONE && Math.max(Math.abs(dx), Math.abs(dy)) > slop) {
                    cancelHide();
                    if (Math.abs(dx) > Math.abs(dy)) mode = Gesture.SEEK;
                    else {
                        mode = x < width / 2 ? Gesture.LIGHT : Gesture.SOUND;
                        base = mode == Gesture.LIGHT ? brightness() : volume();
                    }
                }
                if (mode == Gesture.SEEK) preview(dx, width);
                else if (mode == Gesture.LIGHT) {
                    android.view.WindowManager.LayoutParams attrs = getWindow().getAttributes();
                    attrs.screenBrightness = ColdStorageControls.clamp(base - dy * 1.5f / height, .02f, 1);
                    getWindow().setAttributes(attrs);
                    feedback("Brightness   " + Math.round(attrs.screenBrightness * 100) + "%");
                } else if (mode == Gesture.SOUND) {
                    adjustVolume(base - dy * 2 / height);
                }
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL
                    || action == MotionEvent.ACTION_POINTER_UP) {
                if (mode == Gesture.SEEK && dragging && action != MotionEvent.ACTION_CANCEL) seekTo(target);
                dragging = false;
                if (mode != Gesture.NONE && chrome.getVisibility() == View.VISIBLE) showControls();
                mode = Gesture.IGNORE;
            }
            return true;
        }
    }

    private ColdStorageCast cast;
    private CastSession selectedSession;
    private Uri currentUri;
    private androidx.media3.datasource.DataSource.Factory currentSource;
    private ImageButton castButton;
    private long waitUntil;
    private long lastCastTime;
    private boolean lastPlaying;
    private androidx.mediarouter.app.MediaRouteChooserDialog chooser;

    private void castMenu() {
        cancelHide();
        if (cast != null) {
            stopCasting(true);
            feedback("Playing on this device");
            return;
        }
        if (!prepared) { feedback("Wait for playback to start"); return; }
        try {
            CastContext context = CastContext.getSharedInstance(getContext());
            CastSession connected = context.getSessionManager().getCurrentCastSession();
            if (connected != null && connected.isConnected()) {
                castTo(connected);
                return;
            }
            chooser = new androidx.mediarouter.app.MediaRouteChooserDialog(getContext());
            chooser.setRouteSelector(context.getMergedSelector());
            chooser.setOnDismissListener(dialog -> {
                chooser = null;
                if (!isShowing()) return;
                waitUntil = android.os.SystemClock.elapsedRealtime() + 15000;
                screen.post(connectCast);
                showControls();
            });
            chooser.show();
        } catch (Exception unavailable) {
            feedback("Google Cast is unavailable");
        }
    }

    private final Runnable connectCast = new Runnable() {
        @Override public void run() {
            if (!isShowing() || android.os.SystemClock.elapsedRealtime() >= waitUntil) return;
            try {
                CastSession session = CastContext.getSharedInstance(getContext())
                        .getSessionManager().getCurrentCastSession();
                if (session != null && session.isConnected() && prepared) castTo(session);
                else screen.postDelayed(this, 400);
            } catch (Exception unavailable) { feedback("Cast connection failed"); }
        }
    };

    private void castTo(CastSession session) {
        if (cast != null || !prepared) return;
        try {
            if (!session.isConnected()) throw new java.io.IOException();
            lastCastTime = video.getCurrentPosition();
            lastPlaying = video.isPlaying();
            cast = new ColdStorageCast(session, currentUri, currentSource, queue.get(position),
                    lastCastTime, lastPlaying, SPEEDS[speedIndex]);
            selectedSession = session;
            video.pause();
            castButton.setColorFilter(BLUE);
            castButton.setContentDescription("Stop casting");
            hint.setText("Casting");
            showControls();
        } catch (Exception error) {
            selectedSession = null;
            feedback("Cannot cast this file");
        }
    }

    private void stopCasting(boolean resume) {
        selectedSession = null;
        if (cast == null) return;
        ColdStorageCast old = cast;
        cast = null;
        old.release();
        castButton.setColorFilter(Color.WHITE);
        castButton.setContentDescription("Cast");
        hint.setText("");
        if (resume && prepared) {
            video.seekTo(lastCastTime);
            if (lastPlaying) video.play();
            showControls();
        }
    }

    private long duration() { return video == null ? 0 : video.getDuration(); }
    private long elapsed() { return cast == null ? video.getCurrentPosition() : cast.position(); }
    private boolean playing() { return cast == null ? video != null && video.isPlaying() : cast.playing(); }
    private void seekTo(long target) {
        if (cast != null) cast.seek(target);
        else if (video != null) video.seekTo(target);
    }

    private float volume() { return cast == null ? gain : cast.volume(); }

    private void adjustVolume(float value) {
        float level = ColdStorageControls.clamp(value, 0f, cast == null ? 2f : 1f);
        if (cast == null) {
            gain = level;
            video.setPlaybackGain(gain);
        } else cast.volume(level);
        feedback((level > 1 ? "Boost   " : "Volume   ") + Math.round(level * 100) + "%");
    }

    private void skip(int seconds) {
        if (!prepared || video.getDuration() <= 0) return;
        seekTo(Math.max(0L, Math.min(duration(), elapsed() + seconds * 1000L)));
        showControls();
    }

    private void togglePlay() {
        if (!prepared) {
            if (video == null && toggle.isEnabled()) play(position);
            return;
        }
        if (cast != null) cast.toggle();
        else if (video.isPlaying()) video.pause();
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
            if (cast != null) cast.speed(SPEEDS[speedIndex]);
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
        picture.post(this::transform);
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
        immersive();
        if (prepared && !audio && cast == null) chrome.setVisibility(View.GONE);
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
            screen.postDelayed(this::immersive, 250);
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
        if (cast != null) {
            cast.release();
            cast = null;
        }
        currentSource = null;
        currentUri = null;
        zoom = 1f;
        panX = panY = 0;
        feedback.setVisibility(View.GONE);
        cancelHide();
        picture = null;
        aspect = 0;
        screen.removeCallbacks(tick);
        prepared = dragging = false;
        if (video != null) video.releasePlayer(false);
        video = null;
        screen.removeAllViews();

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

    int requestGeneration() { return generation; }

    boolean current(StorageItem item, int expectedGeneration) {
        return generation == expectedGeneration && current(item);
    }

    void unavailable(StorageItem item, int expectedGeneration, String code) {
        if (current(item, expectedGeneration)) advance(expectedGeneration, true, ColdStorageStream.safeCode(code));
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
        currentUri = uri;
        currentSource = source != null ? source : () -> new androidx.media3.datasource.ContentDataSource(getContext());
        VideoPlayer engine = new VideoPlayer();
        engine.setPlaybackGain(gain);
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
                    hint.setText(cast == null ? "" : "Casting");
                    showControls();
                    toggle.setEnabled(true);

                    status.setText(audio ? "♫   " + item.name : "");
                    status.setVisibility(hasPicture ? View.GONE : View.VISIBLE);
                    if (selectedSession != null && cast == null) {
                        screen.post(() -> {
                            if (token == generation && selectedSession != null && cast == null) castTo(selectedSession);
                        });
                    }
                    update();
                }
            }

            @Override public void onError(VideoPlayer source, Exception error) {
                screen.post(() -> advance(token, true, ColdStorageFailure.describe(error)));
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
            advance(token, true, ColdStorageFailure.describe(error));
        }
    }

    private void showErrorDetails() {
        if (lastFailure == null) return;
        final String details = "OneGram " + org.telegram.messenger.BuildConfig.BUILD_VERSION_STRING
                + " · Cold Storage\n" + lastFailure;
        new android.app.AlertDialog.Builder(getContext())
                .setTitle("Playback Error Details")
                .setMessage(details)
                .setPositiveButton("Copy Details", (dialog, which) -> copyError(details))
                .setNegativeButton("Close", null)
                .show();
    }

    private void copyError(String details) {
        android.content.ClipboardManager clipboard = (android.content.ClipboardManager)
                getContext().getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard != null) {
            clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Cold Storage Error", details));
            feedback("Error Details Copied");
        }
    }

    private void advance(int token, boolean failed) {
        advance(token, failed, "MEDIA_PLAYBACK_FAILED");
    }

    private void advance(int token, boolean failed, String reason) {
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
        if (failed) {
            lastFailure = reason;
            errorDetails.setVisibility(View.VISIBLE);
            TextView problem = label(16);
            problem.setSingleLine(false);
            problem.setMaxLines(9);
            problem.setGravity(Gravity.CENTER);
            problem.setText("Unable to play this file\n" + reason);
            problem.setPadding(dp(24), dp(16), dp(24), dp(16));
            FrameLayout.LayoutParams message = new FrameLayout.LayoutParams(-1, -2, Gravity.TOP);
            message.topMargin = dp(112);
            screen.addView(problem, message);
            problem.setTextIsSelectable(true);
            problem.setContentDescription("Playback Error Details. Tap to copy.");
            problem.setOnClickListener(v -> showErrorDetails());
        }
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
        if (cast != null) {
            if (cast.finished()) { advance(generation, false); return; }
            if (cast.lost()) {
                stopCasting(true);
                feedback("Cast disconnected");
            } else {
                lastCastTime = cast.position();
                lastPlaying = cast.playing();
            }
        }
        long duration = duration(), current = elapsed();
        seek.setSecondaryProgress(cast == null ? video.getBufferedPercentage() * 10 : 0);
        if (!dragging) time.setText(clock(current) + " / " + clock(duration));
        if (!dragging && duration > 0) seek.setProgress((int) (current * 1000L / duration));
        toggle.setImageResource(playing() ? R.drawable.ic_action_pause : R.drawable.ic_action_play);
        toggle.setContentDescription(playing() ? "Pause" : "Play");
        screen.removeCallbacks(tick);
        screen.postDelayed(tick, 500);
    }

    @Override protected void onStop() {
        if (chooser != null) {
            chooser.setOnDismissListener(null);
            chooser.dismiss();
            chooser = null;
        }
        screen.removeCallbacks(connectCast);
        selectedSession = null;
        reset();
        super.onStop();
    }
}
