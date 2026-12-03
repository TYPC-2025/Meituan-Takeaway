package com.example.order;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Intent;
import android.view.View;
import android.widget.ListView;
import android.widget.TextView;
import androidx.test.platform.app.InstrumentationRegistry;
import com.example.order.activity.ShopDetailActivity;
import com.example.order.activity.OrderActivity;
import com.example.order.bean.ShopBean;
import com.example.order.bean.FoodBean;
import com.example.order.adapter.CarAdapter;
import com.example.order.adapter.MenuAdapter;
import com.example.order.utils.Money;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.lang.reflect.Field;
import org.junit.Test;
import static org.junit.Assert.*;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.action.ViewActions.click;

public class CartTest {
    private final Instrumentation inst = InstrumentationRegistry.getInstrumentation();
    private ShopDetailActivity activity;
    private Object field(String name) {
        try {
            Field f = ShopDetailActivity.class.getDeclaredField(name);
            f.setAccessible(true); return f.get(activity);
        } catch (Exception e) { throw new RuntimeException(e); }
    }
    private void launch(String minimum, String... prices) {
        ShopBean shop = new ShopBean();
        shop.setId(99); shop.setShopName("购物车边界测试");
        shop.setOfferPrice(new BigDecimal(minimum));
        shop.setDistributionCost(new BigDecimal("2.00"));
        shop.setShopNotice("自动化测试数据"); shop.setTime("30分钟");
        List<FoodBean> foods = new ArrayList<>();
        for (int i=0;i<prices.length;i++) {
            FoodBean food = new FoodBean(); food.setFoodId(i+1);
            food.setFoodName("测试菜品"+(i+1)); food.setTaste("标准");
            food.setPrice(new BigDecimal(prices[i])); foods.add(food);
        }
        shop.setFoodList(foods);
        Intent intent = new Intent(inst.getTargetContext(),ShopDetailActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); intent.putExtra("shop",shop);
        com.example.order.data.LocalDatabase.get(inst.getTargetContext()).dao().saveCart(99,new ArrayList<>());
        activity = (ShopDetailActivity)inst.startActivitySync(intent);
        inst.waitForIdleSync();
        try { long deadline=android.os.SystemClock.uptimeMillis()+3000;while((Boolean)field("restoring")&&android.os.SystemClock.uptimeMillis()<deadline)Thread.sleep(50); }catch(Exception e){throw new RuntimeException(e);}
    }
    private String text(int id) { return ((TextView)activity.findViewById(id)).getText().toString(); }
    private void add(int position) {
        MenuAdapter adapter = (MenuAdapter)field("adapter");
        adapter.getView(position,null,(ListView)activity.findViewById(R.id.lv_list))
                .findViewById(R.id.btn_add_car).performClick();
    }
    private void cartClick(int id) {
        CarAdapter adapter = (CarAdapter)field("carAdapter");
        adapter.getView(0,null,(ListView)activity.findViewById(R.id.lv_car))
                .findViewById(id).performClick();
    }
    private void empty() {
        assertEquals(0,((CarAdapter)field("carAdapter")).getCount());
        for (int id : new int[]{R.id.rl_car_list,R.id.tv_count,R.id.tv_distribution_cost,R.id.tv_settle_accounts})
            assertEquals(View.GONE,activity.findViewById(id).getVisibility());
        assertEquals("未选购商品",text(R.id.tv_money));
        assertEquals(0,((BigDecimal)field("totalMoney")).compareTo(BigDecimal.ZERO));
    }
    @Test public void quantitiesClearAndCheckout() throws Exception {
        launch("40.00","20.00","22.00");
        Instrumentation.ActivityMonitor monitor = inst.addMonitor(OrderActivity.class.getName(),null,false);
        try {
            inst.runOnMainSync(() -> {
                empty();
                activity.onClick(activity.findViewById(R.id.tv_settle_accounts));
                add(0);
                assertEquals("还差￥20.00起送",text(R.id.tv_not_enough));
                // Invoke even the hidden button: handler must reject insufficient subtotal.
                activity.onClick(activity.findViewById(R.id.tv_settle_accounts));
            });
            assertNull(inst.waitForMonitorWithTimeout(monitor,500));
            inst.addMonitor(monitor);
            inst.runOnMainSync(() -> {
                add(0);
                CarAdapter adapter = (CarAdapter)field("carAdapter");
                assertEquals(1,adapter.getCount()); assertEquals(2,adapter.getItem(0).getCount());
                assertEquals("￥40.00",text(R.id.tv_money));
                activity.findViewById(R.id.iv_shop_car).performClick();
                cartClick(R.id.iv_add); assertEquals("￥60.00",text(R.id.tv_money));
                cartClick(R.id.iv_minus); assertEquals("￥40.00",text(R.id.tv_money));
                cartClick(R.id.iv_minus); assertEquals("￥20.00",text(R.id.tv_money));
                cartClick(R.id.iv_minus); empty();
                add(0); add(1);
                assertEquals("￥42.00",text(R.id.tv_money));
                activity.findViewById(R.id.iv_shop_car).performClick();
                activity.findViewById(R.id.tv_clear).performClick();
            });
            onView(withId(R.id.tv_cancel)).inRoot(isDialog()).perform(click());
            inst.runOnMainSync(() -> {
                assertEquals("￥42.00",text(R.id.tv_money));
                activity.findViewById(R.id.tv_clear).performClick();
            });
            onView(withId(R.id.tv_clear)).inRoot(isDialog()).perform(click());
            inst.runOnMainSync(() -> {
                empty(); add(0); add(0);
                assertEquals(View.VISIBLE,activity.findViewById(R.id.tv_settle_accounts).getVisibility());
                activity.findViewById(R.id.tv_settle_accounts).performClick();
            });
            Activity order = inst.waitForMonitorWithTimeout(monitor,3000);
            assertNotNull(order); inst.waitForIdleSync();
            inst.runOnMainSync(() -> {
                assertEquals("￥40.00",((TextView)order.findViewById(R.id.tv_cost)).getText().toString());
                assertEquals("￥2.00",((TextView)order.findViewById(R.id.tv_distribution_cost)).getText().toString());
                assertEquals("￥42.00",((TextView)order.findViewById(R.id.tv_total_cost)).getText().toString());
                order.finish();
            });
        } finally { inst.removeMonitor(monitor); inst.runOnMainSync(() -> activity.finish()); }
    }
    @Test public void decimalPrecisionAndDeliveryExcluded() {
        launch("0.31","0.10","0.20");
        try {
            inst.runOnMainSync(() -> {
                add(0); add(1);
                assertEquals("￥0.30",text(R.id.tv_money));
                assertEquals("还差￥0.01起送",text(R.id.tv_not_enough));
                assertEquals(View.GONE,activity.findViewById(R.id.tv_settle_accounts).getVisibility());
                assertEquals("19.90",Money.format(new BigDecimal("19.90")));
            });
        } finally { inst.runOnMainSync(() -> activity.finish()); }
    }
}
