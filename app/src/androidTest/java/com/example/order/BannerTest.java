package com.example.order;

import android.app.Activity;
import android.content.Intent;
import static org.junit.Assert.*;
import org.junit.Test;
import androidx.test.platform.app.InstrumentationRegistry;
import android.view.View;
import androidx.viewpager2.widget.ViewPager2;
import com.example.order.activity.ShopActivity;
import com.example.order.bean.ShopBean;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

public class BannerTest  {
    private Activity activity;
    private android.app.Instrumentation getInstrumentation() { return InstrumentationRegistry.getInstrumentation(); }
    private Object field(String name) throws Exception {
        Field f = ShopActivity.class.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(activity);
    }
    private void awaitPage(ViewPager2 pager, int expected) throws Exception {
        long deadline = android.os.SystemClock.uptimeMillis() + 9000;
        boolean[] reached = {false};
        do {
            getInstrumentation().runOnMainSync(() -> reached[0] = pager.getCurrentItem() == expected
                    && pager.getScrollState() == ViewPager2.SCROLL_STATE_IDLE);
            if (reached[0]) return;
            Thread.sleep(100);
        } while (android.os.SystemClock.uptimeMillis() < deadline);
        getInstrumentation().runOnMainSync(() -> assertEquals(expected,pager.getCurrentItem()));
    }
    @Test public void testBannerLifecycleAndDataBoundaries() throws Exception {
        Intent intent = new Intent(getInstrumentation().getTargetContext(), ShopActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        activity = getInstrumentation().startActivitySync(intent);
        getInstrumentation().waitForIdleSync();
        try {
            ViewPager2 pager = (ViewPager2) field("pager");
            long loadDeadline=android.os.SystemClock.uptimeMillis()+20000;
            while(pager.getAdapter().getItemCount()!=3 && android.os.SystemClock.uptimeMillis()<loadDeadline) Thread.sleep(100);
            List<ShopBean> shops = new ArrayList<>((List<ShopBean>)field("bannerShops"));
            assertEquals(3, pager.getAdapter().getItemCount());
            getInstrumentation().runOnMainSync(() -> pager.setCurrentItem(0,false));
            awaitPage(pager,1);
            getInstrumentation().runOnMainSync(() -> {
                android.widget.LinearLayout dots = activity.findViewById(R.id.banner_dots);
                assertEquals(3,dots.getChildCount());
                assertTrue(dots.getChildAt(1).isSelected());
                pager.setCurrentItem(2,false);
            });
            awaitPage(pager,0);
            android.app.Instrumentation.ActivityMonitor monitor = getInstrumentation().addMonitor(
                    "com.example.order.activity.ShopDetailActivity",null,false);
            getInstrumentation().runOnMainSync(() -> {
                Intent detail = new Intent(activity,com.example.order.activity.ShopDetailActivity.class);
                detail.putExtra("shop",shops.get(0));
                activity.startActivity(detail);
            });
            Activity detail = getInstrumentation().waitForMonitorWithTimeout(monitor,3000);
            assertNotNull(detail);
            getInstrumentation().waitForIdleSync();
            assertFalse((Boolean)field("active"));
            int pausedPage = pager.getCurrentItem();
            Thread.sleep(5800);
            getInstrumentation().runOnMainSync(() -> assertEquals(pausedPage,pager.getCurrentItem()));
            getInstrumentation().runOnMainSync(() -> detail.finish());
            getInstrumentation().waitForIdleSync();
            long resumeDeadline=android.os.SystemClock.uptimeMillis()+4000;
            while(!(Boolean)field("active") && android.os.SystemClock.uptimeMillis()<resumeDeadline) Thread.sleep(100);
            assertTrue((Boolean)field("active"));
            awaitPage(pager,(pausedPage+1)%3);
            getInstrumentation().removeMonitor(monitor);
            Method show = ShopActivity.class.getDeclaredMethod("showShops",List.class);
            show.setAccessible(true);
            getInstrumentation().runOnMainSync(() -> {
                try { show.invoke(activity,shops.subList(0,1)); }
                catch(Exception e) { throw new RuntimeException(e); }
                assertEquals(1,pager.getAdapter().getItemCount());
                assertEquals(View.GONE,activity.findViewById(R.id.banner_dots).getVisibility());
            });
            Thread.sleep(5800);
            getInstrumentation().runOnMainSync(() -> {
                assertEquals(0,pager.getCurrentItem());
                try { show.invoke(activity,new ArrayList<ShopBean>()); }
                catch(Exception e) { throw new RuntimeException(e); }
                assertEquals(0,pager.getAdapter().getItemCount());
                assertEquals(View.GONE,activity.findViewById(R.id.banner_container).getVisibility());
                try { show.invoke(activity,shops); }
                catch(Exception e) { throw new RuntimeException(e); }
            });
        } finally { getInstrumentation().runOnMainSync(() -> activity.finish()); }
    }
}
