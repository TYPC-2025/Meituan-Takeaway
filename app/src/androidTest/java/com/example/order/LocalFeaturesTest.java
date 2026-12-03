package com.example.order;
import org.junit.Test;
import static org.junit.Assert.*;
import androidx.test.platform.app.InstrumentationRegistry;
import com.example.order.data.*;
import com.example.order.bean.*;
import java.util.*;
import java.math.BigDecimal;
import android.app.Instrumentation;
import android.content.Intent;
import android.widget.*;
import com.example.order.activity.*;

public class LocalFeaturesTest {
 private final Instrumentation inst=InstrumentationRegistry.getInstrumentation();
 @Test public void addressDefaultAndDatabaseReopen(){
  android.content.Context c=inst.getTargetContext();String name="test-local-features.db";c.deleteDatabase(name);
  LocalDatabase db=androidx.room.Room.databaseBuilder(c,LocalDatabase.class,name).build();
  LocalDao dao=db.dao();AddressBean a=new AddressBean();a.contactName="测试甲";a.phone="13800138000";a.region="上海";a.detail="测试路1号";dao.saveAddress(a);
  AddressBean b=new AddressBean();b.contactName="测试乙";b.isDefault=true;dao.saveAddress(b);
  assertEquals(2,dao.addresses().size());assertEquals(b.id,dao.addresses().get(0).id);
  dao.setDefault(a.id);assertEquals(a.id,dao.addresses().get(0).id);
  a.detail="测试路2号";a.isDefault=true;dao.saveAddress(a);dao.deleteAddress(a.id);
  assertEquals(b.id,dao.addresses().get(0).id);assertTrue(dao.addresses().get(0).isDefault);
  CartRow row=new CartRow();row.shopId=991;row.foodId=1;row.quantity=2;row.updatedAt=1;dao.saveCart(991,Arrays.asList(row));
  assertTrue(dao.cart(992).isEmpty());db.close();
  db=androidx.room.Room.databaseBuilder(c,LocalDatabase.class,name).build();
  assertEquals(1,db.dao().addresses().size());assertEquals(2,db.dao().cart(991).get(0).quantity);db.close();c.deleteDatabase(name);
 }
 @Test public void cartRestoresLatestPriceAndRemovesMissing() throws Exception {
  LocalDao dao=LocalDatabase.get(inst.getTargetContext()).dao();
  CartRow valid=new CartRow();valid.shopId=991;valid.foodId=1;valid.quantity=2;
  CartRow missing=new CartRow();missing.shopId=991;missing.foodId=999;missing.quantity=3;
  dao.saveCart(991,Arrays.asList(valid,missing));
  ShopBean shop=new ShopBean();shop.setId(991);shop.setShopName("恢复测试");shop.setOfferPrice(new BigDecimal("10"));shop.setDistributionCost(new BigDecimal("2"));
  FoodBean food=new FoodBean();food.setFoodId(1);food.setFoodName("最新商品");food.setPrice(new BigDecimal("26.50"));shop.setFoodList(Arrays.asList(food));
  Intent intent=new Intent(inst.getTargetContext(),ShopDetailActivity.class);intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);intent.putExtra("shop",shop);
  ShopDetailActivity a=(ShopDetailActivity)inst.startActivitySync(intent);
  try {
   long deadline=android.os.SystemClock.uptimeMillis()+5000;String[] money={""};
   do {inst.runOnMainSync(()->money[0]=((TextView)a.findViewById(R.id.tv_money)).getText().toString());if(money[0].equals("￥53.00"))break;Thread.sleep(100);}while(android.os.SystemClock.uptimeMillis()<deadline);
   assertEquals("￥53.00",money[0]);LocalDatabase.IO.submit(()->{}).get();assertEquals(1,dao.cart(991).size());
  }finally{inst.runOnMainSync(a::finish);LocalDatabase.IO.submit(()->dao.saveCart(991,new ArrayList<>())).get();}
 }
 @Test public void searchFiltersAndRestoresWithoutChangingBanners() throws Exception {
  Intent intent=new Intent(inst.getTargetContext(),ShopActivity.class);intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
  ShopActivity a=(ShopActivity)inst.startActivitySync(intent);
  try {
   long deadline=android.os.SystemClock.uptimeMillis()+20000;int[] count={0};
   do{inst.runOnMainSync(()->count[0]=((ListView)a.findViewById(R.id.slv_list)).getAdapter().getCount());if(count[0]==3)break;Thread.sleep(100);}while(android.os.SystemClock.uptimeMillis()<deadline);
   assertEquals(3,count[0]);
   inst.runOnMainSync(()->((EditText)a.findViewById(R.id.search_shops)).setText("暖心"));Thread.sleep(500);
   inst.runOnMainSync(()->{assertEquals(1,((ListView)a.findViewById(R.id.slv_list)).getAdapter().getCount());assertEquals(3,((androidx.viewpager2.widget.ViewPager2)a.findViewById(R.id.banner_pager)).getAdapter().getItemCount());((EditText)a.findViewById(R.id.search_shops)).setText("不存在的菜");});Thread.sleep(500);
   inst.runOnMainSync(()->{assertEquals(android.view.View.VISIBLE,a.findViewById(R.id.search_empty).getVisibility());((EditText)a.findViewById(R.id.search_shops)).setText("牛肉饭");});Thread.sleep(500);
   inst.runOnMainSync(()->{assertEquals(3,((ListView)a.findViewById(R.id.slv_list)).getAdapter().getCount());((EditText)a.findViewById(R.id.search_shops)).setText("");((Spinner)a.findViewById(R.id.shop_sort)).setSelection(2);});Thread.sleep(500);
   inst.runOnMainSync(()->{
    assertEquals(3,((ListView)a.findViewById(R.id.slv_list)).getAdapter().getCount());
    try {
     java.lang.reflect.Field field=ShopActivity.class.getDeclaredField("bannerShops");field.setAccessible(true);
     List<ShopBean> shops=new ArrayList<>((List<ShopBean>)field.get(a));
     shops.get(0).setSaleNum(100);shops.get(1).setSaleNum(300);shops.get(2).setSaleNum(200);
     shops.get(0).setOfferPrice(new BigDecimal("30"));shops.get(1).setOfferPrice(new BigDecimal("20"));shops.get(2).setOfferPrice(new BigDecimal("10"));
     ((Spinner)a.findViewById(R.id.shop_sort)).setSelection(1);
    }catch(Exception e){throw new RuntimeException(e);}
   });Thread.sleep(500);
   inst.runOnMainSync(()->{
    assertEquals(300,((ShopBean)((ListView)a.findViewById(R.id.slv_list)).getAdapter().getItem(0)).getSaleNum());
    ((Spinner)a.findViewById(R.id.shop_sort)).setSelection(2);
   });Thread.sleep(500);
   inst.runOnMainSync(()->{
    assertEquals(0,new BigDecimal("10").compareTo(((ShopBean)((ListView)a.findViewById(R.id.slv_list)).getAdapter().getItem(0)).getOfferPrice()));
    ((Spinner)a.findViewById(R.id.shop_sort)).setSelection(0);
   });Thread.sleep(500);
   inst.runOnMainSync(()->assertEquals(1,((ShopBean)((ListView)a.findViewById(R.id.slv_list)).getAdapter().getItem(0)).getId()));
  }finally{inst.runOnMainSync(a::finish);}
 }
 @Test public void addressFormValidationAndSelection() throws Exception {
  Intent intent=new Intent(inst.getTargetContext(),AddressActivity.class);intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
  new com.example.order.api.BusinessApi(inst.getTargetContext()).login("08192978","123456");
  AddressActivity a=(AddressActivity)inst.startActivitySync(intent);
  long[] savedId={0};
  try {
   androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withText("新增收货地址")).perform(androidx.test.espresso.action.ViewActions.click());
   androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withText("保存")).perform(androidx.test.espresso.action.ViewActions.click());
   androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withHint("联系人")).check(androidx.test.espresso.assertion.ViewAssertions.matches(androidx.test.espresso.matcher.ViewMatchers.hasErrorText("请填写联系人")));
   String[] hints={"联系人","11位手机号","省市区","街道、小区、楼栋门牌","标签：家 / 公司"};
   String[] values={"UI_TEST_CONTACT","13800138000","TEST_REGION","TEST_STREET","TEST"};
   for(int i=0;i<hints.length;i++)androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withHint(hints[i])).perform(androidx.test.espresso.action.ViewActions.replaceText(values[i]));
   androidx.test.espresso.Espresso.closeSoftKeyboard();
   androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withText("保存")).perform(androidx.test.espresso.action.ViewActions.click());
   com.example.order.api.BusinessApi.IO.submit(()->{}).get();inst.waitForIdleSync();
   for(AddressBean row:new com.example.order.api.RemoteAddresses(inst.getTargetContext()).addresses())if(row.contactName.equals("UI_TEST_CONTACT"))savedId[0]=row.id;
   assertTrue(savedId[0]>0);
   androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withSubstring("UI_TEST_CONTACT")).perform(androidx.test.espresso.action.ViewActions.scrollTo(),androidx.test.espresso.action.ViewActions.click());
   inst.waitForIdleSync();assertTrue(a.isFinishing());
  }finally{
   inst.runOnMainSync(a::finish);
   if(savedId[0]>0)new com.example.order.api.RemoteAddresses(inst.getTargetContext()).deleteAddress(savedId[0]);
  }
 }
}
