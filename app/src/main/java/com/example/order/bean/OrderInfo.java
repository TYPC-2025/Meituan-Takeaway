package com.example.order.bean;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/** Independent order snapshot. Mutable FoodBeans are always copied. */
public final class OrderInfo implements Serializable {
    private static final long serialVersionUID = 1L;
    private final int shopId;
    private final String address, phone;
    private final String contactName;
    private final List<FoodBean> items;
    private final BigDecimal subtotal, deliveryFee, total;
    public OrderInfo(int shopId, String address, String phone, List<FoodBean> items, BigDecimal deliveryFee) {
        this(shopId,address,phone,items,deliveryFee,"");
    }
    public OrderInfo(int shopId,String address,String phone,List<FoodBean> items,BigDecimal deliveryFee,String contactName) {
        this.contactName=contactName;
        this.shopId = shopId; this.address = address; this.phone = phone;
        this.items = copy(items); this.deliveryFee = deliveryFee;
        BigDecimal sum = BigDecimal.ZERO;
        for (FoodBean food : this.items) sum = sum.add(food.getPrice().multiply(BigDecimal.valueOf(food.getCount())));
        subtotal = sum; total = sum.add(deliveryFee);
    }
    private static List<FoodBean> copy(List<FoodBean> source) {
        List<FoodBean> result = new ArrayList<>();
        for (FoodBean food : source) {
            FoodBean item = new FoodBean();
            item.skuId=food.skuId;item.optionIds=food.optionIds==null?new ArrayList<>():new ArrayList<>(food.optionIds);item.selectionText=food.selectionText;
            item.setFoodId(food.getFoodId()); item.setFoodName(food.getFoodName());
            item.setTaste(food.getTaste()); item.setSaleNum(food.getSaleNum());
            item.setPrice(food.getPrice()); item.setCount(food.getCount()); item.setFoodPic(food.getFoodPic());
            result.add(item);
        }
        return result;
    }
    public int getShopId() { return shopId; }
    public String getContactName() { return contactName; }
    public String getAddress() { return address; }
    public String getPhone() { return phone; }
    public List<FoodBean> getItems() { return copy(items); }
    public BigDecimal getSubtotal() { return subtotal; }
    public BigDecimal getDeliveryFee() { return deliveryFee; }
    public BigDecimal getTotal() { return total; }
}
