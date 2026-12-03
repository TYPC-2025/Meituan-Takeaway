package com.example.order.activity;

import android.content.Intent;
import android.os.*;
import android.text.InputType;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import com.example.order.R;
import com.example.order.api.BusinessApi;
import com.google.gson.*;

/** Native two-step phone verification flow. Never stores passwords. */
public class AccountActivity extends AppCompatActivity {
 private String mode,proof="",verifiedPhone="";private EditText phone,code,password,confirm,oldPassword;
 private TextView status,demo;private Button send,verify,finish;private LinearLayout passwords,authPanel;
 private boolean busy;private long cooldown;private CountDownTimer countdown;
 private final java.util.List<android.view.View> inputs=new java.util.ArrayList<>();
 private boolean changing(){return "CHANGE".equals(mode);}
 @Override public void onCreate(Bundle state){super.onCreate(state);mode=getIntent().getStringExtra("mode");if(!"RESET".equals(mode)&&!"CHANGE".equals(mode))mode="REGISTER";
  if(state!=null){proof=state.getString("proof","");verifiedPhone=state.getString("verifiedPhone","");cooldown=state.getLong("cooldown",0);}
  setContentView(R.layout.activity_account);
  findViewById(R.id.tv_back).setOnClickListener(v->finish());
  TextView title=findViewById(R.id.account_title);TextView note=findViewById(R.id.account_note);
  title.setText(changing()?"修改登录密码":"RESET".equals(mode)?"找回登录密码":"手机号注册");
  note.setText(changing()?"验证当前密码后设置新密码，所有设备将退出登录。":"先验证手机号，再设置密码。本地演示验证码会显示在页面，不会发送真实短信。");
  status=findViewById(R.id.account_status);
  authPanel=findViewById(R.id.auth_panel);passwords=findViewById(R.id.passwords_panel);
  if(!changing()){
   phone=findViewById(R.id.et_phone);send=findViewById(R.id.btn_send);demo=findViewById(R.id.demo_code);
   code=findViewById(R.id.et_code);verify=findViewById(R.id.btn_verify);
   findViewById(R.id.btn_reset_verify).setOnClickListener(v->{proof="";verifiedPhone="";passwords.setVisibility(android.view.View.GONE);demo.setText("");setControls(true);restoreCooldown();message("请重新获取验证码后验证手机号");});
   phone.setText(!verifiedPhone.isEmpty()?verifiedPhone:getIntent().getStringExtra("phone"));
   inputs.add(phone);inputs.add(send);inputs.add(code);inputs.add(verify);
  }
  oldPassword=findViewById(R.id.et_old);password=findViewById(R.id.et_password);confirm=findViewById(R.id.et_confirm);
  finish=findViewById(R.id.btn_finish);
  inputs.add(oldPassword);inputs.add(password);inputs.add(confirm);inputs.add(finish);
  finish.setText(changing()?"确认修改密码":"RESET".equals(mode)?"确认重置密码":"完成注册");
  if(changing()){authPanel.setVisibility(android.view.View.GONE);}
  else{oldPassword.setVisibility(android.view.View.GONE);passwords.setVisibility(proof.isEmpty()?android.view.View.GONE:android.view.View.VISIBLE);phone.setEnabled(proof.isEmpty());send.setEnabled(proof.isEmpty());code.setEnabled(proof.isEmpty());verify.setEnabled(proof.isEmpty());}
  restoreCooldown();
  if(state!=null&&phone!=null)phone.setText(state.getString("phone",""));
 }
 private void message(String text){status.setText(text);}
 private String phoneValue(){String value=phone.getText().toString().trim();if(!value.matches("^1[3-9][0-9]{9}$")){phone.setError("请输入有效的11位手机号");return null;}return value;}
 interface Work {JsonObject run()throws Exception;}
 interface Result {void accept(JsonObject result);}
 private void request(Work work,Result result){if(busy)return;busy=true;setControls(false);BusinessApi.IO.execute(()->{try{JsonObject data=work.run();runOnUiThread(()->{if(isFinishing()||isDestroyed())return;busy=false;setControls(true);result.accept(data);});}catch(Exception e){runOnUiThread(()->{if(isFinishing()||isDestroyed())return;busy=false;setControls(true);message(e.getMessage());});}});}
 private void setControls(boolean enabled){for(android.view.View input:inputs)input.setEnabled(enabled);if(!changing()){phone.setEnabled(enabled&&proof.isEmpty());code.setEnabled(enabled&&proof.isEmpty());verify.setEnabled(enabled&&proof.isEmpty());send.setEnabled(enabled&&proof.isEmpty()&&SystemClock.elapsedRealtime()>=cooldown);}}
 private JsonObject unauth(String path,JsonObject body)throws Exception{return new BusinessApi(this).call("POST",path,body,false).getAsJsonObject();}
 private void sendCode(){String number=phoneValue();if(number==null)return;JsonObject body=new JsonObject();body.addProperty("phone",number);body.addProperty("purpose",mode);message("正在获取验证码…");request(()->unauth("auth/codes/send",body),result->{
  proof="";verifiedPhone="";passwords.setVisibility(android.view.View.GONE);cooldown=SystemClock.elapsedRealtime()+result.get("retryAfter").getAsLong()*1000;restoreCooldown();
  if(result.has("demoCode")){demo.setText("本地演示验证码："+result.get("demoCode").getAsString()+"\n5分钟有效，不会发送短信。");}else demo.setText("验证码已发送至手机号");message("请填写验证码并点击“验证手机号”");
 });}
 private void restoreCooldown(){if(countdown!=null)countdown.cancel();long left=cooldown-SystemClock.elapsedRealtime();if(left<=0){send.setText("获取验证码");send.setEnabled(!busy&&proof.isEmpty());return;}send.setEnabled(false);countdown=new CountDownTimer(left,1000){public void onTick(long remaining){send.setText("重新获取（"+((remaining+999)/1000)+"秒）");}public void onFinish(){send.setText("重新获取验证码");send.setEnabled(!busy&&proof.isEmpty());}}.start();}
 private void verifyCode(){String number=phoneValue();if(number==null)return;String value=code.getText().toString().trim();if(!value.matches("[0-9]{6}")){code.setError("请输入6位验证码");return;}JsonObject body=new JsonObject();body.addProperty("phone",number);body.addProperty("purpose",mode);body.addProperty("code",value);request(()->unauth("auth/codes/verify",body),result->{proof=result.get("ticket").getAsString();verifiedPhone=number;passwords.setVisibility(android.view.View.VISIBLE);setControls(true);demo.setText("");message("手机号验证通过，请在5分钟内设置新密码");password.requestFocus();});}
 private void submit(){String secret=password.getText().toString(),again=confirm.getText().toString();if(secret.length()<8||secret.length()>64||!secret.matches("(?s).*[A-Za-z].*")||!secret.matches("(?s).*[0-9].*")||secret.matches("(?s).*\\s.*")||secret.getBytes(java.nio.charset.StandardCharsets.UTF_8).length>72){password.setError("8—64位，含英文字母和数字，无空白，最多72字节");return;}if(!secret.equals(again)){confirm.setError("两次密码不一致");return;}JsonObject body=new JsonObject();body.addProperty("password",secret);
  if(changing()){if(oldPassword.getText().toString().isEmpty()){oldPassword.setError("请输入当前密码");return;}body.addProperty("oldPassword",oldPassword.getText().toString());}
  else{if(proof.isEmpty()){message("请先验证手机号");return;}body.addProperty("phone",verifiedPhone);body.addProperty("ticket",proof);}
  String path=changing()?"auth/password/change":"RESET".equals(mode)?"auth/password/reset":"auth/register";
  request(()->new BusinessApi(this).call("POST",path,body,changing()).getAsJsonObject(),result->{password.setText("");confirm.setText("");if(oldPassword!=null)oldPassword.setText("");if(!"REGISTER".equals(mode))getSharedPreferences("business-session",MODE_PRIVATE).edit().clear().commit();
   new androidx.appcompat.app.AlertDialog.Builder(this).setTitle("操作成功").setMessage(result.get("message").getAsString()).setCancelable(false).setPositiveButton("去登录",(d,w)->{Intent i=new Intent(this,LoginActivity.class);if(!verifiedPhone.isEmpty())i.putExtra("account",verifiedPhone);i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK);startActivity(i);finish();}).show();
  });
 }
 @Override protected void onSaveInstanceState(Bundle state){super.onSaveInstanceState(state);state.putString("proof",proof);state.putString("verifiedPhone",verifiedPhone);state.putLong("cooldown",cooldown);if(phone!=null)state.putString("phone",phone.getText().toString());}
 @Override protected void onDestroy(){if(countdown!=null)countdown.cancel();super.onDestroy();}
}
