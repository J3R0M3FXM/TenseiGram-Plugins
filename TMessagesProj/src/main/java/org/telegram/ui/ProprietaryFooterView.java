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
    public static final int TELEGRAM_BLUE = 0xff2aabee;
    public static final int NAVIGATION_HEADROOM_DP = 8;
    public static final String NOTICE = "USE OF PRIME SYSTEM IS PROPRIETARY. DO NOT DISTRIBUTE OR COPY.";
    private static final int BRAND_FOOTER_BACKGROUND = 0xff0f172a;
    private static final int BRAND_FOOTER_TEXT = 0xffffffff;
    private static Typeface robotoCondensedSemibold;

    public static ProprietaryFooterView addBelowNavigation(FrameLayout container, View navigation, int navigationHeightPx) {
        // Reserve space for icon animation and unread-badge overdraw above the row.
        int headroom = Math.round(NAVIGATION_HEADROOM_DP * container.getResources().getDisplayMetrics().density);
        container.setPadding(container.getPaddingLeft(), headroom, container.getPaddingRight(), container.getPaddingBottom());
        container.setClipChildren(false);
        container.setClipToPadding(false);
        int footerHeight = Math.round(HEIGHT_DP * container.getResources().getDisplayMetrics().density);
        FrameLayout.LayoutParams nav = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, navigationHeightPx, Gravity.BOTTOM);
        nav.bottomMargin = footerHeight;
        container.addView(navigation, nav);
        ProprietaryFooterView footer = new ProprietaryFooterView(container.getContext());
        container.addView(footer, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, footerHeight, Gravity.BOTTOM));
        return footer;
    }

    public ProprietaryFooterView(Context context) {
        super(context);
        setText(NOTICE);
        setSingleLine(true);
        setGravity(Gravity.CENTER);
        setIncludeFontPadding(false);
        if (robotoCondensedSemibold == null) {
            try {
                Typeface family = Typeface.createFromAsset(context.getAssets(), "fonts/RobotoCondensed-Variable.ttf");
                if (android.os.Build.VERSION.SDK_INT >= 28) {
                    robotoCondensedSemibold = Typeface.create(family, 600, false);
                } else if (android.os.Build.VERSION.SDK_INT >= 26) {
                    robotoCondensedSemibold = new Typeface.Builder(context.getAssets(), "fonts/RobotoCondensed-Variable.ttf")
                            .setFontVariationSettings("'wght' 600").build();
                } else {
                    robotoCondensedSemibold = family;
                }
            } catch (Exception ignored) {
                robotoCondensedSemibold = Typeface.DEFAULT_BOLD;
            }
        }
        setTypeface(robotoCondensedSemibold);
        setTextColor(BRAND_FOOTER_TEXT);
        setBackgroundColor(BRAND_FOOTER_BACKGROUND);
        int horizontal = Math.round(6 * getResources().getDisplayMetrics().density);
        setPadding(horizontal, 0, horizontal, 0);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
    }

    public void setThemeColors(int background, int text, boolean dark) {
        // PRIME's web footer and native dock use one fixed light-brand strip.
        // Do not inherit OneGram's account theme here: that made Shop, Admin,
        // and the native dock render three different footer treatments.
        setBackgroundColor(BRAND_FOOTER_BACKGROUND);
        setTextColor(BRAND_FOOTER_TEXT);
    }

    @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        float available = w - getPaddingLeft() - getPaddingRight();
        if (available <= 0) return;
        float target = 18 * getResources().getDisplayMetrics().scaledDensity;
        getPaint().setTextSize(target);
        float measured = getPaint().measureText(NOTICE);
        if (measured <= 0) return;
        float textSize = Math.min(target, target * available / measured);
        setTextSize(TypedValue.COMPLEX_UNIT_PX, textSize);
        getPaint().setTextSize(textSize);
        float fittedWidth = getPaint().measureText(NOTICE);
        float trackingPx = Math.max(0, available - fittedWidth) / Math.max(1, NOTICE.length() - 1);
        setLetterSpacing(trackingPx / textSize);
    }
}
