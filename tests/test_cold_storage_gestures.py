from pathlib import Path
import subprocess
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[1]


class ColdStorageGestureTests(unittest.TestCase):
    def test_production_touch_handler_separates_zoomed_seek_and_two_finger_transform(self):
        player = (ROOT / 'TMessagesProj/src/main/java/org/telegram/ui/ColdStoragePlayer.java').read_text()
        # Exercise the production handler, not a second gesture implementation.
        touch = player[player.index('    private enum Gesture'):player.index('    private ColdStorageCast cast;')]
        touch = touch.replace('android.view.', '')
        java = r'''package org.telegram.ui;
import java.util.*;
public class ColdStorageGesturesTest {
 static class View {
  static final int VISIBLE=0, GONE=8;
  interface OnTouchListener { boolean onTouch(View view,MotionEvent event); }
  int getWidth(){return 400;} int getHeight(){return 800;} int getVisibility(){return GONE;}
 }
 static class MotionEvent {
  static final int ACTION_DOWN=0,ACTION_UP=1,ACTION_MOVE=2,ACTION_CANCEL=3,ACTION_POINTER_DOWN=5,ACTION_POINTER_UP=6;
  int action; float[] xs,ys;
  MotionEvent(int action,float... xy){this.action=action;xs=new float[xy.length/2];ys=new float[xs.length];for(int i=0;i<xs.length;i++){xs[i]=xy[2*i];ys[i]=xy[2*i+1];}}
  int getActionMasked(){return action;} int getPointerCount(){return xs.length;}
  float getX(){return xs[0];} float getY(){return ys[0];}
  float getX(int i){return xs[i];} float getY(int i){return ys[i];}
 }
 static class GestureDetector { void onTouchEvent(MotionEvent e){} }
 static class ViewConfiguration { static ViewConfiguration get(Object c){return new ViewConfiguration();} int getScaledTouchSlop(){return 8;} }
 static class WindowManager { static class LayoutParams { float screenBrightness; } }
 static class Window { WindowManager.LayoutParams attrs=new WindowManager.LayoutParams(); WindowManager.LayoutParams getAttributes(){return attrs;} void setAttributes(WindowManager.LayoutParams p){attrs=p;} }
 static class Progress { int progress; void setProgress(int v){progress=v;} }
 static class Text { void setText(String value){} }
 final View screen=new View(),sheet=new View(),chrome=new View();
 final Window window=new Window(); final Progress seek=new Progress(); final Text time=new Text();
 boolean dragging,prepared=true,audio; int generation,transforms,seeks; long lastSeek=-1;
 float zoom=2,panX=25,panY=-10;
 Object getContext(){return this;} Window getWindow(){return window;}
 long duration(){return 120000;} long elapsed(){return 60000;} String clock(long t){return Long.toString(t);}
 void cancelHide(){} void showControls(){} void update(){} void feedback(String value){}
 float brightness(){return .5f;} float volume(){return 1;} void adjustVolume(float v){}
 void transform(){transforms++;} void seekTo(long value){seeks++;lastSeek=value;}
''' + touch + r'''
 void send(Touch touch,int action,float... xy){touch.onTouch(screen,new MotionEvent(action,xy));}
 static void check(boolean value){if(!value)throw new AssertionError();}
 static ColdStorageGesturesTest test(){return new ColdStorageGesturesTest();}
 static void seek(float zoom,float delta) {
  var host=test();host.zoom=zoom;var touch=host.new Touch(new GestureDetector());
  host.send(touch,0,200,300);host.send(touch,2,200+delta,302);
  check(host.dragging && touch.mode==Gesture.SEEK);
  check(host.transforms==0 && host.panX==25 && host.panY==-10 && host.zoom==zoom);
  host.send(touch,1,200+delta,302);
  check(host.seeks==1 && host.lastSeek==(delta>0?90000:30000) && !host.dragging);
 }
 public static void main(String[] args) {
  for(float zoom:new float[]{1,2,5}){seek(zoom,100);seek(zoom,-100);}
  var host=test();var touch=host.new Touch(new GestureDetector());
  host.send(touch,0,150,300);host.send(touch,5,150,300,250,300);
  host.send(touch,2,200,340,300,340);
  check(host.transforms==1 && host.zoom==2 && host.panX==75 && host.panY==30 && !host.dragging);
  host.send(touch,6,200,340,300,340);host.send(touch,2,350,340);host.send(touch,1,350,340);
  check(host.seeks==0 && host.transforms==1); // Remaining finger cannot start a seek.
  host=test();touch=host.new Touch(new GestureDetector());
  host.send(touch,0,150,300);host.send(touch,5,150,300,250,300);
  host.send(touch,2,100,300,300,300);
  check(host.zoom==4 && host.transforms==1 && host.seeks==0);
  host.send(touch,6,100,300,300,300);host.send(touch,1,100,300);
  host.send(touch,0,200,300);host.send(touch,2,300,300);host.send(touch,1,300,300);
  check(host.zoom==4 && host.transforms==1 && host.seeks==1 && host.lastSeek==90000);
  host=test();touch=host.new Touch(new GestureDetector());
  host.send(touch,0,200,300);host.send(touch,2,300,300);host.send(touch,3,300,300);
  check(host.seeks==0 && !host.dragging);
  host=test();touch=host.new Touch(new GestureDetector());
  host.send(touch,0,200,300);host.send(touch,2,300,300);
  host.send(touch,5,300,300,350,300);host.send(touch,6,300,300,350,300);host.send(touch,1,300,300);
  check(host.seeks==0 && !host.dragging); // Adding a finger cancels seek preview.
  host=test();touch=host.new Touch(new GestureDetector());
  host.send(touch,0,200,300);host.send(touch,2,300,300);host.generation++;
  host.send(touch,1,300,300);check(host.seeks==0); // A different track never receives the old seek.
  System.out.println("PASS zoomed forward/backward seeking, pan, pinch, cancellation and finger transitions");
 }
}
'''
        with tempfile.TemporaryDirectory() as tmp:
            source = Path(tmp) / 'ColdStorageGesturesTest.java'
            source.write_text(java)
            control = ROOT / 'TMessagesProj/src/main/java/org/telegram/ui/ColdStorageControls.java'
            built = subprocess.run(['javac', '-d', tmp, str(source), str(control)], capture_output=True, text=True)
            self.assertEqual(0, built.returncode, built.stderr)
            result = subprocess.run(['java', '-ea', '-cp', tmp, 'org.telegram.ui.ColdStorageGesturesTest'], capture_output=True, text=True, timeout=15)
            self.assertEqual(0, result.returncode, result.stderr)
