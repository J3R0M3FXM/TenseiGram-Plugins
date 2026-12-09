package org.telegram.messenger;

import android.app.Dialog;
import android.view.WindowManager;

/** Keeps each successor above StoryRecorder and releases the recorder only once. */
public final class TenseiStoryPromptFlow {
    private Dialog active;
    private boolean finished;
    private final Runnable closed;
    public TenseiStoryPromptFlow(Runnable closed) { this.closed = closed; }
    public void show(Dialog next) {
        if (finished) return;
        active = next;
        next.getWindow().setType(WindowManager.LayoutParams.LAST_APPLICATION_WINDOW);
        next.setOnDismissListener(dialog -> { if (active == next) finish(); });
        next.show();
    }
    public void finish() {
        if (finished) return;
        finished = true;
        closed.run();
    }
}
