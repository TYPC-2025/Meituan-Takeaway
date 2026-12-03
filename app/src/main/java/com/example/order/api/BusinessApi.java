package com.example.order.api;
import android.content.Context;
import android.content.SharedPreferences;
import com.google.gson.*;
import okhttp3.*;
import java.io.IOException;
import java.util.concurrent.*;

public final class BusinessApi {
 public static final String BASE="http://10.0.2.2:8081/api/v1/";
 public static final ExecutorService IO=Executors.newSingleThreadExecutor();
 private static final OkHttpClient CLIENT=new OkHttpClient.Builder().connectTimeout(5,TimeUnit.SECONDS).readTimeout(12,TimeUnit.SECONDS).callTimeout(18,TimeUnit.SECONDS).build();
 private final SharedPreferences prefs;
 public BusinessApi(Context context){prefs=context.getApplicationContext().getSharedPreferences("business-session",Context.MODE_PRIVATE);}
 public String user(){return prefs.getString("userId","guest");}
 public boolean loggedIn(){return !prefs.getString("token","").isEmpty();}
 public void login(String account,String password)throws IOException {
  JsonObject body=new JsonObject();body.addProperty("account",account);body.addProperty("password",password);
  JsonObject result=call("POST","auth/login",body,false).getAsJsonObject();
  prefs.edit().putString("token",result.get("token").getAsString()).putString("userId",result.get("userId").getAsString()).putString("account",account).commit();
 }
 public void logout()throws IOException {try{call("POST","auth/logout",new JsonObject(),true);}finally{prefs.edit().clear().commit();}}
 public static final class Failure extends IOException {public final int status;public Failure(int status,String message){super(message);this.status=status;}}
 public JsonElement call(String method,String path,JsonElement data,boolean authenticated)throws IOException {
  Request.Builder request=new Request.Builder().url(BASE+path);
  if(authenticated){String token=prefs.getString("token","");if(token.isEmpty())throw new Failure(401,"请先登录");request.header("Authorization","Bearer "+token);}
  RequestBody body=data==null?null:RequestBody.create(MediaType.parse("application/json; charset=utf-8"),data.toString());
  request.method(method,body);
  try(Response response=CLIENT.newCall(request.build()).execute()){
   String text=response.body()==null?"{}":response.body().string();JsonElement result;
   try{result=new JsonParser().parse(text);}catch(Exception e){throw new IOException("服务响应格式错误",e);}
   if(!response.isSuccessful()){
    if(response.code()==401)prefs.edit().remove("token").commit();
    String message=result.isJsonObject()&&result.getAsJsonObject().has("message")?result.getAsJsonObject().get("message").getAsString():"服务返回 HTTP "+response.code();
    throw new Failure(response.code(),message);
   }
   return result;
  }
 }
 public JsonElement get(String path)throws IOException{return call("GET",path,null,true);}
 public JsonElement post(String path,JsonElement body)throws IOException{return call("POST",path,body,true);}
}
