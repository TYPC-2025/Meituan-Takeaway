package com.example.order.bean;

import com.google.gson.Gson;
import org.junit.Test;
import static org.junit.Assert.*;

public class CheckoutQuoteTest {
    private static final String JSON = "{" +
            "\"quoteId\":\"q123\",\"expiresAt\":\"2026-11-27T10:00:00.000Z\"," +
            "\"subtotal\":\"32.50\",\"packagingFee\":\"2.00\",\"deliveryFee\":\"3.00\"," +
            "\"discount\":\"5.00\",\"couponDiscount\":\"3.00\",\"total\":\"29.50\"," +
            "\"couponId\":7,\"allowed\":true,\"meetsMinimum\":true," +
            "\"deliveryDistanceKm\":1.25,\"deliveryRadiusKm\":\"3.00\"," +
            "\"distanceRule\":\"WGS84直线距离\",\"discountRule\":\"满50减5\"}";

    @Test
    public void parsesQuoteFields() {
        CheckoutQuote q = new Gson().fromJson(JSON, CheckoutQuote.class);
        assertEquals("q123", q.quoteId);
        assertEquals("32.50", q.subtotal);
        assertEquals("2.00", q.packagingFee);
        assertEquals("3.00", q.deliveryFee);
        assertEquals("5.00", q.discount);
        assertEquals("3.00", q.couponDiscount);
        assertEquals("29.50", q.total);
        assertEquals(Long.valueOf(7), q.couponId);
        assertTrue(q.allowed);
    }

    @Test
    public void summary_includesCouponLineAndTotal() {
        CheckoutQuote q = new Gson().fromJson(JSON, CheckoutQuote.class);
        String s = q.summary();
        assertTrue(s.contains("商品金额：￥32.50"));
        assertTrue(s.contains("店铺优惠：-￥5.00"));
        assertTrue(s.contains("优惠券：-￥3.00"));
        assertTrue(s.contains("应付：￥29.50"));
    }

    @Test
    public void summary_hidesCouponLineWhenNoCoupon() {
        CheckoutQuote q = new Gson().fromJson(JSON, CheckoutQuote.class);
        q.couponDiscount = "0.00";
        q.couponId = null;
        assertFalse(q.summary().contains("优惠券："));
    }
}
