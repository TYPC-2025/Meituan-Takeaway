package com.example.order;

import android.app.*;
import android.content.*;
import android.os.SystemClock;
import android.view.*;
import android.widget.*;
import androidx.test.platform.app.InstrumentationRegistry;
import com.example.order.activity.*;
import com.example.order.api.BusinessApi;
import org.junit.Test;
import java.util.*;
import java.util.regex.*;
import static org.junit.Assert.*;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.Espresso.closeSoftKeyboard;
import static androidx.test.espresso.action.ViewActions.*;
import static androidx.test.espresso.matcher.ViewMatchers.*;
import static androidx.test.espresso.assertion.ViewAssertions.matches;

public class AccountUiTest {
 private final Instrumentation inst=InstrumentationRegistry.getInstrumentation();
 private final java.util.List<Activity> activities=new ArrayList<>();
 private Activity launch(Class<?> type,String mode){Intent intent=new Intent(inst.getTargetContext(),type).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);if(mode!=null)intent.putExtra("mode",mode);Activity a=inst.startActivitySync(intent);activities.add(a);return a;}
 private String find(View view,String prefix){if(view instanceof TextView){String text=((TextView)view).getText().toString();if(text.startsWith(prefix))return text;}if(view instanceof ViewGroup)for(int i=0;i<((ViewGroup)view).getChildCount();i++){String text=find(((ViewGroup)view).getChildAt(i),prefix);if(text!=null)return text;}return null;}
 private String waitText(Activity a,String prefix)throws Exception{long deadline=SystemClock.uptimeMillis()+15000;String[] value={null};do{inst.runOnMainSync(()->value[0]=find(a.getWindow().getDecorView(),prefix));if(value[0]!=null)return value[0];Thread.sleep(100);}while(SystemClock.uptimeMillis()<deadline);throw new AssertionError("Missing UI text: "+prefix);}
 private void waitDialog(String text)throws Exception{long deadline=SystemClock.uptimeMillis()+15000;do{try{onView(withText(text)).check(matches(isDisplayed()));return;}catch(AssertionError|androidx.test.espresso.NoMatchingViewException ignored){Thread.sleep(100);}}while(SystemClock.uptimeMillis()<deadline);throw new AssertionError("Missing dialog: "+text);}
 private void text(String hint,String value){onView(withHint(hint)).perform(scrollTo(),replaceText(value));closeSoftKeyboard();}
 private void verifyPhone(Activity a,String number)throws Exception{
  text("11位手机号",number);onView(withText("获取验证码")).perform(scrollTo(),click());String message=waitText(a,"本地演示验证码：");Matcher matcher=Pattern.compile("[0-9]{6}").matcher(message);assertTrue(matcher.find());text("6位验证码",matcher.group());onView(withText("验证手机号")).perform(scrollTo(),click());waitText(a,"手机号验证通过");
 }
 private void password(String first,String second){text("新密码（8—64位，含英文字母和数字）",first);text("再次输入新密码",second);}
 private Activity resultLogin()throws Exception{
  Instrumentation.ActivityMonitor monitor=inst.addMonitor(LoginActivity.class.getName(),null,false);onView(withText("去登录")).perform(click());Activity login=monitor.waitForActivityWithTimeout(5000);inst.removeMonitor(monitor);assertNotNull(login);activities.add(login);return login;
 }
 @Test public void registrationAndAuthenticatedPasswordChange()throws Exception{
  String number="139"+String.format(Locale.US,"%08d",Math.abs(UUID.randomUUID().getLeastSignificantBits()%100000000));
  try{
   Activity login=launch(LoginActivity.class,null);Instrumentation.ActivityMonitor monitor=inst.addMonitor(AccountActivity.class.getName(),null,false);
   onView(withId(R.id.register_entry)).perform(scrollTo(),click());Activity registration=monitor.waitForActivityWithTimeout(5000);inst.removeMonitor(monitor);assertNotNull(registration);activities.add(registration);
   verifyPhone(registration,number);password("UiAccount123","Mismatch456");onView(withText("完成注册")).perform(scrollTo(),click());onView(withHint("再次输入新密码")).check(matches(hasErrorText("两次密码不一致")));
   text("再次输入新密码","UiAccount123");onView(withText("完成注册")).perform(scrollTo(),click());waitDialog("注册成功，请登录");resultLogin();
   onView(withId(R.id.editText1)).check(matches(withText(number)));onView(withId(R.id.editText2)).perform(replaceText("UiAccount123"));closeSoftKeyboard();
   monitor=inst.addMonitor(ShopActivity.class.getName(),null,false);onView(withId(R.id.button1)).perform(scrollTo(),click());Activity shop=monitor.waitForActivityWithTimeout(6000);inst.removeMonitor(monitor);assertNotNull(shop);activities.add(shop);
   // Login twice so changing password must revoke another device's session as well.
   BusinessApi other=new BusinessApi(inst.getTargetContext());other.login(number,"UiAccount123");
   monitor=inst.addMonitor(AccountActivity.class.getName(),null,false);onView(withId(R.id.change_password)).perform(click());Activity change=monitor.waitForActivityWithTimeout(5000);inst.removeMonitor(monitor);assertNotNull(change);activities.add(change);
   text("当前密码","wrong-password");password("UiChanged456","UiChanged456");onView(withText("确认修改密码")).perform(scrollTo(),click());waitText(change,"当前密码不正确");
   text("当前密码","UiAccount123");onView(withText("确认修改密码")).perform(scrollTo(),click());waitDialog("密码已修改，所有设备需重新登录");resultLogin();
   assertFalse(new BusinessApi(inst.getTargetContext()).loggedIn());new BusinessApi(inst.getTargetContext()).login(number,"UiChanged456");
   try{new BusinessApi(inst.getTargetContext()).login(number,"UiAccount123");fail("Old password still accepted");}catch(BusinessApi.Failure expected){assertEquals(401,expected.status);}
  }finally{for(Activity a:activities)if(!a.isDestroyed())inst.runOnMainSync(a::finish);}
 }
 @Test public void forgottenPasswordNativeFlow()throws Exception{
  String number="139"+String.format(Locale.US,"%08d",Math.abs(UUID.randomUUID().getLeastSignificantBits()%100000000));BusinessApi api=new BusinessApi(inst.getTargetContext());
  // Arrange a fresh registered account without changing any existing user password.
  com.google.gson.JsonObject b=new com.google.gson.JsonObject();b.addProperty("phone",number);b.addProperty("purpose","REGISTER");com.google.gson.JsonObject sent=api.call("POST","auth/codes/send",b,false).getAsJsonObject();b.addProperty("code",sent.get("demoCode").getAsString());String proof=api.call("POST","auth/codes/verify",b,false).getAsJsonObject().get("ticket").getAsString();b.remove("purpose");b.remove("code");b.addProperty("ticket",proof);b.addProperty("password","BeforeReset123");api.call("POST","auth/register",b,false);api.login(number,"BeforeReset123");
  // Local cooldown is deliberate: exercise the native error, then wait server cooldown for legitimate reset.
  Activity screen=launch(AccountActivity.class,"RESET");
  try{
   text("11位手机号",number);onView(withText("获取验证码")).perform(scrollTo(),click());waitText(screen,"发送过于频繁");
   long deadline=SystemClock.uptimeMillis()+61000;while(SystemClock.uptimeMillis()<deadline)Thread.sleep(500);
   onView(withText("获取验证码")).perform(scrollTo(),click());String message=waitText(screen,"本地演示验证码：");Matcher matcher=Pattern.compile("[0-9]{6}").matcher(message);assertTrue(matcher.find());text("6位验证码",matcher.group());onView(withText("验证手机号")).perform(scrollTo(),click());waitText(screen,"手机号验证通过");password("AfterReset456","AfterReset456");onView(withText("确认重置密码")).perform(scrollTo(),click());waitDialog("密码已重置，所有设备需重新登录");resultLogin();
   assertFalse(new BusinessApi(inst.getTargetContext()).loggedIn());new BusinessApi(inst.getTargetContext()).login(number,"AfterReset456");
  }finally{for(Activity a:activities)if(!a.isDestroyed())inst.runOnMainSync(a::finish);}
 }
}
