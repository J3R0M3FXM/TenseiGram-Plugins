from pathlib import Path
import subprocess
import tempfile
import unittest
ROOT=Path(__file__).resolve().parents[1]

class StartupUiTests(unittest.TestCase):
    def test_full_splash_for_restored_launcher_repeats_and_cleans_up(self):
        source=(ROOT/'TMessagesProj/src/main/java/org/telegram/ui/Components/OneGramSplash.java').read_text()
        methods=source.split('    public static void install(',1)[1].split('    @Override protected void onDraw',1)[0]
        detached=source.split('    @Override protected void onDetachedFromWindow()',1)[1].rsplit('}',1)[0]
        harness='''public class SplashTest {
static void check(boolean b){if(!b)throw new AssertionError();}
static class Bundle{}
static class Intent{static String ACTION_MAIN="MAIN";String action;Intent(String a){action=a;}String getAction(){return action;}}
static class Build{static class VERSION{static int SDK_INT=31;}}
interface Exit{void run(SystemSplash v);}static class SystemSplash{boolean removed;void remove(){removed=true;}}
static class Screen{Exit exit;void setOnExitAnimationListener(Exit e){exit=e;}}
static class Activity{Intent intent=new Intent("MAIN");Screen screen=new Screen();Window window=new Window();boolean finishing;Intent getIntent(){return intent;}boolean isFinishing(){return finishing;}Screen getSplashScreen(){return screen;}Window getWindow(){return window;}}
static class Window{ViewGroup decor=new ViewGroup();ViewGroup getDecorView(){return decor;}}
static class View {ViewGroup parent;long delay;Runnable pending;Object getParent(){return parent;}void post(Runnable r){r.run();}void postDelayed(Runnable r,long d){pending=r;delay=d;}void removeCallbacks(Runnable r){if(pending==r)pending=null;}void invalidate(){}protected void onAttachedToWindow(){}protected void onDetachedFromWindow(){}}
static class ViewGroup extends View{static class LayoutParams{LayoutParams(int w,int h){}}OneGramSplash child;int added;void addView(OneGramSplash v,LayoutParams p){child=v;v.parent=this;added++;v.onAttachedToWindow();}void removeView(OneGramSplash v){v.parent=null;v.onDetachedFromWindow();child=null;}}
interface Update{void run(ValueAnimator a);}static class LinearInterpolator{}
static class ValueAnimator{static final int INFINITE=-1;static boolean enabled=true;long duration;int repeat;boolean running;static boolean areAnimatorsEnabled(){return enabled;}static ValueAnimator ofFloat(float a,float b){return new ValueAnimator();}void setDuration(long d){duration=d;}void setRepeatCount(int r){repeat=r;}void setInterpolator(Object i){}void addUpdateListener(Update u){}Object getAnimatedValue(){return 0f;}void start(){running=true;}void cancel(){running=false;}void removeAllUpdateListeners(){}}
static class OneGramSplash extends View{
static boolean shown;ValueAnimator animation;float progress;final Runnable dismiss=()->{if(getParent() instanceof ViewGroup)((ViewGroup)getParent()).removeView(this);};OneGramSplash(Activity a){}
public static void install('''+methods+'''
@Override protected void onDetachedFromWindow()'''+detached+'''}
public static void main(String[]args){
Activity a=new Activity();OneGramSplash.install(a,new Bundle());check(a.window.decor.added==0);SystemSplash system=new SystemSplash();a.intent.action=null;a.screen.exit.run(system);check(system.removed&&a.window.decor.added==1);
OneGramSplash view=a.window.decor.child;check(view.animation.running&&view.animation.duration==2200&&view.delay==2400);ValueAnimator animator=view.animation;view.pending.run();check(a.window.decor.child==null&&!animator.running&&view.pending==null);
// Rotation/activity recreation cannot replay it in the same process.
a.intent=new Intent("MAIN");OneGramSplash.install(a,new Bundle());a.screen.exit.run(new SystemSplash());check(a.window.decor.added==1);
// Notification/deep link opens never consume the first launcher display.
OneGramSplash.shown=false;a=new Activity();a.intent=new Intent("VIEW");OneGramSplash.install(a,null);check(a.screen.exit==null&&a.window.decor.added==0&&!OneGramSplash.shown);
a.intent=new Intent("MAIN");OneGramSplash.install(a,new Bundle());a.screen.exit.run(new SystemSplash());check(a.window.decor.added==1);
// Old Android path and reduced-motion preference do not leave an overlay behind.
OneGramSplash.shown=false;Build.VERSION.SDK_INT=30;ValueAnimator.enabled=false;Activity old=new Activity();OneGramSplash.install(old,new Bundle());check(old.window.decor.added==1&&old.window.decor.child==null);
}}
'''
        with tempfile.TemporaryDirectory(prefix='onegram-splash-') as folder:
            java=Path(folder)/'SplashTest.java';java.write_text(harness)
            r=subprocess.run(['javac','-d',folder,str(java)],capture_output=True,text=True)
            self.assertEqual(r.returncode,0,r.stderr)
            r=subprocess.run(['java','-cp',folder,'SplashTest'],capture_output=True,text=True)
            self.assertEqual(r.returncode,0,r.stderr)

    def test_header_status_follows_real_brand_or_animated_text_width(self):
        source=(ROOT/'TMessagesProj/src/main/java/org/telegram/ui/Stories/DialogStoriesCell.java').read_text()
        predicate=source.split('    private boolean showOneGramBrand()',1)[1].split('\n',1)[0]
        geometry=source.split('            float headerWidth =',1)[1].split('\n\n            subtitleOverlayContainer',1)[0]
        harness='''public class HeaderTest {
static class Drawable {float width;float getCurrentWidth(){return width;}}
static class View {float x,y;int w,h;Drawable drawable=new Drawable();float getTranslationX(){return x;}float getTranslationY(){return y;}int getMeasuredWidth(){return w;}int getMeasuredHeight(){return h;}Drawable getDrawable(){return drawable;}void setTranslationX(float v){x=v;}void setTranslationY(float v){y=v;}}
View titleView=new View(),telegramLogoView=new View(),emojiStatusView=new View();String currentTitle;boolean hasOverlayText;int dp(int v){return v;}
private boolean showOneGramBrand()'''+predicate+'''
void position(){float headerWidth ='''+geometry+'''}
static void check(boolean b){if(!b)throw new AssertionError();}
public static void main(String[]args){HeaderTest h=new HeaderTest();h.titleView.x=75;h.telegramLogoView.w=128;h.telegramLogoView.h=32;h.emojiStatusView.h=40;h.telegramLogoView.y=10;
h.position();check(h.showOneGramBrand()&&h.emojiStatusView.x==207&&h.emojiStatusView.y==6);
// A hidden or not-yet-measured logo cannot put status over the first letter.
h.telegramLogoView.w=0;h.position();check(h.emojiStatusView.x==207);
// Connection/story text keeps its own measured width rather than the brand width.
h.hasOverlayText=true;h.titleView.drawable.width=172;h.position();check(!h.showOneGramBrand()&&h.emojiStatusView.x==251);
h.hasOverlayText=false;h.currentTitle="My Stories";h.titleView.drawable.width=83;h.position();check(!h.showOneGramBrand()&&h.emojiStatusView.x==162);
h.currentTitle=null;h.telegramLogoView.w=150;h.position();check(h.emojiStatusView.x==229);
}}
'''
        with tempfile.TemporaryDirectory(prefix='onegram-header-') as folder:
            java=Path(folder)/'HeaderTest.java';java.write_text(harness)
            r=subprocess.run(['javac','-d',folder,str(java)],capture_output=True,text=True)
            self.assertEqual(r.returncode,0,r.stderr)
            r=subprocess.run(['java','-cp',folder,'HeaderTest'],capture_output=True,text=True)
            self.assertEqual(r.returncode,0,r.stderr)
