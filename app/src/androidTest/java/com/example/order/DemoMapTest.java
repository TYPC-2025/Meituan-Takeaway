package com.example.order;
import android.app.Instrumentation;
import android.content.Intent;
import android.view.*;
import android.webkit.WebView;
import androidx.test.platform.app.InstrumentationRegistry;
import com.example.order.activity.DemoMapActivity;
import org.junit.Test;
import java.util.concurrent.*;
import static org.junit.Assert.*;
public class DemoMapTest {
 private WebView find(View v){if(v instanceof WebView)return (WebView)v;if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){WebView w=find(g.getChildAt(i));if(w!=null)return w;}}return null;}
 private String run(DemoMapActivity a,String script)throws Exception{CountDownLatch done=new CountDownLatch(1);String[] result={null};Instrumentation i=InstrumentationRegistry.getInstrumentation();i.runOnMainSync(()->find(a.getWindow().getDecorView()).evaluateJavascript(script,v->{result[0]=v;done.countDown();}));assertTrue(done.await(10,TimeUnit.SECONDS));return result[0];}
 @Test public void mapLoadsBundledLeafletAndSelectsDemoPoi()throws Exception{Instrumentation i=InstrumentationRegistry.getInstrumentation();DemoMapActivity a=(DemoMapActivity)i.startActivitySync(new Intent(i.getTargetContext(),DemoMapActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));try{String ready="";for(int n=0;n<60;n++){ready=run(a,"typeof L !== 'undefined' && typeof search === 'function'");if("true".equals(ready))break;Thread.sleep(200);}assertEquals("true",ready);run(a,"document.getElementById('search').value='人民广场';search()");assertTrue(run(a,"document.getElementById('message').textContent").contains("31.230400"));assertEquals("true",run(a,"!!document.querySelector('.leaflet-container')"));}finally{i.runOnMainSync(a::finish);}}
}
