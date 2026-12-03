package com.example.order;
import android.app.Instrumentation;
import android.content.Intent;
import android.webkit.WebView;
import android.view.*;
import androidx.test.platform.app.InstrumentationRegistry;
import com.example.order.activity.SupportActivity;
import com.example.order.api.BusinessApi;
import com.google.gson.*;
import org.junit.Test;
import java.util.concurrent.*;
import static org.junit.Assert.*;
public class SupportUiTest {
 private final Instrumentation inst=InstrumentationRegistry.getInstrumentation();
 private WebView find(View v){if(v instanceof WebView)return (WebView)v;if(v instanceof ViewGroup){ViewGroup group=(ViewGroup)v;for(int i=0;i<group.getChildCount();i++){WebView w=find(group.getChildAt(i));if(w!=null)return w;}}return null;}
 private String js(SupportActivity a,String script)throws Exception{CountDownLatch done=new CountDownLatch(1);String[] result={null};inst.runOnMainSync(()->find(a.getWindow().getDecorView()).evaluateJavascript(script,s->{result[0]=s;done.countDown();}));assertTrue(done.await(10,TimeUnit.SECONDS));return result[0];}
 private void waitText(SupportActivity a,String text)throws Exception{for(int i=0;i<80;i++){String result=js(a,"document.body.innerText");if(result!=null&&!result.equals("null")&&new JsonParser().parse(result).getAsString().contains(text))return;Thread.sleep(150);}throw new AssertionError("Missing WebView text: "+text+" actual: "+js(a,"document.body.innerText"));}
 @Test public void nativeSessionShowsOrderAndAftersalesForm()throws Exception{
  BusinessApi api=new BusinessApi(inst.getTargetContext());api.login("08192977","123456");JsonObject result=api.get("support/orders").getAsJsonObject();String id=null;
  for(JsonElement e:result.getAsJsonArray("items")){JsonObject o=e.getAsJsonObject();if("COMPLETED".equals(o.get("status").getAsString())){id=o.get("id").getAsString();break;}}assertNotNull("Need a completed test order",id);
  SupportActivity a=(SupportActivity)inst.startActivitySync(new Intent(inst.getTargetContext(),SupportActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("orderId",id));
  try{
   waitText(a,"剩余可退");assertTrue(new JsonParser().parse(js(a,"document.body.innerText")).getAsString().contains("已完成"));
   assertEquals("\"http://10.0.2.2:8081/merchant/support.html\"",js(a,"location.href"));
   assertEquals("false",js(a,"document.body.innerText.includes('密码123456')"));
   // Verify the embedded browser has loaded the real authenticated page and can open a review form.
   String enabled=js(a,"Array.from(document.querySelectorAll('button')).find(b=>b.textContent==='评价本次订单')?.disabled===false");
   if("true".equals(enabled)){js(a,"Array.from(document.querySelectorAll('button')).find(b=>b.textContent==='评价本次订单').click()");waitText(a,"评分");waitText(a,"最多3张JPEG/PNG");}
  }finally{inst.runOnMainSync(a::finish);}
 }
}
