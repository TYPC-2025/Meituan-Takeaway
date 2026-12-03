package com.example.order.api;
import com.example.order.data.AddressBean;
import com.google.gson.*;
import java.util.*;
import java.io.IOException;
public final class RemoteAddresses {
 private final BusinessApi api;private final Gson json=new Gson();
 public RemoteAddresses(android.content.Context context){api=new BusinessApi(context);}
 public List<AddressBean> addresses()throws IOException{
  List<AddressBean> result=new ArrayList<>();for(JsonElement item:api.get("addresses").getAsJsonArray())result.add(json.fromJson(item,AddressBean.class));return result;
 }
 public void saveAddress(AddressBean a)throws IOException {
  JsonObject data=json.toJsonTree(a).getAsJsonObject();data.remove("id");
  JsonObject result=api.call(a.id==0?"POST":"PUT",a.id==0?"addresses":"addresses/"+a.id,data,true).getAsJsonObject();a.id=result.get("id").getAsLong();
 }
 public void deleteAddress(long id)throws IOException{api.call("DELETE","addresses/"+id,null,true);}
 public void setDefault(long id)throws IOException{api.post("addresses/"+id+"/default",new JsonObject());}
}
