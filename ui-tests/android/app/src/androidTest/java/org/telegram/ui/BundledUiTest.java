package org.telegram.ui;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.json.*;
import java.util.concurrent.*;
import static org.junit.Assert.*;
@RunWith(AndroidJUnit4.class)
public class BundledUiTest {
 private PrimeCheckActivity activity;
 private String js(String code)throws Exception{CountDownLatch done=new CountDownLatch(1);String[] value={null};InstrumentationRegistry.getInstrumentation().runOnMainSync(()->activity.web.evaluateJavascript(code,r->{value[0]=r;done.countDown();}));assertTrue("WebView did not return JavaScript result: "+code,done.await(30,TimeUnit.SECONDS));return value[0];}
 private void until(String condition)throws Exception{long end=System.currentTimeMillis()+45000;while(System.currentTimeMillis()<end){if("true".equals(js("Boolean("+condition+")")))return;Thread.sleep(150);}fail("Timed out: "+condition+"\n"+js("document.body.innerText.slice(0,500)"));}
 @Test public void bundledUiWinsOverWorkerAndPinsNavigation()throws Exception{
  try(ActivityScenario<PrimeCheckActivity> scenario=ActivityScenario.launch(PrimeCheckActivity.class)){
   scenario.onActivity(a->{activity=a;a.seedWorker();});until("window.seedReady");
   scenario.onActivity(a->a.web.loadUrl(PrimeCheckActivity.ORIGIN+"/"));until("document.body.innerText.includes('STALE_HOSTED_UI')");
   // Reproduce a stale worker controlling the origin, then use the production bundle loader.
   scenario.onActivity(PrimeCheckActivity::bundled);
   until("document.querySelector('[data-prime-splash]')");
   assertEquals("true",js("!document.querySelector('[data-prime-splash]')||!document.querySelector('.prime-shopfront-bottom-nav')||getComputedStyle(document.querySelector('.prime-shopfront-bottom-nav')).visibility==='hidden'"));
   until("document.querySelectorAll('.prime-shopfront-product-card').length===6&&!document.querySelector('[data-prime-splash]')");
   assertEquals("true",js("document.querySelector('.prime-shopfront-bottom-nav [aria-current=page]').textContent.trim()==='Home'"));
   js("Array.from(document.querySelectorAll('.prime-shopfront-bottom-nav button')).find(b=>b.textContent.trim()==='Shop').click()");
   until("document.querySelectorAll('.prime-shopfront-product-card').length===60");
   assertEquals("true",js("document.querySelector('.prime-shopfront-bottom-nav [aria-current=page]').textContent.trim()==='Shop'"));
   assertEquals("true",js("Telegram.WebApp.initData === "+JSONObject.quote(PrimeCheckActivity.RAW_DATA)));
   assertEquals("false",js("/Admin mode active|Back to Admin Panel|Admin Panel/i.test(document.body.innerText)"));
   assertEquals("6",js("document.querySelectorAll('.prime-shopfront-bottom-nav button').length"));
   assertEquals("true",js("document.querySelector('script[type=module]').src.includes('/__onegram_ui/7313/')"));
   assertEquals("true",js("Math.abs(document.querySelector('.prime-shopfront-bottom-nav').getBoundingClientRect().bottom-document.querySelector('#system-wide-proprietary-footer').getBoundingClientRect().top)<1"));
   assertEquals("true",js("Math.abs(document.querySelector('#system-wide-proprietary-footer').getBoundingClientRect().bottom-innerHeight)<1"));
   String footerColor=js("getComputedStyle(document.querySelector('#system-wide-proprietary-footer .prime-system-footer__text')).color");
   js("document.documentElement.dataset.primeTheme='dark'");
   assertEquals("true",js("getComputedStyle(document.documentElement).colorScheme==='light'"));
   assertEquals(footerColor,js("getComputedStyle(document.querySelector('#system-wide-proprietary-footer .prime-system-footer__text')).color"));
   js("document.documentElement.dataset.primeTheme='light'");
   String before=js("document.querySelector('.prime-shopfront-bottom-nav').getBoundingClientRect().top");
   js("document.querySelector('.prime-shopfront-shell>main').scrollTop=10000");
   until("document.querySelector('.prime-shopfront-shell>main').scrollTop>0");
   assertEquals(before,js("document.querySelector('.prime-shopfront-bottom-nav').getBoundingClientRect().top"));
   assertEquals("0",js("document.scrollingElement.scrollTop"));
   assertEquals("true",js("getComputedStyle(document.querySelector('.prime-shopfront-bottom-nav')).position==='fixed'"));
   assertTrue("Splash-start host event missing",activity.states.stream().anyMatch(s->s.contains("\"splash\":true")));
   assertTrue("Splash-finished host event missing",activity.states.stream().anyMatch(s->s.contains("\"splash\":false")));
   // A later auth/startup splash must hide the same navigation again, not just at initial launch.
   js("let splash=document.createElement('div');splash.dataset.primeSplash='true';document.body.appendChild(splash)");
   until("getComputedStyle(document.querySelector('.prime-shopfront-bottom-nav')).visibility==='hidden'");
  }
 }
}
