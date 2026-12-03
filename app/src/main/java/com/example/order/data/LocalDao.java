package com.example.order.data;
@androidx.room.Dao
public abstract class LocalDao {
 @androidx.room.Query("SELECT * FROM addresses ORDER BY isDefault DESC,id") public abstract java.util.List<AddressBean> addresses();
 @androidx.room.Insert(onConflict=androidx.room.OnConflictStrategy.REPLACE) abstract long put(AddressBean a);
 @androidx.room.Query("UPDATE addresses SET isDefault=0") abstract void resetDefault();
 @androidx.room.Query("UPDATE addresses SET isDefault=1 WHERE id=:id") abstract void markDefault(long id);
 @androidx.room.Query("DELETE FROM addresses WHERE id=:id") abstract void removeAddress(long id);
 @androidx.room.Transaction public void saveAddress(AddressBean a){
   if(a.isDefault || addresses().isEmpty()){resetDefault();a.isDefault=true;}
   a.id=put(a);ensureDefault();
 }
 @androidx.room.Transaction public void deleteAddress(long id){removeAddress(id);ensureDefault();}
 @androidx.room.Transaction public void setDefault(long id){
   for(AddressBean a:addresses())if(a.id==id){resetDefault();markDefault(id);return;}
 }
 private void ensureDefault(){java.util.List<AddressBean> all=addresses();if(!all.isEmpty()&&!all.get(0).isDefault)markDefault(all.get(0).id);}
 @androidx.room.Query("SELECT * FROM cart WHERE shopId=:shop") public abstract java.util.List<CartRow> cart(int shop);
 @androidx.room.Query("DELETE FROM cart WHERE shopId=:shop") abstract void clearCart(int shop);
 @androidx.room.Insert abstract void putCart(java.util.List<CartRow> rows);
 @androidx.room.Transaction public void saveCart(int shop,java.util.List<CartRow> rows){clearCart(shop);putCart(rows);}
}
