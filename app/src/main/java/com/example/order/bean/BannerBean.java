package com.example.order.bean;

import java.io.Serializable;

public class BannerBean implements Serializable {
    private static final long serialVersionUID = 1L;
    private int shopId;
    private String imageUrl;
    public BannerBean(int shopId, String imageUrl) {
        this.shopId = shopId;
        this.imageUrl = imageUrl;
    }
    public int getShopId() { return shopId; }
    public void setShopId(int shopId) { this.shopId = shopId; }
    public String getImageUrl() { return imageUrl; }
    public void setImageUrl(String imageUrl) { this.imageUrl = imageUrl; }
}
