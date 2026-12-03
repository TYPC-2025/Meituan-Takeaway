package com.example.order.utils;

import com.example.order.bean.ShopBean;
import com.example.order.bean.FoodBean;
import com.example.order.bean.BannerBean;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.io.IOException;
import java.util.List;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import okhttp3.*;

/** Blocking requests run only on the Activity's background executor. */
public final class CatalogRepository {
    private final OkHttpClient client = new OkHttpClient.Builder()
        .connectTimeout(5,TimeUnit.SECONDS).readTimeout(8,TimeUnit.SECONDS)
        .callTimeout(12,TimeUnit.SECONDS).build();
    private final List<Call> calls = new CopyOnWriteArrayList<>();
    private volatile boolean closed;
    public static final class Catalog {
        public final List<ShopBean> shops;
        public final List<BannerBean> banners;
        Catalog(List<ShopBean> shops,List<BannerBean> banners) { this.shops=shops; this.banners=banners; }
    }
    public static final class HttpFailure extends IOException {
        public HttpFailure(int code) { super("服务器返回 HTTP " + code); }
    }
    public Catalog load(String baseUrl) throws IOException {
        HttpUrl base = HttpUrl.parse(baseUrl.endsWith("/")?baseUrl:baseUrl+"/");
        if(base==null) throw new IllegalArgumentException("服务器地址无效");
        Gson gson=new Gson();
        List<ShopBean> shops=gson.fromJson(get(base.resolve(Constant.REQUEST_SHOP_URL)),
            new TypeToken<List<ShopBean>>(){}.getType());
        List<BannerBean> banners=gson.fromJson(get(base.resolve(Constant.REQUEST_BANNER_URL)),
            new TypeToken<List<BannerBean>>(){}.getType());
        if(shops==null || banners==null) throw new IllegalArgumentException("数据必须为数组");
        Set<Integer> ids=new HashSet<>();
        for(ShopBean shop:shops) {
            if(shop==null || !ids.add(shop.getId()) || shop.getShopName()==null || shop.getFoodList()==null
                || shop.getOfferPrice()==null || shop.getOfferPrice().signum()<0
                || shop.getDistributionCost()==null || shop.getDistributionCost().signum()<0)
                throw new IllegalArgumentException("店铺字段不完整");
            shop.setShopPic(resolve(base,shop.getShopPic()));
            Set<Integer> foodIds=new HashSet<>();
            for(FoodBean food:shop.getFoodList()) {
                if(food==null || food.getFoodName()==null || !foodIds.add(food.getFoodId())
                    || food.getPrice()==null || food.getPrice().signum()<0)
                    throw new IllegalArgumentException("菜品字段不完整");
                food.setCount(0); food.setFoodPic(resolve(base,food.getFoodPic()));
            }
        }
        for(BannerBean banner:banners) {
            if(banner==null || !ids.contains(banner.getShopId())) throw new IllegalArgumentException("广告关联店铺不存在");
            banner.setImageUrl(resolve(base,banner.getImageUrl()));
        }
        return new Catalog(shops,banners);
    }
    private static String resolve(HttpUrl base,String path) {
        if(path==null || path.trim().isEmpty()) return null; // Glide renders its fallback.
        HttpUrl url=base.resolve(path);
        if(url==null) throw new IllegalArgumentException("图片地址无效");
        return url.toString();
    }
    private String get(HttpUrl url) throws IOException {
        if(closed) throw new IOException("请求已取消");
        Call call=client.newCall(new Request.Builder().url(url).build()); calls.add(call);
        try {
            if(closed) { call.cancel(); throw new IOException("请求已取消"); }
            try(Response response=call.execute()) {
                if(!response.isSuccessful()) throw new HttpFailure(response.code());
                if(response.body()==null) throw new IOException("服务器响应为空");
                return response.body().string();
            }
        } finally { calls.remove(call); }
    }
    public void close() { closed=true; for(Call call:calls) call.cancel(); }
}
