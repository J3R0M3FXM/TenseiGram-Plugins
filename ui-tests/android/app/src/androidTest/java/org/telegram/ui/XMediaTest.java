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
            assertEquals("true",js("document.querySelector('#avatar').nextElementSibling===null"));
        }
    }
    @Test public void downloadsRequireRealHttpsMediaAndSafeDatedNames(){
        assertTrue(XWebPolicy.isXPage("https://x.com/home"));assertTrue(XWebPolicy.isXPage("https://mobile.twitter.com/user"));
        assertFalse(XWebPolicy.isXPage("https://x.com.attacker.test"));assertFalse(XWebPolicy.isXPage("https://attacker@x.com/home"));
        assertTrue(XWebPolicy.isMedia("https://pbs.twimg.com/media/photo?format=jpg&name=orig"));assertTrue(XWebPolicy.isMedia("https://video.twimg.com/video.mp4?tag=12"));
        for(String value:new String[]{"http://video.twimg.com/video.mp4","https://video.twimg.com.attacker.test/video.mp4","https://pbs.twimg.com/profile_images/avatar.jpg","file:///private/file.mp4","https://video.twimg.com/live.m3u8","https://attacker@video.twimg.com/video.mp4","https://video.twimg.com:8080/video.mp4"})assertFalse(value,XWebPolicy.isMedia(value));
        assertTrue(XWebPolicy.hasAuthor("test_author"));assertFalse(XWebPolicy.hasAuthor(null));assertFalse(XWebPolicy.hasAuthor("../author"));
        TimeZone zone=TimeZone.getTimeZone("Asia/Manila");Calendar date=Calendar.getInstance(zone);date.clear();date.set(2026,11,12,21,35,42);
        assertEquals("test_author_2026-12-12_21-35-42_abc123.mp4",XWebPolicy.fileName("test_author",date.getTimeInMillis(),"mp4","abc123",zone));
        assertEquals("alice_2026-12-12_21-35-42.jpg",XWebPolicy.fileName("../@alice/",date.getTimeInMillis(),"exe",null,zone));
    }
}
