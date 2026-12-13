package org.telegram.ui;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.telegram.ui.Components.XWebPolicy;
import java.util.concurrent.*;
import java.util.*;
import static org.junit.Assert.*;
@RunWith(AndroidJUnit4.class)
public class XMediaTest {
    private XMediaCheckActivity activity;
    private String js(String code)throws Exception{CountDownLatch done=new CountDownLatch(1);String[] value={null};InstrumentationRegistry.getInstrumentation().runOnMainSync(()->activity.web.evaluateJavascript(code,r->{value[0]=r;done.countDown();}));assertTrue(done.await(30,TimeUnit.SECONDS));return value[0];}
    @Test public void visibleMediaGetsCorrectOriginalAndBestMp4WithoutChangingFetch()throws Exception{
        try(ActivityScenario<XMediaCheckActivity> scenario=ActivityScenario.launch(XMediaCheckActivity.class)){
            scenario.onActivity(a->activity=a);long end=System.currentTimeMillis()+30000;
            while(System.currentTimeMillis()<end&&!"3".equals(js("document.querySelectorAll('.onegram-x-download').length")))Thread.sleep(150);
            assertEquals("3",js("document.querySelectorAll('.onegram-x-download').length"));
            assertEquals("true",js("document.querySelector('#photo').parentElement.querySelector('button').dataset.downloadUrl.includes('name=orig')"));
            assertEquals("true",js("document.querySelector('#video').parentElement.querySelector('button').dataset.downloadUrl==='https://video.twimg.com/high.mp4'"));
            assertEquals("true",js("[document.querySelector('#photo'),document.querySelector('#video')].every(m=>{const b=m.parentElement.querySelector('button');return b.dataset.username==='test_author'&&!b.disabled;})"));
            assertEquals("true",js("document.querySelector('#unknown').parentElement.querySelector('button').disabled"));
            assertEquals("true",js("window.fixtureResponseIntact===true"));
            assertEquals("true",js("document.querySelector('#photo').parentElement.querySelector('button').dataset.postId==='12345'&&document.querySelector('#photo').parentElement.querySelector('button').dataset.mediaIndex==='0'&&document.querySelector('#video').parentElement.querySelector('button').dataset.mediaIndex==='1'&&document.querySelector('#video').parentElement.querySelector('button').dataset.mediaCount==='2'"));
            assertEquals("true",js("document.querySelector('#avatar').nextElementSibling===null"));
        }
    }
    @Test public void feedChromeHidesButLoginRemainsAccessible()throws Exception{
        try(ActivityScenario<XMediaCheckActivity> scenario=ActivityScenario.launch(XMediaCheckActivity.class)){
            scenario.onActivity(a->activity=a);long end=System.currentTimeMillis()+30000;
            while(System.currentTimeMillis()<end&&!"true".equals(js("document.documentElement.hasAttribute('data-onegram-feed')")))Thread.sleep(150);
            assertEquals("true",js("getComputedStyle(document.querySelector('header')).display==='none'&&getComputedStyle(document.querySelector('nav')).display==='none'"));
            js("history.pushState({},'', '/i/flow/login')");Thread.sleep(250);
            assertEquals("true",js("!document.documentElement.hasAttribute('data-onegram-feed')&&getComputedStyle(document.querySelector('header')).display!=='none'"));
            js("history.pushState({},'', '/home')");Thread.sleep(250);
            assertEquals("true",js("document.documentElement.hasAttribute('data-onegram-feed')"));
        }
    }
    @Test public void downloadsRequireRealHttpsMediaAndModStylePostNames(){
        assertTrue(XWebPolicy.isXPage("https://x.com/home"));assertTrue(XWebPolicy.isXPage("https://mobile.twitter.com/user"));
        assertFalse(XWebPolicy.isXPage("https://x.com.attacker.test"));assertFalse(XWebPolicy.isXPage("https://attacker@x.com/home"));
        assertTrue(XWebPolicy.isMedia("https://pbs.twimg.com/media/photo?format=jpg&name=orig"));assertTrue(XWebPolicy.isMedia("https://video.twimg.com/video.mp4?tag=12"));
        for(String value:new String[]{"http://video.twimg.com/video.mp4","https://video.twimg.com.attacker.test/video.mp4","https://pbs.twimg.com/profile_images/avatar.jpg","file:///private/file.mp4","https://video.twimg.com/live.m3u8","https://attacker@video.twimg.com/video.mp4","https://video.twimg.com:8080/video.mp4"})assertFalse(value,XWebPolicy.isMedia(value));
        assertTrue(XWebPolicy.hasAuthor("test_author"));assertFalse(XWebPolicy.hasAuthor(null));assertFalse(XWebPolicy.hasAuthor("../author"));
        assertTrue(XWebPolicy.hasPostId("1999999999999999999"));assertFalse(XWebPolicy.hasPostId("../file"));
        assertEquals("test_author_1999999999999999999.mp4",XWebPolicy.fileName("test_author","1999999999999999999",0,1,"mp4"));
        assertEquals("alice_12345_1.jpg",XWebPolicy.fileName("alice","12345",0,2,"jpg"));
        assertEquals("alice_12345_2.mp4",XWebPolicy.fileName("alice","12345",1,2,"mp4"));
        try{XWebPolicy.fileName("../alice","12345",0,1,"jpg");fail("Unsafe author accepted");}catch(IllegalArgumentException expected){}
        try{XWebPolicy.fileName("alice","12345",2,2,"jpg");fail("Invalid index accepted");}catch(IllegalArgumentException expected){}
    }
}
