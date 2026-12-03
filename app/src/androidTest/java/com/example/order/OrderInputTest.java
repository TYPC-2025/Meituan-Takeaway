package com.example.order;

import android.app.Instrumentation;
import android.app.Dialog;
import android.content.Intent;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.test.platform.app.InstrumentationRegistry;
import com.example.order.activity.OrderActivity;
import com.example.order.bean.FoodBean;
import com.example.order.bean.OrderInfo;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.lang.reflect.Field;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.Test;
import static org.junit.Assert.*;

public class OrderInputTest {
    private final Instrumentation inst = InstrumentationRegistry.getInstrumentation();
    private Object field(Object target,String name) {
        try { Field f=target.getClass().getDeclaredField(name); f.setAccessible(true); return f.get(target); }
        catch(Exception e) { throw new RuntimeException(e); }
    }
    private FoodBean food() {
        FoodBean f = new FoodBean(); f.setFoodId(11); f.setFoodName("测试套餐");
        f.setCount(2); f.setPrice(new BigDecimal("19.90"));
        f.setFoodPic("file:///android_asset/foods/kung_pao_chicken.png"); return f;
    }
    @Test public void validationAndServerOrderSubmission() throws Exception {
        new com.example.order.api.BusinessApi(inst.getTargetContext()).login("08192978","123456");
        ArrayList<FoodBean> foods=new ArrayList<>(); foods.add(food());
        Intent intent=new Intent(inst.getTargetContext(),OrderActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        intent.putExtra("shopId",1); intent.putExtra("carFoodList",foods);
        intent.putExtra("totalMoney","39.80"); intent.putExtra("distributionCost","2.00");
        OrderActivity a=(OrderActivity)inst.startActivitySync(intent); inst.waitForIdleSync();
        com.example.order.api.BusinessApi.IO.submit(()->{}).get();
        Instrumentation.ActivityMonitor monitor=inst.addMonitor("com.example.order.activity.OrderDetailActivity",null,false);
        android.app.Activity detail=null;
        try {
            inst.runOnMainSync(() -> {
                EditText address=a.findViewById(R.id.et_address), phone=a.findViewById(R.id.et_phone);
                address.setText("   "); a.findViewById(R.id.tv_payment).performClick();
                assertNotNull(address.getError()); assertNull(field(a,"paymentDialog"));
                address.setText("  演示路1号  ");
                for(String invalid:new String[]{"","123","12800138000","1380013800","138001380000","13800abc000"}) {
                    phone.setText(invalid); a.findViewById(R.id.tv_payment).performClick();
                    assertNotNull(phone.getError()); assertNull(field(a,"paymentDialog"));
                }
                phone.setText(" 13800138000 "); a.findViewById(R.id.tv_payment).performClick();
                assertNull(address.getError()); assertNull(phone.getError());
                OrderInfo order=(OrderInfo)field(a,"orderInfo");
                assertEquals("演示路1号",order.getAddress());assertEquals("13800138000",order.getPhone());
                assertEquals(0,new BigDecimal("39.80").compareTo(order.getSubtotal()));
            });
            com.example.order.api.BusinessApi.IO.submit(()->{}).get();inst.waitForIdleSync();
            androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withText("确认金额并下单")).perform(androidx.test.espresso.action.ViewActions.click());
            detail=inst.waitForMonitorWithTimeout(monitor,20000);assertNotNull("Server order should open persistent detail",detail);
            final android.app.Activity result=detail;
            com.example.order.api.BusinessApi.IO.submit(()->{}).get();inst.waitForIdleSync();
            inst.runOnMainSync(()->assertTrue(((TextView)field(result,"content")).getText().toString().contains("44.00")));
        } finally {
            if(detail!=null){final android.app.Activity end=detail;inst.runOnMainSync(end::finish);}
            inst.removeMonitor(monitor);inst.runOnMainSync(a::finish);
        }
    }
    @Test public void orderSnapshotCannotBeMutatedThroughCartOrGetter() {
        FoodBean source=food(); List<FoodBean> foods=new ArrayList<>(); foods.add(source);
        OrderInfo order=new OrderInfo(1,"地址","13800138000",foods,new BigDecimal("2.00"));
        source.setCount(99); source.setPrice(BigDecimal.ZERO); foods.clear();
        assertEquals(2,order.getItems().get(0).getCount());
        List<FoodBean> returned=order.getItems(); returned.get(0).setCount(77); returned.clear();
        assertEquals(2,order.getItems().get(0).getCount());
        assertEquals(0,new BigDecimal("41.80").compareTo(order.getTotal()));
    }
    @Test public void imageAssetsAndBrokenImageFallback() throws Exception {
        android.content.Context context=inst.getTargetContext();
        for(String path:new String[]{"foods/kung_pao_chicken.png","foods/tomato_egg.png","foods/beef_rice.png",
                "shops/home_cooking.png","shops/lunch_box.png","shops/noodle_shop.png",
                "banners/banner_1.png","banners/banner_2.png","banners/banner_3.png"}) {
            android.graphics.Bitmap bitmap=com.bumptech.glide.Glide.with(context)
                    .load("file:///android_asset/"+path).asBitmap().into(100,100).get(10,TimeUnit.SECONDS);
            assertNotNull(bitmap);
        }
        Intent intent=new Intent(context,com.example.order.activity.FoodActivity.class);
        FoodBean broken=food(); broken.setFoodPic("file:///android_asset/missing-image.png");
        intent.putExtra("food",broken); intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        android.app.Activity activity=inst.startActivitySync(intent);
        try {
            CountDownLatch error=new CountDownLatch(1);
            inst.runOnMainSync(() -> {
                ImageView image=activity.findViewById(R.id.iv_food_pic);
                com.bumptech.glide.Glide.with(activity).load(broken.getFoodPic())
                    .placeholder(R.drawable.image_placeholder).error(R.drawable.image_error).centerCrop()
                    .listener(new com.bumptech.glide.request.RequestListener<String,com.bumptech.glide.load.resource.drawable.GlideDrawable>() {
                        public boolean onException(Exception e,String model,com.bumptech.glide.request.target.Target<com.bumptech.glide.load.resource.drawable.GlideDrawable> target,boolean first) { error.countDown(); return false; }
                        public boolean onResourceReady(com.bumptech.glide.load.resource.drawable.GlideDrawable resource,String model,com.bumptech.glide.request.target.Target<com.bumptech.glide.load.resource.drawable.GlideDrawable> target,boolean cache,boolean first) { return false; }
                    }).into(image);
            });
            assertTrue(error.await(10,TimeUnit.SECONDS)); inst.waitForIdleSync();
            inst.runOnMainSync(() -> assertNotNull(((ImageView)activity.findViewById(R.id.iv_food_pic)).getDrawable()));
        } finally { inst.runOnMainSync(activity::finish); }
    }
}
