package org.telegram.ui;

import android.content.Context;
import android.view.View;
import android.widget.FrameLayout;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class NativeFooterTest {
    @Test public void nativeNavigationAlwaysEndsAtFooter() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
            float density = context.getResources().getDisplayMetrics().density;
            for (int widthDp : new int[] {320, 430}) {
                FrameLayout dock = new FrameLayout(context);
                View buttons = new View(context);
                int navHeight = Math.round(70 * density);
                ProprietaryFooterView.addBelowNavigation(dock, buttons, navHeight);
                int width = Math.round(widthDp * density);
                int headroom = Math.round(ProprietaryFooterView.NAVIGATION_HEADROOM_DP * density);
                int height = headroom + navHeight + Math.round(ProprietaryFooterView.HEIGHT_DP * density);
                dock.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY));
                dock.layout(0, 0, width, height);
                ProprietaryFooterView footer = (ProprietaryFooterView) dock.getChildAt(1);
                assertEquals(headroom, buttons.getTop());
                assertFalse(dock.getClipChildren());
                assertFalse(dock.getClipToPadding());
                assertEquals(buttons.getBottom(), footer.getTop());
                assertEquals(height, footer.getBottom());
                assertEquals(width, footer.getWidth());
                for (int[] colors : new int[][] {{0xff1d2935,0xffedf3f9}, {0xffffffff,0xff1c1c1e}}) {
                    boolean dark = colors[0] == 0xff1d2935;
                    footer.setThemeColors(colors[0], colors[1], dark);
                    assertEquals(dark ? 0xff2aabee : colors[1], footer.getCurrentTextColor());
                    assertEquals(colors[0], ((android.graphics.drawable.ColorDrawable) footer.getBackground()).getColor());
                    assertEquals(ProprietaryFooterView.NOTICE, footer.getText().toString());
                    assertEquals(buttons.getBottom(), footer.getTop());
                }
                assertTrue(footer.getPaint().measureText(ProprietaryFooterView.NOTICE) <= width-footer.getPaddingLeft()-footer.getPaddingRight()+1);
            }
        });
    }
}
