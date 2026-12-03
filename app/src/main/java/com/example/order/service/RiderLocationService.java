package com.example.order.service;
import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.location.*;
import android.os.*;
import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;
import com.example.order.R;
import com.example.order.api.RiderApi;
import com.google.gson.*;
import java.text.SimpleDateFormat;
import java.util.*;
public class RiderLocationService extends Service implements LocationListener {
 private LocationManager manager;private final Handler handler=new Handler(Looper.getMainLooper());private boolean sending,checking;private long lastSent;private volatile boolean stopped;
 private final Runnable heartbeat=new Runnable(){public void run(){if(stopped)return;if(!checking){checking=true;RiderApi.IO.execute(()->{boolean stop=false;try{RiderApi api=new RiderApi(RiderLocationService.this);if(!api.loggedIn()||!api.get("rider/me").getAsJsonObject().get("online").getAsBoolean())stop=true;}catch(Exception ignored){}boolean end=stop;handler.post(()->{checking=false;if(end)stopSelf();});});}handler.postDelayed(this,15000);}};
 @Override public void onCreate(){super.onCreate();if(Build.VERSION.SDK_INT>=26)((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).createNotificationChannel(new NotificationChannel("rider-location","骑手配送定位",NotificationManager.IMPORTANCE_LOW));}
 private void status(String text){getSharedPreferences("rider-location",MODE_PRIVATE).edit().putString("status",text).apply();}
 @Override public int onStartCommand(Intent intent,int flags,int id){
  Intent screen=new Intent(this,com.example.order.activity.RiderActivity.class);
  PendingIntent open=PendingIntent.getActivity(this,0,screen,PendingIntent.FLAG_UPDATE_CURRENT|(Build.VERSION.SDK_INT>=23?PendingIntent.FLAG_IMMUTABLE:0));
  Intent stop=new Intent(this,RiderLocationService.class).setAction("STOP");PendingIntent stopIntent=PendingIntent.getService(this,1,stop,PendingIntent.FLAG_UPDATE_CURRENT|(Build.VERSION.SDK_INT>=23?PendingIntent.FLAG_IMMUTABLE:0));
  startForeground(701,new NotificationCompat.Builder(this,"rider-location").setSmallIcon(R.mipmap.ic_launcher).setContentTitle("骑手定位正在运行").setContentText("上线期间共享位置用于调度，任务期间向订单用户展示").setContentIntent(open).addAction(0,"停止定位",stopIntent).setOngoing(true).build());
  if(intent!=null&&"STOP".equals(intent.getAction())){stopSelf();return START_NOT_STICKY;}
  if(ContextCompat.checkSelfPermission(this,Manifest.permission.ACCESS_FINE_LOCATION)!=PackageManager.PERMISSION_GRANTED&&ContextCompat.checkSelfPermission(this,Manifest.permission.ACCESS_COARSE_LOCATION)!=PackageManager.PERMISSION_GRANTED){status("缺少定位权限，请在骑手页面授权");stopSelf();return START_NOT_STICKY;}
  if(manager==null){manager=(LocationManager)getSystemService(LOCATION_SERVICE);try{boolean enabled=false;for(String provider:new String[]{LocationManager.GPS_PROVIDER,LocationManager.NETWORK_PROVIDER})if(manager.isProviderEnabled(provider)){manager.requestLocationUpdates(provider,5000,0,this);enabled=true;}status(enabled?"等待设备GPS定位…":"设备定位未开启，请开启定位后重试");handler.post(heartbeat);}catch(SecurityException e){status("定位权限已撤销");stopSelf();}}
  return START_NOT_STICKY;
 }
 @Override public void onLocationChanged(Location location){
  if(stopped||sending||SystemClock.elapsedRealtime()-lastSent<4000)return;
  // Ignore cached fixes; use the device fix time so stale samples cannot masquerade as live positions.
  if(System.currentTimeMillis()-location.getTime()>120000)return;
  sending=true;lastSent=SystemClock.elapsedRealtime();
  JsonObject data=new JsonObject();data.addProperty("latitude",location.getLatitude());data.addProperty("longitude",location.getLongitude());data.addProperty("accuracy",location.hasAccuracy()?location.getAccuracy():1000);
  SimpleDateFormat iso=new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",Locale.US);iso.setTimeZone(TimeZone.getTimeZone("UTC"));data.addProperty("observedAt",iso.format(new Date(location.getTime())));data.addProperty("source","GPS");
  RiderApi.IO.execute(()->{try{if(stopped)return;new RiderApi(this).post("rider/location",data);status("GPS已上传："+location.getLatitude()+", "+location.getLongitude()+"，精度约"+(int)location.getAccuracy()+"米");}catch(Exception e){status("位置上传失败："+e.getMessage());}finally{handler.post(()->sending=false);}});
 }
 @Override public void onProviderDisabled(String provider){status("定位提供方已关闭："+provider);}
 @Override public void onProviderEnabled(String provider){}
 @Override public void onStatusChanged(String provider,int state,Bundle extras){}
 @Override public void onDestroy(){stopped=true;handler.removeCallbacksAndMessages(null);if(manager!=null)try{manager.removeUpdates(this);}catch(Exception ignored){}status("定位已停止");super.onDestroy();}
 @Override public IBinder onBind(Intent i){return null;}
}
