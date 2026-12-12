package org.telegram.ui;

import android.content.Context;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.TextView;
import android.widget.FrameLayout;
import android.view.View;
import android.view.ViewGroup;

/** Shared single-line notice, always placed below native navigation buttons. */
public final class ProprietaryFooterView extends TextView {
    public static final int HEIGHT_DP = 26;
    public static final int NAVIGATION_HEADROOM_DP = 8;
    public static final String NOTICE = "USE OF PRIME SYSTEM IS PROPRIETARY. DO NOT DISTRIBUTE OR COPY.";

    public static void addBelowNavigation(FrameLayout container, View navigation, int navigationHeightPx) {
        // Reserve space for icon animation and unread-badge overdraw above the row.
        int headroom = Math.round(NAVIGATION_HEADROOM_DP * container.getResources().getDisplayMetrics().density);
        container.setPadding(container.getPaddingLeft(), headroom, container.getPaddingRight(), container.getPaddingBottom());
        container.setClipChildren(false);
        container.setClipToPadding(false);
        int footerHeight = Math.round(HEIGHT_DP * container.getResources().getDisplayMetrics().density);
        FrameLayout.LayoutParams nav = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, navigationHeightPx, Gravity.BOTTOM);
        nav.bottomMargin = footerHeight;
        container.addView(navigation, nav);
        container.addView(new ProprietaryFooterView(container.getContext()),
            new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, footerHeight, Gravity.BOTTOM));
    }

    public ProprietaryFooterView(Context context) {
        super(context);
        setText(NOTICE);
        setSingleLine(true);
        setGravity(Gravity.CENTER);
        setIncludeFontPadding(false);
        setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        setTextColor(0xff011830);
        setBackgroundColor(0xfff7f8fa);
        int horizontal = Math.round(6 * getResources().getDisplayMetrics().density);
        setPadding(horizontal, 0, horizontal, 0);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
    }

    @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        float available = w - getPaddingLeft() - getPaddingRight();
        if (available <= 0) return;
        getPaint().setTextSize(100);
        float measured = getPaint().measureText(NOTICE);
        if (measured > 0) setTextSize(TypedValue.COMPLEX_UNIT_PX,
            Math.min(18 * getResources().getDisplayMetrics().scaledDensity, available * 100 / measured));
    }
}
