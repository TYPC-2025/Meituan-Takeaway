package com.example.order.api;
import android.content.Context;
import android.content.SharedPreferences;
import com.google.gson.*;
import okhttp3.*;
import java.io.IOException;
import java.util.concurrent.*;
public class RiderApi {
 public static final ExecutorService IO=Executors.newSingleThreadExecutor();
 private final SharedPreferences prefs;private static final OkHttpClient CLIENT=new OkHttpClient.Builder().callTimeout(15,TimeUnit.SECONDS).build();
 public RiderApi(Context context){prefs=context.getApplicationContext().getSharedPreferences("rider-session",Context.MODE_PRIVATE);}
 public boolean loggedIn(){return !prefs.getString("token","").isEmpty();}
 public JsonElement call(String method,String path,JsonObject body)throws IOException{
  Request.Builder request=new Request.Builder().url(BusinessApi.BASE+path);String token=prefs.getString("token","");if(!token.isEmpty())request.header("Authorization","Bearer "+token);
  request.method(method,body==null?null:RequestBody.create(MediaType.parse("application/json; charset=utf-8"),body.toString()));
  try(Response response=CLIENT.newCall(request.build()).execute()){
   JsonElement data=new JsonParser().parse(response.body().string());if(!response.isSuccessful()){if(response.code()==401)prefs.edit().clear().commit();throw new IOException(data.getAsJsonObject().get("message").getAsString());}return data;
  }
 }
 public void login(String account,String password)throws IOException{JsonObject data=new JsonObject();data.addProperty("account",account);data.addProperty("password",password);JsonObject result=call("POST","rider/auth/login",data).getAsJsonObject();prefs.edit().putString("token",result.get("token").getAsString()).commit();}
 public JsonElement get(String path)throws IOException{return call("GET",path,null);}
 public JsonElement post(String path,JsonObject data)throws IOException{return call("POST",path,data);}
 public void logout()throws IOException{try{post("auth/logout",new JsonObject());}finally{prefs.edit().clear().commit();}}
}
