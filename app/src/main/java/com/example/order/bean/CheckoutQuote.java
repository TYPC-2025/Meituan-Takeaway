package com.example.order.bean;
public final class CheckoutQuote {
 public String quoteId,expiresAt,subtotal,packagingFee,deliveryFee,discount,couponDiscount,total,discountRule;
 public Long couponId;
 public boolean allowed,meetsMinimum;
 public Double deliveryDistanceKm; public String deliveryRadiusKm,distanceRule;
 public java.util.List<String> reasons;
 public String summary(){String couponLine=(couponDiscount==null||"0".equals(couponDiscount)||"0.00".equals(couponDiscount))?"":"\n优惠券：-￥"+couponDiscount;return "配送范围："+(deliveryDistanceKm==null?"坐标未配置":String.format(java.util.Locale.CHINA,"直线 %.2f 公里 / 半径 %s 公里",deliveryDistanceKm,deliveryRadiusKm))+"\n"+distanceRule+"\n商品金额：￥"+subtotal+"\n包装费：￥"+packagingFee+"\n配送费：￥"+deliveryFee+"\n店铺优惠：-￥"+discount+couponLine+"\n应付：￥"+total+"\n报价有效期：2分钟\n"+discountRule+(allowed?"":"\n不可下单："+android.text.TextUtils.join("；",reasons));}
}
