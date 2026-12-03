package com.example.order.activity;
import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.webkit.*;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import com.example.order.R;
public class DemoMapActivity extends AppCompatActivity {
 private WebView map;private GeolocationPermissions.Callback locationCallback;private String locationOrigin;
 @Override public void onCreate(Bundle s){super.onCreate(s);setContentView(R.layout.activity_demo_map);
  findViewById(R.id.btn_map_back).setOnClickListener(v->finish());
  map=findViewById(R.id.map_web);
  map.getSettings().setJavaScriptEnabled(true);map.getSettings().setGeolocationEnabled(true);map.getSettings().setAllowFileAccess(true);map.getSettings().setAllowFileAccessFromFileURLs(false);map.getSettings().setAllowUniversalAccessFromFileURLs(false);
  map.addJavascriptInterface(new Object(){@JavascriptInterface public void selected(double lat,double lon,String label){if(Double.isNaN(lat)||Double.isNaN(lon)||Math.abs(lat)>90||Math.abs(lon)>180)return;runOnUiThread(()->{Intent data=new Intent();data.putExtra("latitude",lat);data.putExtra("longitude",lon);data.putExtra("place",label);setResult(RESULT_OK,data);finish();});}},"AndroidMap");
  map.setWebViewClient(new WebViewClient(){@Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){return true;}});
  map.setWebChromeClient(new WebChromeClient(){@Override public void onGeolocationPermissionsShowPrompt(String origin,GeolocationPermissions.Callback callback){if(ContextCompat.checkSelfPermission(DemoMapActivity.this,Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED){callback.invoke(origin,true,false);return;}locationOrigin=origin;locationCallback=callback;requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION},83);}});map.loadUrl("file:///android_asset/demo-map/index.html");}
 @Override public void onRequestPermissionsResult(int code,String[] p,int[] r){super.onRequestPermissionsResult(code,p,r);if(code==83&&locationCallback!=null){boolean ok=ContextCompat.checkSelfPermission(this,Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED||ContextCompat.checkSelfPermission(this,Manifest.permission.ACCESS_COARSE_LOCATION)==PackageManager.PERMISSION_GRANTED;locationCallback.invoke(locationOrigin,ok,false);locationCallback=null;}}
 @Override protected void onDestroy(){if(locationCallback!=null)locationCallback.invoke(locationOrigin,false,false);map.removeJavascriptInterface("AndroidMap");map.destroy();super.onDestroy();}
}
