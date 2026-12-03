package com.example.order.bean;

import java.io.Serializable;
import java.math.BigDecimal;

public class FoodBean implements Serializable {
    private static final long serialVersionUID = 1L; //序列化时保持FoodBean类版本的兼容性
    public static class Sku implements Serializable {public long id;public String name;public BigDecimal extraPrice;public int stock,maxQuantity;public boolean enabled;}
    public static class Option implements Serializable {public long id;public String group,name;public BigDecimal price;}
    public java.util.List<Sku> skus;
    public java.util.List<Option> options;
    public boolean onSale=true;
    public long skuId;
    public String category="招牌套餐";
    public java.util.List<Long> optionIds=new java.util.ArrayList<>();
    public String selectionText="";
    public String cartKey(){java.util.List<Long> sorted=new java.util.ArrayList<>(optionIds==null?java.util.Collections.emptyList():optionIds);java.util.Collections.sort(sorted);return foodId+":"+skuId+":"+sorted;}
    public String displayName(){return foodName+(selectionText==null||selectionText.isEmpty()?"":"\n"+selectionText);}
    private int foodId;         //菜的id
    private String foodName;   //菜的名称
    private String taste;      //菜的口味
    private int saleNum;       //月售量
    private BigDecimal price; //价格
    private int count;         //添加到购物车中的数量
    private String foodPic;   //菜的图片
    public int getFoodId() {
        return foodId;
    }
    public void setFoodId(int foodId) {
        this.foodId = foodId;
    }
    public String getFoodName() {
        return foodName;
    }
    public void setFoodName(String foodName) {
        this.foodName = foodName;
    }
    public String getTaste() {
        return taste;
    }
    public void setTaste(String taste) {
        this.taste = taste;
    }
    public int getSaleNum() {
        return saleNum;
    }
    public void setSaleNum(int saleNum) {
        this.saleNum = saleNum;
    }
    public BigDecimal getPrice() {
        return price;
    }
    public void setPrice(BigDecimal price) {
        this.price = price;
    }
    public String getFoodPic() {
        return foodPic;
    }
    public void setFoodPic(String foodPic) {
        this.foodPic = foodPic;
    }
    public int getCount() {
        return count;
    }
    public void setCount(int count) {
        this.count = count;
    }
}
