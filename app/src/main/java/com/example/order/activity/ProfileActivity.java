package com.example.order.activity;

import android.os.Bundle;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import com.example.order.R;
import com.example.order.api.BusinessApi;
import com.google.gson.JsonObject;

public class ProfileActivity extends AppCompatActivity {
 private EditText nickname,newPhone,code;private Spinner gender;private TextView currentPhone;
 private String ticket="";private boolean busy;private static final String[] GENDERS={"保密","男","女"};

 @Override protected void onCreate(Bundle state){
  super.onCreate(state);setContentView(R.layout.activity_profile);
  findViewById(R.id.btn_back).setOnClickListener(v->finish());
  currentPhone=findViewById(R.id.tv_current_phone);nickname=findViewById(R.id.et_nickname);gender=findViewById(R.id.sp_gender);
  newPhone=findViewById(R.id.et_new_phone);code=findViewById(R.id.et_code);
  gender.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,GENDERS));
  findViewById(R.id.btn_save_profile).setOnClickListener(v->saveProfile());
  findViewById(R.id.btn_send_code).setOnClickListener(v->sendCode());
  findViewById(R.id.btn_change_phone).setOnClickListener(v->changePhone());
  loadProfile();
 }
 private BusinessApi api(){return new BusinessApi(this);}
 private void loadProfile(){
  BusinessApi.IO.execute(()->{try{JsonObject p=api().get("auth/profile").getAsJsonObject();runOnUiThread(()->{if(isFinishing()||isDestroyed())return;
   currentPhone.setText("当前手机号："+(p.has("phone")&&!p.get("phone").isJsonNull()?p.get("phone").getAsString():"未绑定"));
   nickname.setText(p.has("nickname")&&!p.get("nickname").isJsonNull()?p.get("nickname").getAsString():"");
   String g=p.has("gender")&&!p.get("gender").isJsonNull()?p.get("gender").getAsString():"保密";
   for(int i=0;i<GENDERS.length;i++)if(GENDERS[i].equals(g))gender.setSelection(i);
  });}catch(Exception e){runOnUiThread(()->{if(!isFinishing()&&!isDestroyed())Toast.makeText(this,"资料加载失败："+e.getMessage(),Toast.LENGTH_LONG).show();});}});
 }
 private void saveProfile(){
  if(busy)return;busy=true;
  JsonObject body=new JsonObject();body.addProperty("nickname",nickname.getText().toString().trim());body.addProperty("gender",GENDERS[gender.getSelectedItemPosition()]);body.addProperty("avatar","");
  BusinessApi.IO.execute(()->{try{api().call("PUT","auth/profile",body,true);runOnUiThread(()->{if(isFinishing()||isDestroyed())return;busy=false;Toast.makeText(this,"资料已保存",Toast.LENGTH_SHORT).show();loadProfile();});}catch(Exception e){runOnUiThread(()->{if(isFinishing()||isDestroyed())return;busy=false;Toast.makeText(this,e.getMessage(),Toast.LENGTH_LONG).show();});}});
 }
 private void sendCode(){
  String number=newPhone.getText().toString().trim();
  if(!number.matches("^1[3-9]\\d{9}$")){newPhone.setError("请输入有效的11位手机号");return;}
  if(busy)return;busy=true;ticket="";
  JsonObject body=new JsonObject();body.addProperty("phone",number);body.addProperty("purpose","BIND");
  BusinessApi.IO.execute(()->{try{JsonObject r=api().call("POST","auth/codes/send",body,true).getAsJsonObject();runOnUiThread(()->{if(isFinishing()||isDestroyed())return;busy=false;
   if(r.has("demoCode"))Toast.makeText(this,"本地演示验证码："+r.get("demoCode").getAsString(),Toast.LENGTH_LONG).show();
   else Toast.makeText(this,"验证码已发送（演示环境不发送真实短信）",Toast.LENGTH_SHORT).show();
  });}catch(Exception e){runOnUiThread(()->{if(isFinishing()||isDestroyed())return;busy=false;Toast.makeText(this,e.getMessage(),Toast.LENGTH_LONG).show();});}});
 }
 private void changePhone(){
  if(busy)return;
  String number=newPhone.getText().toString().trim();String value=code.getText().toString().trim();
  if(!number.matches("^1[3-9]\\d{9}$")){newPhone.setError("请输入有效的11位手机号");return;}
  if(!value.matches("[0-9]{6}")){code.setError("请输入6位验证码");return;}
  busy=true;
  JsonObject verify=new JsonObject();verify.addProperty("phone",number);verify.addProperty("purpose","BIND");verify.addProperty("code",value);
  BusinessApi.IO.execute(()->{try{
   JsonObject v=api().call("POST","auth/codes/verify",verify,true).getAsJsonObject();
   String tk=v.get("ticket").getAsString();
   JsonObject body=new JsonObject();body.addProperty("phone",number);body.addProperty("ticket",tk);
   JsonObject r=api().call("POST","auth/phone/change",body,true).getAsJsonObject();
   getSharedPreferences("business-session",MODE_PRIVATE).edit().putString("account",number).apply();
   runOnUiThread(()->{if(isFinishing()||isDestroyed())return;busy=false;new androidx.appcompat.app.AlertDialog.Builder(this).setTitle("操作成功").setMessage(r.get("message").getAsString()).setCancelable(false).setPositiveButton("完成",(d,w)->finish()).show();loadProfile();});
  }catch(Exception e){runOnUiThread(()->{if(isFinishing()||isDestroyed())return;busy=false;Toast.makeText(this,e.getMessage(),Toast.LENGTH_LONG).show();});}});
 }
}
