package com.example.order;
import android.app.Instrumentation;
import android.content.*;
import android.os.SystemClock;
import androidx.test.platform.app.InstrumentationRegistry;
import com.example.order.api.*;
import com.example.order.activity.*;
import com.example.order.service.RiderLocationService;
import com.google.gson.*;
import okhttp3.*;
import org.junit.Test;
import java.util.UUID;
import static org.junit.Assert.*;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.*;
import static androidx.test.espresso.matcher.ViewMatchers.*;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
public class DeliveryUiTest {
 private final Instrumentation inst=InstrumentationRegistry.getInstrumentation();
 private final OkHttpClient http=new OkHttpClient();
 private JsonElement api(String method,String path,JsonObject data,String token)throws Exception{
  Request.Builder r=new Request.Builder().url(BusinessApi.BASE+path);if(token!=null)r.header("Authorization","Bearer "+token);r.method(method,data==null?null:RequestBody.create(MediaType.parse("application/json"),data.toString()));try(Response res=http.newCall(r.build()).execute()){String text=res.body().string();assertEquals(text,200,res.code());return new JsonParser().parse(text);}
 }
 private String login(String role,String account)throws Exception{JsonObject b=new JsonObject();b.addProperty("account",account);b.addProperty("password","123456");return api("POST",role+"/auth/login",b,null).getAsJsonObject().get("token").getAsString();}
 private JsonObject body(String json){return new JsonParser().parse(json).getAsJsonObject();}
 private void waitForState(String id,String state,RiderApi api)throws Exception{for(int i=0;i<60;i++){if(state.equals(api.get("rider/tasks/"+id).getAsJsonObject().get("status").getAsString()))return;Thread.sleep(100);}throw new AssertionError("Expected "+state);}
 @Test public void nativeRiderGpsAndCustomerTracking()throws Exception{
  Context context=inst.getTargetContext();BusinessApi user=new BusinessApi(context);user.login("08192977","123456");RiderApi rider=new RiderApi(context);rider.login("rider2","123456");String admin=login("dispatch","dispatcher"),merchant=login("merchant","merchant1");
  api("PUT","dispatch/config",body("{\"autoDispatch\":false,\"offerSeconds\":60,\"radiusKm\":10}"),admin);
  JsonObject a=user.post("addresses",body("{\"contactName\":\"配送UI联调\",\"phone\":\"13800138000\",\"region\":\"上海市\",\"detail\":\"测试配送路1号\",\"label\":\"测试\",\"isDefault\":false,\"latitude\":31.2354,\"longitude\":121.4837}")).getAsJsonObject();
  RiderActivity screen=null;OrderDetailActivity customer=null;String tid=null,oid=null;
  try{
   JsonObject b=body("{\"shopId\":1,\"items\":[{\"productId\":11,\"skuId\":111,\"optionIds\":[1101,1106],\"quantity\":1}]}");b.addProperty("addressId",a.get("id").getAsLong());b.addProperty("quoteId",user.post("checkout/preview",b).getAsJsonObject().get("quoteId").getAsString());b.addProperty("remark","DELIVERY_UI_TEST");b.addProperty("requestId",UUID.randomUUID().toString());oid=user.post("orders",b).getAsJsonObject().get("orderId").getAsString();
   user.post("orders/"+oid+"/simulate-pay",new JsonObject());api("POST","merchant/orders/"+oid+"/accept",new JsonObject(),merchant);
   JsonArray all=api("GET","dispatch/dashboard?size=50",null,admin).getAsJsonObject().getAsJsonArray("tasks");for(JsonElement e:all)if(e.getAsJsonObject().get("order_id").getAsString().equals(oid))tid=e.getAsJsonObject().get("id").getAsString();assertNotNull(tid);
   api("POST","dispatch/tasks/"+tid+"/demo-route",new JsonObject(),admin);rider.post("rider/availability",body("{\"online\":true}"));long riderId=rider.get("rider/me").getAsJsonObject().get("user_id").getAsLong();JsonObject assign=new JsonObject();assign.addProperty("riderId",riderId);assign.addProperty("replace",false);api("POST","dispatch/tasks/"+tid+"/assign",assign,admin);
   screen=(RiderActivity)inst.startActivitySync(new Intent(context,RiderActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));Thread.sleep(500);
   onView(withText("确认接单 #"+tid)).perform(scrollTo(),click());waitForState(tid,"TO_SHOP",rider);Thread.sleep(200);
   onView(withText("我已到店 #"+tid)).perform(scrollTo(),click());waitForState(tid,"AT_SHOP",rider);
   // The host test runner sends emulator geo fixes. These are emulator GPS test coordinates, not a real person's location.
   inst.getUiAutomation().grantRuntimePermission(context.getPackageName(),android.Manifest.permission.ACCESS_COARSE_LOCATION);
   inst.getUiAutomation().grantRuntimePermission(context.getPackageName(),android.Manifest.permission.ACCESS_FINE_LOCATION);
   onView(withText("开启持续定位（需授权）")).perform(click());onView(withText("开启定位")).perform(click());
   long deadline=SystemClock.uptimeMillis()+25000;JsonObject tracking=null;
   do{tracking=user.get("orders/"+oid+"/delivery").getAsJsonObject();if(tracking.has("position")&&tracking.getAsJsonObject("position").get("source").getAsString().equals("GPS"))break;Thread.sleep(500);}while(SystemClock.uptimeMillis()<deadline);
   assertTrue("No emulator GPS sample uploaded by foreground service",tracking.has("position"));assertEquals("GPS",tracking.getAsJsonObject("position").get("source").getAsString());assertFalse(tracking.get("stale").getAsBoolean());
   api("POST","merchant/orders/"+oid+"/start-preparing",new JsonObject(),merchant);api("POST","merchant/orders/"+oid+"/ready",new JsonObject(),merchant);
   onView(withText("确认取餐 #"+tid)).perform(scrollTo(),click());waitForState(tid,"PICKED_UP",rider);
   // Switch to customer UI while the rider foreground service continues.
   customer=(OrderDetailActivity)inst.startActivitySync(new Intent(context,OrderDetailActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("orderId",oid));Thread.sleep(800);
   onView(withSubstring("骑手：演示骑手2")).check(matches(withSubstring("来源：GPS")));
   rider.post("rider/tasks/"+tid+"/complete",new JsonObject());Thread.sleep(5700);
   onView(withSubstring("配送已完成，停止公开骑手位置")).check(matches(withSubstring("配送进度：已送达")));
   assertFalse(user.get("orders/"+oid+"/delivery").getAsJsonObject().has("position"));assertEquals("COMPLETED",user.get("orders/"+oid).getAsJsonObject().get("status").getAsString());
  }finally{
   context.stopService(new Intent(context,RiderLocationService.class));
   if(customer!=null){OrderDetailActivity c=customer;inst.runOnMainSync(c::finish);}if(screen!=null){RiderActivity s=screen;inst.runOnMainSync(s::finish);}
   user.call("DELETE","addresses/"+a.get("id").getAsString(),null,true);
   api("POST","auth/logout",new JsonObject(),admin);api("POST","auth/logout",new JsonObject(),merchant);
  }
 }
}
