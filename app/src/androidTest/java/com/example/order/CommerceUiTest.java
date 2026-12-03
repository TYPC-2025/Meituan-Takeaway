package com.example.order;
import org.junit.Test;
import static org.junit.Assert.*;
import androidx.test.platform.app.InstrumentationRegistry;
import android.content.Intent;
import android.app.Instrumentation;
import android.widget.*;
import com.example.order.bean.*;
import com.example.order.activity.ShopDetailActivity;
import com.example.order.api.BusinessApi;
import java.util.*;
public class CommerceUiTest {
 @Test public void skuSelectionAndDistinctCartRows()throws Exception{
  Instrumentation inst=InstrumentationRegistry.getInstrumentation();
  new BusinessApi(inst.getTargetContext()).login("08192978","123456");
  String json=new okhttp3.OkHttpClient().newCall(new okhttp3.Request.Builder().url(BusinessApi.BASE+"catalog/shop_list_data.json").build()).execute().body().string();
  ShopBean shop=new com.google.gson.Gson().fromJson(json,ShopBean[].class)[0];
  com.example.order.data.LocalDatabase.get(inst.getTargetContext()).dao().saveCart(shop.getId(),new ArrayList<>());
  Intent intent=new Intent(inst.getTargetContext(),ShopDetailActivity.class);intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);intent.putExtra("shop",shop);
  ShopDetailActivity a=(ShopDetailActivity)inst.startActivitySync(intent);
  try{
   Thread.sleep(500);
   for(String size:new String[]{"小份","大份"}){
    inst.runOnMainSync(()->{ListView list=a.findViewById(R.id.lv_list);list.getAdapter().getView(0,null,list).findViewById(R.id.btn_add_car).performClick();});
    androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withText("加入购物车")).inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog()).perform(androidx.test.espresso.action.ViewActions.click());
    androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withSubstring(size+" ￥")).inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog()).perform(androidx.test.espresso.action.ViewActions.click());
    androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withText("微辣")).inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog()).perform(androidx.test.espresso.action.ViewActions.scrollTo(),androidx.test.espresso.action.ViewActions.click());
    androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withText("矿泉水")).inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog()).perform(androidx.test.espresso.action.ViewActions.scrollTo(),androidx.test.espresso.action.ViewActions.click());
    androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withSubstring("加蛋 +￥")).inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog()).perform(androidx.test.espresso.action.ViewActions.scrollTo(),androidx.test.espresso.action.ViewActions.click());
    androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withText("加入购物车")).inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog()).perform(androidx.test.espresso.action.ViewActions.click());
   }
   inst.runOnMainSync(()->{
    ListView cart=a.findViewById(R.id.lv_car);assertEquals(2,cart.getAdapter().getCount());
    FoodBean first=(FoodBean)cart.getAdapter().getItem(0),second=(FoodBean)cart.getAdapter().getItem(1);
    assertNotEquals(first.cartKey(),second.cartKey());assertTrue(first.selectionText.contains("加蛋"));
   });
  }finally{inst.runOnMainSync(a::finish);com.example.order.data.LocalDatabase.IO.submit(()->com.example.order.data.LocalDatabase.get(inst.getTargetContext()).dao().saveCart(shop.getId(),new ArrayList<>())).get();}
 }
}
