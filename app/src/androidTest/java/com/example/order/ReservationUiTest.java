package com.example.order;
import android.app.Instrumentation;
import android.content.Intent;
import android.widget.Spinner;
import android.widget.TextView;
import androidx.test.platform.app.InstrumentationRegistry;
import com.example.order.activity.OrderActivity;
import com.example.order.api.BusinessApi;
import com.example.order.bean.FoodBean;
import com.google.gson.*;
import okhttp3.*;
import org.junit.Test;
import java.math.BigDecimal;
import java.util.*;
import static org.junit.Assert.*;
public class ReservationUiTest {
 @Test public void checkoutOffersReservationSlots()throws Exception{
  Instrumentation inst=InstrumentationRegistry.getInstrumentation();BusinessApi api=new BusinessApi(inst.getTargetContext());api.login("08192977","123456");
  OkHttpClient http=new OkHttpClient();JsonObject login=new JsonObject();login.addProperty("account","merchant1");login.addProperty("password","123456");String token;
  try(Response response=http.newCall(new Request.Builder().url(BusinessApi.BASE+"merchant/auth/login").post(RequestBody.create(MediaType.parse("application/json"),login.toString())).build()).execute()){assertEquals(200,response.code());token=new JsonParser().parse(response.body().string()).getAsJsonObject().get("token").getAsString();}
  JsonObject shop;try(Response response=http.newCall(new Request.Builder().url(BusinessApi.BASE+"merchant/shops").header("Authorization","Bearer "+token).build()).execute()){shop=new JsonParser().parse(response.body().string()).getAsJsonArray().get(0).getAsJsonObject();}
  JsonObject original=new JsonObject();original.addProperty("enabled",shop.get("supports_reservation").getAsBoolean());original.addProperty("days",shop.get("reservation_days").getAsInt());original.addProperty("leadMinutes",shop.get("reservation_lead_minutes").getAsInt());original.addProperty("capacity",shop.get("reservation_capacity").getAsInt());original.addProperty("prepMinutes",shop.get("reservation_prep_minutes").getAsInt());original.addProperty("cancelCutoffMinutes",shop.get("reservation_cutoff_minutes").getAsInt());
  JsonObject setup=new JsonObject();setup.addProperty("enabled",true);setup.addProperty("days",3);setup.addProperty("leadMinutes",90);setup.addProperty("capacity",10);setup.addProperty("prepMinutes",45);setup.addProperty("cancelCutoffMinutes",90);
  String url=BusinessApi.BASE+"merchant/shops/1/reservation";OrderActivity activity=null;
  try{
   try(Response response=http.newCall(new Request.Builder().url(url).header("Authorization","Bearer "+token).put(RequestBody.create(MediaType.parse("application/json"),setup.toString())).build()).execute()){assertEquals(200,response.code());}
   FoodBean food=new FoodBean();food.setFoodId(11);food.setFoodName("测试商品");food.setCount(1);food.setPrice(new BigDecimal("20.00"));ArrayList<FoodBean> list=new ArrayList<>();list.add(food);
   Intent intent=new Intent(inst.getTargetContext(),OrderActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);intent.putExtra("shopId",1);intent.putExtra("carFoodList",list);intent.putExtra("totalMoney","20.00");intent.putExtra("distributionCost","2.00");activity=(OrderActivity)inst.startActivitySync(intent);OrderActivity a=activity;
   int[] count={0};String[] text={""};for(int n=0;n<80;n++){inst.runOnMainSync(()->{Spinner s=a.findViewById(R.id.reservation_slots);count[0]=s.getCount();text[0]=((TextView)a.findViewById(R.id.reservation_status)).getText().toString();});if(count[0]>1)break;Thread.sleep(100);}
   assertTrue("No available reservation slots: "+text[0],count[0]>1);inst.runOnMainSync(()->{Spinner s=a.findViewById(R.id.reservation_slots);s.setSelection(1);assertTrue(s.getSelectedItem().toString().contains("预约预计送达"));});
  }finally{
   if(activity!=null){OrderActivity a=activity;inst.runOnMainSync(a::finish);}try(Response response=http.newCall(new Request.Builder().url(url).header("Authorization","Bearer "+token).put(RequestBody.create(MediaType.parse("application/json"),original.toString())).build()).execute()){assertEquals(200,response.code());}
  }
 }
}
