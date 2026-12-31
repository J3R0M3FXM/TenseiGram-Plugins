package org.telegram.ui;

import static org.junit.Assert.*;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.view.View;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.io.*;
import org.telegram.ui.ActionBar.Theme;

@RunWith(AndroidJUnit4.class)
public class ColdStorageLayoutTest {
    @Test public void storageAtPhoneWidths() {
        android.app.Instrumentation runner = InstrumentationRegistry.getInstrumentation();
        runner.runOnMainSync(() -> {
            Context c = new android.view.ContextThemeWrapper(runner.getTargetContext(), android.R.style.Theme_Material_Light_NoActionBar);
            for (int width : new int[]{320, 412, 430}) {
                render(c,width,width==430,true);
                render(c,width,width==430,false);
            }
        });
    }

    @Test public void itemDetailsWrapPathsAndHashesAtPhoneWidths() {
        var runner = InstrumentationRegistry.getInstrumentation();
        runner.runOnMainSync(() -> {
            Context context = new android.view.ContextThemeWrapper(runner.getTargetContext(), android.R.style.Theme_Material_Light_NoActionBar);
            float scale = context.getResources().getDisplayMetrics().density;
            for (boolean night : new boolean[]{false,true}) {
                Theme.night = night;
                ColdStorageSurface surface = new ColdStorageSurface(context,night);
                LinearLayout audit = surface.audit(12,0,0,"122 MB","Dec 30, 2:08 am");
                measure(audit,280,560,scale);
                assertEquals("12 files",((TextView)audit.getChildAt(0)).getText().toString());
                assertEquals(1,((LinearLayout)audit.getChildAt(2)).getChildCount());
                screenshot(context,audit,night?"trash-audit-dark":"trash-audit-light");
                LinearLayout empty = surface.audit(0,0,0,"0 B","Now");
                measure(empty,280,560,scale);
                assertEquals(0,((LinearLayout)empty.getChildAt(2)).getChildCount());
                LinearLayout summary = surface.overview("12 collections","Access overview",
                        new String[]{"Active","Expired","Revoked"},new long[]{7,3,2},
                        new String[]{"7","3","2"},new int[]{0xff13a997,0xffe79533,0xffdb5860},true);
                measure(summary,280,560,scale);
                screenshot(context,summary,night?"collection-summary-dark":"collection-summary-light");
                String path = "My Files / Creator Collection / A very long folder name / a-very-long-video-filename-for-the-details-dialog.mp4";
                LinearLayout details = surface.itemDetails("45.5 MB","Video",new String[]{"Location","SHA-256"},
                        new String[]{path,"0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"});
                measure(details,280,700,scale);
                TextView location = (TextView) details.getChildAt(4);
                TextView hash = (TextView) details.getChildAt(6);
                assertEquals(path,location.getText().toString());
                assertTrue(location.getLineCount()>1);
                assertTrue(hash.getLineCount()>1);
                assertEquals(null,location.getEllipsize());
                screenshot(context,details,night?"file-details-dark":"file-details-light");
            }
        });
    }

    @Test public void compactActionsAndSpeedStripAtPhoneWidths() {
        var runner = InstrumentationRegistry.getInstrumentation();
        runner.runOnMainSync(() -> {
            Context c = new android.view.ContextThemeWrapper(runner.getTargetContext(), android.R.style.Theme_Material_Light_NoActionBar);
            float density = c.getResources().getDisplayMetrics().density;
            for (int width : new int[]{320,412,430}) {
                ColdStorageSurface surface = new ColdStorageSurface(c,false);
                surface.totals("45.5 GB",3183,22);
                surface.transferSpeed.setText("↑ 12.5 MB/s    ·    ↓ 12.5 MB/s");
                measure(surface,width,720,density);
                Rect size = bounds(surface,surface.amount), speed = bounds(surface,surface.transferSpeed);
                assertTrue(speed.top >= size.bottom);
                assertEquals((int)(width*density+0.5f),surface.transferSpeed.getWidth());
                assertEquals(1,surface.transferSpeed.getLineCount());
                java.util.ArrayList<String> picked = new java.util.ArrayList<>();
                LinearLayout panel=surface.actionPanel(java.util.Arrays.asList("Pause Upload","Resume Download","Cancel Upload","Retry Upload","Download","Save Offline","Move to Folder","Rename","Star","Details"),picked::add);
                panel.measure(View.MeasureSpec.makeMeasureSpec(Math.round((width-40)*density),View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(Math.round(600*density),View.MeasureSpec.AT_MOST));
                panel.layout(0,0,panel.getMeasuredWidth(),panel.getMeasuredHeight());
                assertTrue(panel.getMeasuredHeight() < 300*density);
                assertEquals(4,panel.getChildCount());
                TextView firstButton = (TextView)((LinearLayout)panel.getChildAt(0)).getChildAt(0);
                assertTrue("Primary button must have a visible width",firstButton.getWidth() > 50*density);
                assertTrue("Primary button must have a visible height",firstButton.getHeight() > 40*density);
                Bitmap painted=Bitmap.createBitmap(panel.getWidth(),panel.getHeight(),Bitmap.Config.ARGB_8888);
                panel.draw(new Canvas(painted));
                int bluePixels=0;
                for(int y=0;y<Math.min(painted.getHeight(),Math.round(52*density));y++)
                    for(int x=0;x<painted.getWidth();x++) {
                        int pixel=painted.getPixel(x,y);
                        if(Color.blue(pixel)>Color.red(pixel)+50 && Color.blue(pixel)>Color.green(pixel)+20)bluePixels++;
                    }
                painted.recycle();
                assertTrue("Primary action labels must be painted",bluePixels>10);
                firstButton.performClick();
                assertEquals(java.util.Arrays.asList("Pause Upload"),picked);
                assertTrue(panel.getChildAt(3) instanceof android.widget.Spinner);
                screenshot(c,panel,"compact-actions-"+width);
            }
        });
    }

    private Rect bounds(LinearLayout root, View child) {
        Rect r = new Rect(0,0,child.getWidth(),child.getHeight());
        root.offsetDescendantRectToMyCoords(child,r);
        return r;
    }

    private void render(Context context, int width, boolean night, boolean grid) {
        float scale = context.getResources().getDisplayMetrics().density;
        Theme.night = night;
        ColdStorageSurface s = new ColdStorageSurface(context,night);
        assertEquals(Theme.getColor(Theme.key_windowBackgroundWhite),s.paper);
        assertEquals(Theme.getColor(Theme.key_windowBackgroundWhiteBlueText),s.blue);
        assertEquals(Theme.getColor(Theme.key_actionBarDefault),s.header);
        s.totals("908.2 MB",38,1);
        s.state(0,grid,"All Types","Name",0,false);
        s.syncState(false,false);
        s.path.setText("My Files");
        ColdStorageSurface.Entry folder = s.new Entry(false,true,false,false,false,"Projects","0 items","",s.muted,false);
        s.folderIcon(folder.tile);
        s.addRow(folder.root);
        ColdStorageSurface.Entry[] entries = new ColdStorageSurface.Entry[6];
        for (int i=0;i<6;i++) {
            int index = i;
            String[] names={"Launch_Film_1907460654602362993.mp4","Coast.jpg","Planning.pdf","Blueprint.png","Dusk.jpg","Winter.mp4"};
            ColdStorageSurface.Entry e = s.new Entry(grid,false,false,false,i==1,names[i],grid?"3.2 MB":"3.2 MB  ·  Dec 26, 2026","Synced",s.green,true);
            entries[i]=e;
            // Synthetic artwork only. No access to the phone library.
            e.tile.addView(new View(context) {
                @Override protected void onDraw(Canvas c) {
                    int[] palette={0xff244364,0xff217780,0xffc89c4d,0xff335893,0xffba6251,0xff486766};
                    Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
                    float w=getWidth(), h=getHeight();
                    c.drawColor(palette[index]);
                    p.setColor(0xffffcf8d);
                    c.drawCircle(.72f*w,.38f*h,.21f*h,p);
                    p.setColor(0x8853c6bd);
                    c.drawOval(-w,h*.38f,w*.81f,2*h,p);
                    p.setColor(0xcc173248);
                    c.drawOval(.20f*w,h*.60f,w*1.8f,h*2,p);
                }
            },-1,-1);
            if (!grid) s.addRow(e.root);
            else if (i%2==1) s.addPair(entries[i-1].root,e.root);
        }
        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        TextView title = new TextView(context);
        title.setText("‹     Cold Storage");
        title.setTextSize(21);
        title.setGravity(Gravity.CENTER_VERTICAL);
        title.setTextColor(Color.WHITE);
        title.setTypeface(s.heading);
        title.setBackgroundColor(ColdStorageSurface.NAVY);
        title.setPadding((int)(16*scale),0,0,0);
        root.addView(title,-1,(int)(54*scale));
        root.addView(s,new LinearLayout.LayoutParams(-1,0,1));
        measure(root,width,826,scale);
        Rect first = bounds(root,entries[0].tile);
        assertTrue(first.width()>0 && first.height()>0);
        assertTrue(bounds(root,folder.root).bottom<=first.top);
        assertFalse(Rect.intersects(first,bounds(root,entries[0].more)));
        assertFalse(Rect.intersects(first,bounds(root,entries[0].download)));
        assertTrue(bounds(root,s.search).width()>100*scale);
        assertEquals(entries[0].root.getHeight(),entries[1].root.getHeight());
        assertTrue(bounds(root,entries[0].more).right<=bounds(root,entries[0].root).right);
        assertEquals("1 folder",ColdStorageSurface.count(1,"folder"));
        assertEquals(0,entries[0].detail.getLayout().getEllipsisCount(0));
        for (int i=0;i<s.tabs.length;i++) {
            if (i==3) continue;
            Rect icon = bounds(root,s.navIcons[i]), label = bounds(root,s.tabs[i]);
            assertTrue(label.height()>0 && label.top>=icon.bottom && label.bottom<=root.getHeight());
            assertEquals(0,s.tabs[i].getLayout().getEllipsisCount(0));
        }
        Bitmap pixels = Bitmap.createBitmap(root.getWidth(),root.getHeight(),Bitmap.Config.ARGB_8888);
        root.draw(new Canvas(pixels));
        for (int i=0;i<s.tabs.length;i++) {
            if (i==3) continue;
            Rect label = bounds(root,s.tabs[i]);
            int ink=0;
            for (int y=label.top;y<label.bottom;y++) {
                for (int x=label.left;x<label.right;x++) {
                    if (pixels.getPixel(x,y)==s.tabs[i].getCurrentTextColor()) ink++;
                }
            }
            assertTrue("Missing tab text: "+s.tabs[i].getText(),ink>0);
        }
        pixels.recycle();
        screenshot(context,root,"cold-"+width+(grid?"-grid":"-list"));
        if (grid && width==412) {
            LinearLayout stats = s.breakdown("908.2 MB","38 files  ·  1 folder",
                    new String[]{"Videos","Images","Audio","Documents","Other"},
                    new long[]{645,170,25,68,0},new String[]{"645 MB","170 MB","25 MB","68.2 MB",""},
                    "7 MB","Dec 27, 2:45 PM",38,0,0);
            measure(stats,320,465,scale);
            screenshot(context,stats,"cold-breakdown");
        }
    }

    private void measure(View v,int w,int h,float scale) {
        int width=Math.round(w*scale),height=Math.round(h*scale);
        v.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height,View.MeasureSpec.EXACTLY));
        v.layout(0,0,width,height);
    }

    private void screenshot(Context activity, View decor, String name) {
        try {
      Bitmap image =
          Bitmap.createBitmap(decor.getWidth(), decor.getHeight(), Bitmap.Config.ARGB_8888);
      decor.draw(new android.graphics.Canvas(image));
      android.content.ContentValues values = new android.content.ContentValues();
      values.put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, name + ".png");
      values.put(android.provider.MediaStore.MediaColumns.MIME_TYPE, "image/png");
      values.put(
          android.provider.MediaStore.MediaColumns.RELATIVE_PATH, "Download/OneGramUiChecks");
      values.put(android.provider.MediaStore.MediaColumns.IS_PENDING, 1);
      android.net.Uri uri =
          activity
              .getContentResolver()
              .insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
      assertNotNull(uri);
      try (OutputStream out = activity.getContentResolver().openOutputStream(uri)) {
        assertNotNull(out);
        assertTrue(image.compress(Bitmap.CompressFormat.PNG, 100, out));
      }
      values.clear();
      values.put(android.provider.MediaStore.MediaColumns.IS_PENDING, 0);
      activity.getContentResolver().update(uri, values, null, null);
      image.recycle();
    } catch (IOException e) {
      throw new AssertionError(e);
    }
  }
}
