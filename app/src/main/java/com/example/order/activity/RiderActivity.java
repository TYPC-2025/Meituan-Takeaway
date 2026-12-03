package com.example.order.activity;
import android.Manifest;
import android.os.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.widget.*;
import android.view.View;
import android.view.LayoutInflater;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import com.example.order.R;
import com.example.order.api.RiderApi;
import com.example.order.service.RiderLocationService;
import com.google.gson.*;
public class RiderActivity extends AppCompatActivity {
 private LinearLayout list;private TextView message,location;private boolean active,loading,history,online,busy;private final Handler timer=new Handler(Looper.getMainLooper());
 private final Runnable tick=new Runnable(){public void run(){if(active){reload();timer.postDelayed(this,5000);}}};
 public static String status(String s){switch(s){case "WAITING":return "等待商家接单安排配送";case "UNASSIGNED":return "待分配";case "OFFERED":return "待确认";case "TO_SHOP":return "前往商家";case "AT_SHOP":return "已到店，等待取餐";case "PICKED_UP":return "已取餐，配送中";case "COMPLETED":return "已送达";default:return s;}}
 @Override public void onCreate(Bundle state){super.onCreate(state);setContentView(R.layout.activity_rider);if(new RiderApi(this).loggedIn())workspace();else login();}
 private Button button(String text,Runnable action){Button b=new Button(this);b.setText(text);b.setAllCaps(false);b.setOnClickListener(v->action.run());return b;}
 private void login(){findViewById(R.id.workspace_panel).setVisibility(View.GONE);findViewById(R.id.login_panel).setVisibility(View.VISIBLE);
  EditText account=findViewById(R.id.et_rider_account),password=findViewById(R.id.et_rider_password);
  findViewById(R.id.btn_rider_login).setOnClickListener(v->{if(busy)return;busy=true;RiderApi.IO.execute(()->{try{new RiderApi(this).login(account.getText().toString().trim(),password.getText().toString());runOnUiThread(()->{busy=false;workspace();});}catch(Exception e){runOnUiThread(()->{busy=false;toast(e.getMessage());});}});});
  findViewById(R.id.btn_rider_back).setOnClickListener(v->finish());
 }
 private void workspace(){findViewById(R.id.login_panel).setVisibility(View.GONE);findViewById(R.id.workspace_panel).setVisibility(View.VISIBLE);
  message=findViewById(R.id.rider_message);location=findViewById(R.id.rider_location);list=findViewById(R.id.rider_task_list);
  findViewById(R.id.btn_toggle_online).setOnClickListener(v->{JsonObject body=new JsonObject();body.addProperty("online",!online);perform("rider/availability",body,()->{if(online)stopService(new Intent(this,RiderLocationService.class));reload();});});
  findViewById(R.id.btn_start_location).setOnClickListener(v->requestLocation());
  findViewById(R.id.btn_stop_location).setOnClickListener(v->stopService(new Intent(this,RiderLocationService.class)));
  findViewById(R.id.btn_toggle_history).setOnClickListener(v->{history=!history;reload();});
  findViewById(R.id.btn_reload).setOnClickListener(v->reload());
  findViewById(R.id.btn_logout).setOnClickListener(v->{if(busy)return;busy=true;stopService(new Intent(this,RiderLocationService.class));RiderApi.IO.execute(()->{try{new RiderApi(this).logout();}catch(Exception ignored){}runOnUiThread(()->{busy=false;timer.removeCallbacks(tick);login();});});});
  reload();timer.removeCallbacks(tick);if(active)timer.postDelayed(tick,5000);
 }
 private void requestLocation(){if(!online){toast("请先上线");return;}new androidx.appcompat.app.AlertDialog.Builder(this).setTitle("共享骑手位置").setMessage("开启后使用前台通知持续定位；上线期间位置供调度使用，接单后供当前订单用户查看，完成后停止向该用户公开。可随时停止定位。").setNegativeButton("返回",null).setPositiveButton("开启定位",(d,w)->{if(ContextCompat.checkSelfPermission(this,Manifest.permission.ACCESS_FINE_LOCATION)!=PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION},81);}else startLocation();}).show();}
 private void startLocation(){ContextCompat.startForegroundService(this,new Intent(this,RiderLocationService.class));}
 @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] results){super.onRequestPermissionsResult(code,permissions,results);if(code==81){if(ContextCompat.checkSelfPermission(this,Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED||ContextCompat.checkSelfPermission(this,Manifest.permission.ACCESS_COARSE_LOCATION)==PackageManager.PERMISSION_GRANTED)startLocation();else toast("未授予定位权限，可继续操作配送任务，但无法上报位置");}}
 private void toast(String text){Toast.makeText(this,text,Toast.LENGTH_LONG).show();}
 private void perform(String path,JsonObject body,Runnable done){if(busy)return;busy=true;RiderApi.IO.execute(()->{try{new RiderApi(this).post(path,body);runOnUiThread(()->{busy=false;if(!isFinishing())done.run();});}catch(Exception e){runOnUiThread(()->{busy=false;toast(e.getMessage());reload();});}});}
 private void action(String id,String action){
  if(action.equals("complete")){
   EditText input=new EditText(this);input.setHint("请输入用户出示的6位收货码");input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
   new androidx.appcompat.app.AlertDialog.Builder(this).setTitle("确认送达 #"+id).setMessage("请核对收货码后再确认送达；收货码由用户订单详情展示。").setView(input).setNegativeButton("返回",null).setPositiveButton("确认已送达",(d,w)->{JsonObject body=new JsonObject();body.addProperty("code",input.getText().toString().trim());perform("rider/tasks/"+id+"/complete",body,this::reload);}).show();return;
  }
  Runnable submit=()->perform("rider/tasks/"+id+"/"+action,new JsonObject(),this::reload);submit.run();
 }
 private void reason(String id,String action){EditText input=new EditText(this);input.setHint("填写200字以内原因");new androidx.appcompat.app.AlertDialog.Builder(this).setTitle(action.equals("decline")?"拒绝任务":"上报配送异常").setView(input).setNegativeButton("返回",null).setPositiveButton("提交",(d,w)->{JsonObject b=new JsonObject();b.addProperty("reason",input.getText().toString());perform("rider/tasks/"+id+"/"+action,b,this::reload);}).show();}
 private void reload(){if(list==null||loading||!new RiderApi(this).loggedIn())return;loading=true;boolean selectedHistory=history;RiderApi.IO.execute(()->{try{RiderApi api=new RiderApi(this);JsonObject me=api.get("rider/me").getAsJsonObject();JsonArray tasks=api.get("rider/tasks?history="+selectedHistory).getAsJsonArray();runOnUiThread(()->{loading=false;if(isFinishing()||isDestroyed()||list==null)return;online=me.get("online").getAsBoolean();message.setText(me.get("name").getAsString()+" · "+(online?"在线":"离线")+" · "+(selectedHistory?"已完成记录":"当前任务"));location.setText(getSharedPreferences("rider-location",MODE_PRIVATE).getString("status","定位未开启"));list.removeAllViews();if(tasks.size()==0){TextView empty=new TextView(this);empty.setText("暂无任务，请上线等待调度派单");empty.setPadding(16,24,16,16);list.addView(empty);}
  LayoutInflater inflater=LayoutInflater.from(this);
  for(JsonElement element:tasks){JsonObject t=element.getAsJsonObject(),o=t.getAsJsonObject("order");String id=t.get("id").getAsString(),state=t.get("status").getAsString();
   StringBuilder content=new StringBuilder("任务 #"+id+" · "+status(state)+"\n"+o.get("shop_name").getAsString()+"\n取餐："+t.get("pickup_address").getAsString()+"\n送达："+t.get("destination_address").getAsString()+"\n联系人："+o.get("contact_name").getAsString()+" "+o.get("phone").getAsString()+"\n备注："+o.get("remark").getAsString());
   for(JsonElement item:t.getAsJsonArray("items")){JsonObject f=item.getAsJsonObject();content.append("\n").append(f.get("product_name").getAsString()).append(" · ").append(f.get("selection_text").getAsString()).append(" ×").append(f.get("quantity").getAsInt());}
   if(!t.get("exception_reason").getAsString().isEmpty())content.append("\n异常暂停：").append(t.get("exception_reason").getAsString());
   View card=inflater.inflate(R.layout.item_rider_task,list,false);
   ((TextView)card.findViewById(R.id.task_content)).setText(content.toString());
   LinearLayout actions=card.findViewById(R.id.task_actions);
   if(state.equals("OFFERED")){actions.addView(button("确认接单 #"+id,()->action(id,"accept")));actions.addView(button("拒绝任务 #"+id,()->reason(id,"decline")));}
   if(state.equals("TO_SHOP"))actions.addView(button("我已到店 #"+id,()->action(id,"arrive")));
   if(state.equals("AT_SHOP"))actions.addView(button("确认取餐 #"+id,()->action(id,"pickup")));
   if(state.equals("PICKED_UP"))actions.addView(button("确认送达 #"+id,()->action(id,"complete")));
   if(!state.equals("COMPLETED"))actions.addView(button("上报异常 #"+id,()->reason(id,"exception")));
   list.addView(card);
  }});}catch(Exception e){runOnUiThread(()->{loading=false;if(message!=null)message.setText("加载失败："+e.getMessage());});}});}
 @Override protected void onResume(){super.onResume();active=true;if(list!=null){reload();timer.removeCallbacks(tick);timer.postDelayed(tick,5000);}}
 @Override protected void onPause(){active=false;timer.removeCallbacks(tick);super.onPause();}
}
