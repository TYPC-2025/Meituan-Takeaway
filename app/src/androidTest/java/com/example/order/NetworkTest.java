package com.example.order;

import android.app.Instrumentation;
import android.content.Intent;
import android.view.View;
import android.widget.TextView;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.viewpager2.widget.ViewPager2;
import com.example.order.activity.ShopActivity;
import com.example.order.utils.CatalogRepository;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import org.junit.Test;
import static org.junit.Assert.*;

public class NetworkTest {
    private final Instrumentation inst=InstrumentationRegistry.getInstrumentation();
    private ShopActivity activity;
    private Object field(String name) {
        try { Field f=ShopActivity.class.getDeclaredField(name); f.setAccessible(true); return f.get(activity); }
        catch(Exception e) { throw new RuntimeException(e); }
    }
    private void load(String url) {
        inst.runOnMainSync(() -> {
            try {
                Field base=ShopActivity.class.getDeclaredField("baseUrl");base.setAccessible(true);base.set(activity,url);
                Method load=ShopActivity.class.getDeclaredMethod("loadCatalog");load.setAccessible(true);load.invoke(activity);
            } catch(Exception e) { throw new RuntimeException(e); }
        });
    }
    private String await() throws Exception {
        long deadline=android.os.SystemClock.uptimeMillis()+25000;
        boolean[] done={false}; String[] status={""};
        do {
            inst.runOnMainSync(() -> {
                done[0]=!(Boolean)field("loading");
                status[0]=((TextView)activity.findViewById(R.id.load_status)).getText().toString();
            });
            if(done[0]) return status[0];
            Thread.sleep(100);
        } while(android.os.SystemClock.uptimeMillis()<deadline);
        fail("Network load timed out"); return "";
    }
    @Test public void homeStatesRetryAndOffline() throws Exception {
        Intent intent=new Intent(inst.getTargetContext(),ShopActivity.class);intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        activity=(ShopActivity)inst.startActivitySync(intent);
        try {
            assertTrue(await().contains("已连接服务器"));
            inst.runOnMainSync(() -> {
                assertEquals(3,((ViewPager2)activity.findViewById(R.id.banner_pager)).getAdapter().getItemCount());
                assertTrue(activity.findViewById(R.id.retry_button).isEnabled());
            });
            load("http://10.0.2.2:8080/order/fixtures/empty/");assertTrue(await().contains("暂无店铺"));
            inst.runOnMainSync(() -> assertEquals(View.GONE,activity.findViewById(R.id.banner_container).getVisibility()));
            load("http://10.0.2.2:8080/order/fixtures/invalid/");assertTrue(await().contains("数据格式错误"));
            load("http://10.0.2.2:8080/order/fixtures/bad-banner/");assertTrue(await().contains("数据格式错误"));
            load("http://10.0.2.2:8080/order/missing/");assertTrue(await().contains("HTTP 404"));
            load("http://10.0.2.2:18089/order/");String unavailable=await();assertTrue(unavailable,unavailable.contains("无法连接服务器") || unavailable.contains("超时"));
            inst.runOnMainSync(() -> activity.findViewById(R.id.offline_button).performClick());
            assertTrue(await().contains("离线演示数据"));
            load("http://10.0.2.2:8080/order/"); assertTrue(await().contains("已连接服务器"));
            inst.runOnMainSync(() -> activity.findViewById(R.id.retry_button).performClick());
            assertTrue(await().contains("已连接服务器"));
            load("http://10.0.2.2:8080/order/fixtures/single-banner/"); assertTrue(await().contains("已连接服务器"));
            inst.runOnMainSync(() -> assertEquals(1,((ViewPager2)activity.findViewById(R.id.banner_pager)).getAdapter().getItemCount()));
        } finally { inst.runOnMainSync(activity::finish); }
    }
    @Test public void relativeHttpImagesAndCancellation() throws Exception {
        CatalogRepository repo=new CatalogRepository();
        CatalogRepository.Catalog data=repo.load("http://10.0.2.2:8080/order/");
        assertEquals(3,data.shops.size()); assertEquals(3,data.banners.size());
        String image=data.shops.get(0).getFoodList().get(0).getFoodPic();
        assertTrue(image.startsWith("http://10.0.2.2:8080/order/img/"));
        android.graphics.Bitmap bitmap=com.bumptech.glide.Glide.with(inst.getTargetContext())
            .load(image).asBitmap().into(100,100).get(10,java.util.concurrent.TimeUnit.SECONDS);
        assertNotNull(bitmap);
        repo.close();
        try { repo.load("http://10.0.2.2:8080/order/"); fail("Closed repository must reject requests"); }
        catch(java.io.IOException expected) { assertTrue(expected.getMessage().contains("取消")); }
    }
    @Test public void activeRequestCancellationAndReadTimeout() throws Exception {
        java.util.concurrent.ExecutorService executor=java.util.concurrent.Executors.newSingleThreadExecutor();
        try(java.net.ServerSocket server=new java.net.ServerSocket(0)) {
            CatalogRepository repo=new CatalogRepository();
            java.util.concurrent.Future<Boolean> request=executor.submit(() -> {
                try { repo.load("http://127.0.0.1:"+server.getLocalPort()+"/"); return false; }
                catch(java.io.IOException expected) { return true; }
            });
            server.setSoTimeout(3000);
            try(java.net.Socket socket=server.accept()) {
                repo.close(); assertTrue(request.get(3,java.util.concurrent.TimeUnit.SECONDS));
            }
        } finally { executor.shutdownNow(); }
        java.util.concurrent.ExecutorService timeoutExecutor=java.util.concurrent.Executors.newSingleThreadExecutor();
        CatalogRepository timeoutRepo=new CatalogRepository();
        try(java.net.ServerSocket server=new java.net.ServerSocket(0)) {
            java.util.concurrent.Future<Boolean> request=timeoutExecutor.submit(() -> {
                try { timeoutRepo.load("http://127.0.0.1:"+server.getLocalPort()+"/"); return false; }
                catch(java.net.SocketTimeoutException expected) { return true; }
            });
            server.setSoTimeout(3000);
            try(java.net.Socket socket=server.accept()) {
                assertTrue(request.get(15,java.util.concurrent.TimeUnit.SECONDS));
            }
        } finally { timeoutRepo.close(); timeoutExecutor.shutdownNow(); }
    }
}
