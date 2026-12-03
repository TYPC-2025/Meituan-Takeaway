package com.example.order.data;
@androidx.room.Entity(tableName="addresses")
public class AddressBean implements java.io.Serializable {
 @androidx.room.PrimaryKey(autoGenerate=true) public long id;
 public String contactName="",phone="",region="",detail="",label="";
 public boolean isDefault;
 @androidx.room.Ignore public Double latitude,longitude;
 public String fullAddress(){return region+" "+detail;}
}
