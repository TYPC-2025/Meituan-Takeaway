package com.example.order;

import android.app.Instrumentation;
import android.content.Intent;
import androidx.test.platform.app.InstrumentationRegistry;
import com.example.order.activity.OrderDetailActivity;
import com.example.order.api.BusinessApi;
import com.google.gson.*;
import okhttp3.*;
import org.junit.Test;
import java.util.UUID;
import static org.junit.Assert.*;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.*;

public class MerchantFlowTest {
 private static final OkHttpClient CLIENT=new OkHttpClient();
 private JsonObject merchant(String method,String path,JsonObject body,String token)throws Exception{
  Request.Builder r=new Request.Builder().url(BusinessApi.BASE+path);
  if(token!=null)r.header("Authorization","Bearer "+token);
  r.method(method,body==null?null:RequestBody.create(MediaType.parse("application/json"),body.toString()));
  try(Response response=CLIENT.newCall(r.build()).execute()){
   String text=response.body().string();assertEquals(text,200,response.code());return new JsonParser().parse(text).getAsJsonObject();
  }
 }
 private JsonObject waitStatus(BusinessApi api,String id,String expected)throws Exception{
  for(int i=0;i<50;i++){JsonObject o=api.get("orders/"+id).getAsJsonObject();if(expected.equals(o.get("status").getAsString()))return o;Thread.sleep(100);}
  throw new AssertionError("Expected order state "+expected);
 }
 @Test public void customerSimulatedPaymentAndMerchantPreparation()throws Exception{
  Instrumentation inst=InstrumentationRegistry.getInstrumentation();BusinessApi api=new BusinessApi(inst.getTargetContext());api.login("08192977","123456");
  JsonObject address=new JsonParser().parse("{\"contactName\":\"商家UI联调\",\"phone\":\"13800138000\",\"region\":\"上海市\",\"detail\":\"联调路1号\",\"label\":\"测试\",\"isDefault\":false}").getAsJsonObject();
  String aid=api.post("addresses",address).getAsJsonObject().get("id").getAsString();OrderDetailActivity activity=null;
  try{
   JsonObject body=new JsonObject();body.addProperty("shopId",1);body.addProperty("addressId",Long.parseLong(aid));
   body.add("items",new JsonParser().parse("[{\"productId\":11,\"skuId\":111,\"optionIds\":[1101,1106],\"quantity\":1}]"));
   String quote=api.post("checkout/preview",body).getAsJsonObject().get("quoteId").getAsString();body.addProperty("quoteId",quote);body.addProperty("remark","MERCHANT_UI_TEST");body.addProperty("requestId",UUID.randomUUID().toString());
   String oid=api.post("orders",body).getAsJsonObject().get("orderId").getAsString();
   Intent intent=new Intent(inst.getTargetContext(),OrderDetailActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("orderId",oid);
   activity=(OrderDetailActivity)inst.startActivitySync(intent);
   Thread.sleep(800);
   onView(withText("模拟支付（本地演示，不扣款）")).perform(click());
   onView(withText("确认模拟支付")).perform(click());
   JsonObject paid=waitStatus(api,oid,"PAID");assertEquals("SIMULATED",paid.get("paymentMode").getAsString());
   JsonObject credentials=new JsonObject();credentials.addProperty("account","merchant1");credentials.addProperty("password","123456");
   String token=merchant("POST","merchant/auth/login",credentials,null).get("token").getAsString();
   for(String action:new String[]{"accept","start-preparing","ready"})merchant("POST","merchant/orders/"+oid+"/"+action,new JsonObject(),token);
   onView(withText("刷新订单")).perform(click());Thread.sleep(500);
   onView(withSubstring("状态：已出餐，等待骑手取餐")).check(matches(withSubstring("商家开始制作")));
   assertEquals("READY",api.get("orders/"+oid).getAsJsonObject().get("status").getAsString());
   merchant("POST","auth/logout",new JsonObject(),token);
  }finally{
   if(activity!=null){OrderDetailActivity a=activity;inst.runOnMainSync(a::finish);}
   api.call("DELETE","addresses/"+aid,null,true);
  }
 }
}
