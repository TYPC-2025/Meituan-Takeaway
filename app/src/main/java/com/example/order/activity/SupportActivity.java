package com.example.order.activity;
import android.app.Activity;
import android.os.Bundle;
import android.content.*;
import android.net.Uri;
import android.view.View;
import android.graphics.Bitmap;
import android.webkit.*;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import com.example.order.R;
import com.example.order.api.BusinessApi;
import com.google.gson.Gson;
public class SupportActivity extends AppCompatActivity {
 private WebView web;private ValueCallback<Uri[]> chooser;private static final String URL="http://10.0.2.2:8081/merchant/support.html";
 @Override public void onCreate(Bundle state){super.onCreate(state);setContentView(R.layout.activity_support);
  findViewById(R.id.btn_support_back).setOnClickListener(v->finish());
  web=findViewById(R.id.support_web);
  android.widget.ProgressBar progress=findViewById(R.id.support_progress);
  android.widget.LinearLayout errorPanel=findViewById(R.id.support_error);
  findViewById(R.id.support_retry).setOnClickListener(v->{errorPanel.setVisibility(View.GONE);web.reload();});
  web.getSettings().setJavaScriptEnabled(true);web.getSettings().setDomStorageEnabled(false);web.getSettings().setAllowFileAccess(false);web.getSettings().setAllowContentAccess(true);web.getSettings().setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
  web.setWebViewClient(new WebViewClient(){
   @Override public boolean shouldOverrideUrlLoading(WebView view,WebResourceRequest request){return !request.getUrl().toString().equals(URL);}
   @Override public void onPageStarted(WebView view,String url,Bitmap favicon){progress.setVisibility(View.VISIBLE);errorPanel.setVisibility(View.GONE);}
   @Override public void onPageFinished(WebView view,String url){progress.setVisibility(View.GONE);if(!URL.equals(url))return;String token=getSharedPreferences("business-session",MODE_PRIVATE).getString("token","");String order=getIntent().getStringExtra("orderId");long shop=getIntent().getLongExtra("shopId",0);Gson json=new Gson();String script="(function boot(n){if(window.setNativeSession){window.setNativeSession("+json.toJson(token)+","+json.toJson(order)+","+shop+");}else if(n>0){setTimeout(function(){boot(n-1)},100);}})(50);";view.evaluateJavascript(script,null);}
   @Override public void onReceivedError(WebView view,WebResourceRequest request,WebResourceError error){if(request.isForMainFrame()){progress.setVisibility(View.GONE);errorPanel.setVisibility(View.VISIBLE);((TextView)findViewById(R.id.support_error_text)).setText("售后页面加载失败："+error.getDescription()+"，请检查网络后重试");}}
  });
  web.setWebChromeClient(new WebChromeClient(){@Override public boolean onShowFileChooser(WebView view,ValueCallback<Uri[]> callback,FileChooserParams params){if(chooser!=null)chooser.onReceiveValue(null);chooser=callback;Intent pick=new Intent(Intent.ACTION_OPEN_DOCUMENT);pick.addCategory(Intent.CATEGORY_OPENABLE);pick.setType("image/*");pick.putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"image/jpeg","image/png"});pick.putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true);try{startActivityForResult(pick,91);}catch(Exception e){chooser.onReceiveValue(null);chooser=null;Toast.makeText(SupportActivity.this,"无法打开图片选择器",Toast.LENGTH_LONG).show();}return true;}});
  if(!new BusinessApi(this).loggedIn()){Toast.makeText(this,"请先登录用户账号",Toast.LENGTH_LONG).show();finish();return;}web.loadUrl(URL);
 }
 @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(request==91&&chooser!=null){Uri[] files=null;if(result==Activity.RESULT_OK&&data!=null){if(data.getClipData()!=null){int count=data.getClipData().getItemCount();if(count<=3){files=new Uri[count];for(int i=0;i<count;i++)files[i]=data.getClipData().getItemAt(i).getUri();}else Toast.makeText(this,"最多3张图片",Toast.LENGTH_LONG).show();}else if(data.getData()!=null)files=new Uri[]{data.getData()};}chooser.onReceiveValue(files);chooser=null;}}
 @Override protected void onDestroy(){if(chooser!=null)chooser.onReceiveValue(null);if(web!=null){web.stopLoading();web.destroy();}super.onDestroy();}
}
