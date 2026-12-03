package com.example.order.data;
@androidx.room.Entity(tableName="cart",primaryKeys={"shopId","foodId","variantKey"})
public class CartRow {
 public int shopId,foodId,quantity;public long updatedAt;
 @androidx.annotation.NonNull @androidx.room.ColumnInfo(defaultValue="''") public String variantKey="";
 @androidx.room.ColumnInfo(defaultValue="0") public long skuId;
 public String optionIds;
}
