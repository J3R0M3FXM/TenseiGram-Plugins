package org.telegram.ui;

import android.content.Context;
import android.content.ContentValues;
import android.content.res.Configuration;
import android.graphics.*;
import android.provider.MediaStore;
import android.view.*;
import android.widget.*;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import java.io.OutputStream;
import static org.junit.Assert.*;

public class ColdStoragePlayerSurfaceTest {
    @Test public void portraitLandscapeAndLargeTextControlsFitAndScrub() {
        var runner=InstrumentationRegistry.getInstrumentation();
        runner.runOnMainSync(()->{
            for(int[] size:new int[][]{{393,852},{780,393},{320,640}}){
                Configuration config=new Configuration(runner.getTargetContext().getResources().getConfiguration());config.fontScale=size[0]==320?1.3f:1f;
                Context context=new ContextThemeWrapper(runner.getTargetContext().createConfigurationContext(config),android.R.style.Theme_Material_NoActionBar);
                ColdStoragePlaybackSurface surface=surface(context);
                layout(surface,size[0],size[1]);
                for(View v:new View[]{surface.back,surface.cast,surface.toggle,surface.previous,surface.next,surface.speed,surface.scale,surface.volume,surface.light,surface.queue,surface.seek}){
                    Rect r=bounds(surface,v);assertTrue(r.toString(),r.left>=0&&r.top>=0&&r.right<=surface.getWidth()&&r.bottom<=surface.getHeight());assertTrue(v.getWidth()>0&&v.getHeight()>0);
                }
                for(TextView t:new TextView[]{surface.speed,surface.scale,surface.volume,surface.light,surface.queue}){
                    assertNotNull(t.getLayout());assertTrue(t.getText().toString(),t.getLayout().getLineCount()<=2);
                    assertTrue("Tool text clipped: "+t.getText(),t.getLayout().getHeight()<=t.getHeight()-t.getCompoundPaddingTop()-t.getCompoundPaddingBottom()+3);
                }
                long now=android.os.SystemClock.uptimeMillis();
                surface.seek.onTouchEvent(MotionEvent.obtain(now,now,MotionEvent.ACTION_DOWN,surface.seek.getWidth()*.8f,surface.seek.getHeight()/2f,0));
                surface.seek.onTouchEvent(MotionEvent.obtain(now,now+50,MotionEvent.ACTION_UP,surface.seek.getWidth()*.8f,surface.seek.getHeight()/2f,0));
                assertTrue("Seek thumb did not move",surface.seek.getProgress()>650);
                screenshot(surface,"player-"+size[0]+"x"+size[1]);
                surface.sheet.setVisibility(View.VISIBLE);surface.chrome.setVisibility(View.GONE);surface.empty.setVisibility(View.GONE);
                surface.list.setAdapter(new BaseAdapter(){
                    public int getCount(){return 18;}public Object getItem(int i){return i;}public long getItemId(int i){return i;}
                    public View getView(int i,View recycled,android.view.ViewGroup parent){return surface.queueRow(i,new String[]{"Evening Walk — Episode 04.mp4","Coastal Drive — Extended Edition.mp4","City Lights.flac"}[i%3],i==3?"Now Playing · 218 MB":"Video · 184 MB",i==3,i%3==2,recycled).root;}
                });
                layout(surface,size[0],size[1]);screenshot(surface,"player-queue-"+size[0]+"x"+size[1]);
            }
        });
    }
    private ColdStoragePlaybackSurface surface(Context context){
        ColdStoragePlaybackSurface s=new ColdStoragePlaybackSurface(context,new ColdStorageSurface(context,true),18);
        s.title.setText("Evening Walk — Episode 04.mp4");s.counter.setText("Travel / December · 4 / 18");s.times(204000,728000);s.seek.setProgress(280);s.seek.setSecondaryProgress(430);s.toolValue(s.volume,"125%","Boost");s.toolValue(s.light,"78%","Brightness");s.empty.setVisibility(View.GONE);
        s.screen.addView(new View(context){
            Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override public void onDraw(Canvas canvas){
                float w=getWidth(),h=getHeight(),film=Math.min(h,w*.5625f),top=(h-film)/2;
                canvas.drawColor(Color.BLACK);paint.setShader(new LinearGradient(0,top,0,top+film,new int[]{0xff374e68,0xffb88772,0xff273d51},null,Shader.TileMode.CLAMP));canvas.drawRect(0,top,w,top+film,paint);paint.setShader(null);
                paint.setColor(0xfff6c595);canvas.drawCircle(w*.76f,top+film*.36f,film*.115f,paint);
                Path hill=new Path();hill.moveTo(0,top+film*.72f);hill.cubicTo(w*.3f,top+film*.3f,w*.5f,top+film*.95f,w,top+film*.53f);hill.lineTo(w,top+film);hill.lineTo(0,top+film);hill.close();paint.setColor(0xff173547);canvas.drawPath(hill,paint);
            }
        },new FrameLayout.LayoutParams(-1,-1));return s;
    }
    private void layout(View v,int width,int height){float d=v.getResources().getDisplayMetrics().density;int w=Math.round(width*d),h=Math.round(height*d);for(int i=0;i<3;i++){v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));v.layout(0,0,w,h);}}
    private Rect bounds(ColdStoragePlaybackSurface root,View v){Rect r=new Rect(0,0,v.getWidth(),v.getHeight());root.offsetDescendantRectToMyCoords(v,r);return r;}
    private void screenshot(View view,String name){
        Bitmap image=Bitmap.createBitmap(view.getWidth(),view.getHeight(),Bitmap.Config.ARGB_8888);view.draw(new Canvas(image));
        Context context=view.getContext();ContentValues values=new ContentValues();values.put(MediaStore.MediaColumns.DISPLAY_NAME,name+".png");values.put(MediaStore.MediaColumns.MIME_TYPE,"image/png");values.put(MediaStore.MediaColumns.RELATIVE_PATH,"Download/OneGramUiChecks");
        var uri=context.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,values);
        try(OutputStream out=context.getContentResolver().openOutputStream(uri)){assertTrue(image.compress(Bitmap.CompressFormat.PNG,100,out));}catch(Exception e){throw new AssertionError(e);}finally{image.recycle();}
    }
}
