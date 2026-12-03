package com.example.order.activity;
import android.os.Bundle;
import android.content.Intent;
import android.view.View;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import com.example.order.R;
import com.example.order.api.BusinessApi;
public class LoginActivity extends AppCompatActivity {
 @Override public void onCreate(Bundle state){super.onCreate(state);setContentView(R.layout.activity_login);
  EditText account=findViewById(R.id.editText1),password=findViewById(R.id.editText2);Button login=findViewById(R.id.button1);
  Button rider=findViewById(R.id.rider_entry);rider.setOnClickListener(v->startActivity(new Intent(this,RiderActivity.class)));
  findViewById(R.id.register_entry).setOnClickListener(v->startActivity(new Intent(this,AccountActivity.class).putExtra("mode","REGISTER")));
  findViewById(R.id.forgot_password).setOnClickListener(v->startActivity(new Intent(this,AccountActivity.class).putExtra("mode","RESET").putExtra("phone",account.getText().toString().trim())));
  if(getIntent().hasExtra("account"))account.setText(getIntent().getStringExtra("account"));
  TextView error=findViewById(R.id.login_error),toggle=findViewById(R.id.toggle_password),demo=findViewById(R.id.demo_info);
  boolean debuggable=(getApplicationInfo().flags & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE)!=0;
  View demoToggle=findViewById(R.id.demo_toggle);
  if(!debuggable){demoToggle.setVisibility(android.view.View.GONE);demo.setVisibility(android.view.View.GONE);}
  toggle.setOnClickListener(v->{boolean hidden=password.getTransformationMethod() instanceof android.text.method.PasswordTransformationMethod;password.setTransformationMethod(hidden?android.text.method.HideReturnsTransformationMethod.getInstance():android.text.method.PasswordTransformationMethod.getInstance());password.setSelection(password.length());toggle.setText(hidden?"隐藏":"显示");toggle.setContentDescription(hidden?"隐藏密码":"显示密码");});
  if(debuggable)findViewById(R.id.demo_toggle).setOnClickListener(v->{boolean show=demo.getVisibility()!=android.view.View.VISIBLE;demo.setVisibility(show?android.view.View.VISIBLE:android.view.View.GONE);((TextView)v).setText(show?"收起演示账号  ⌃":"查看演示账号  ⌄");});
  account.setHint("手机号或演示账号");login.setOnClickListener(v->{
   String name=account.getText().toString().trim(),secret=password.getText().toString();
   if(name.isEmpty()||secret.isEmpty()){error.setText("请填写账号和密码");error.setVisibility(android.view.View.VISIBLE);return;}
   error.setVisibility(android.view.View.GONE);
   login.setEnabled(false);login.setText("正在登录…");
   BusinessApi.IO.execute(()->{try{new BusinessApi(this).login(name,secret);runOnUiThread(()->{if(isFinishing()||isDestroyed())return;startActivity(new Intent(this,ShopActivity.class));finish();});}
    catch(Exception e){runOnUiThread(()->{if(isFinishing()||isDestroyed())return;login.setEnabled(true);login.setText("登录");error.setText("登录失败："+e.getMessage());error.setVisibility(android.view.View.VISIBLE);});}
   });
  });
 }
}
