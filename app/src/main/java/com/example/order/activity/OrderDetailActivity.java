package com.example.order.activity;
import android.os.Bundle;
import android.view.View;
import android.view.LayoutInflater;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import com.example.order.R;
import com.example.order.api.BusinessApi;
import com.google.gson.*;
public class OrderDetailActivity extends AppCompatActivity {
 private TextView tracking;private com.example.order.views.DeliveryPositionView positionView;private boolean trackingLoading,trackingActive;private String lastDeliveryState="";private final android.os.Handler trackingTimer=new android.os.Handler(android.os.Looper.getMainLooper());
 private final Runnable trackingTick=new Runnable(){public void run(){if(trackingActive){loadTracking();trackingTimer.postDelayed(this,5000);}}};
 private TextView content,statusHeading;private LinearLayout items,stepBar;private Button cancel,pay,favorite,reorder,confirmReceipt;private boolean demoPayment;private String orderId;private long shopId;private String shopName;
 private static final String[] STEP_LABELS={"已支付","接单","制作","配送","送达"};
 private static int stepIndex(String s){switch(s){case "PAID":return 1;case "ACCEPTED":return 2;case "PREPARING":case "READY":return 3;case "DELIVERING":return 4;case "COMPLETED":return 5;default:return 0;}}
 public static String statusText(String value){switch(value){case "PENDING_PAYMENT":return "待支付";case "CANCELLED":return "已取消";case "CLOSED":return "已关闭";case "RESERVED":return "已预约，等待计划备餐";case "PAID":return "已支付，等待商家接单";case "ACCEPTED":return "商家已接单";case "PREPARING":return "制作中";case "READY":return "已出餐，等待骑手取餐";case "REJECTED":return "商家已拒单";case "DELIVERING":return "配送中";case "COMPLETED":return "已完成";default:return value;}}
 private static String progress(String state){switch(state){case "PAID":return "● 已支付  →  ○ 商家接单  →  ○ 制作  →  ○ 配送  →  ○ 送达";case "ACCEPTED":return "● 已支付  →  ● 商家接单  →  ○ 制作  →  ○ 配送  →  ○ 送达";case "PREPARING":case "READY":return "● 已支付  →  ● 商家接单  →  ● 制作  →  ○ 配送  →  ○ 送达";case "DELIVERING":return "● 已支付  →  ● 商家接单  →  ● 制作  →  ● 配送  →  ○ 送达";case "COMPLETED":return "● 已支付  →  ● 商家接单  →  ● 制作  →  ● 配送  →  ● 送达";default:return "";}}
 @Override public void onCreate(Bundle state){super.onCreate(state);orderId=getIntent().getStringExtra("orderId");setContentView(R.layout.activity_order_detail);
  findViewById(R.id.btn_back).setOnClickListener(v->finish());
  findViewById(R.id.btn_refresh).setOnClickListener(v->load());
  findViewById(R.id.btn_support).setOnClickListener(v->{android.content.Intent i=new android.content.Intent(this,SupportActivity.class);i.putExtra("orderId",orderId);startActivity(i);});
  statusHeading=findViewById(R.id.status_heading);content=findViewById(R.id.content);tracking=findViewById(R.id.tracking);positionView=findViewById(R.id.position_view);items=findViewById(R.id.items);stepBar=findViewById(R.id.step_bar);
  cancel=findViewById(R.id.btn_cancel);pay=findViewById(R.id.btn_pay);favorite=findViewById(R.id.btn_favorite);reorder=findViewById(R.id.btn_reorder);confirmReceipt=findViewById(R.id.btn_confirm_receipt);
  favorite.setOnClickListener(v->toggleFavorite());
  reorder.setOnClickListener(v->{if(shopName!=null&&!shopName.isEmpty()){android.content.Intent i=new android.content.Intent(this,ShopActivity.class);i.putExtra("searchShop",shopName);startActivity(i);}else Toast.makeText(this,"暂不支持再来一单",Toast.LENGTH_SHORT).show();});
  cancel.setVisibility(android.view.View.GONE);cancel.setOnClickListener(v->new androidx.appcompat.app.AlertDialog.Builder(this).setMessage("确认取消？已支付预约订单仅在取消截止前可取消，退款为本地模拟。").setNegativeButton("返回",null).setPositiveButton("确认取消",(d,w)->cancel()).show());
  pay.setVisibility(android.view.View.GONE);
  pay.setOnClickListener(v->new androidx.appcompat.app.AlertDialog.Builder(this).setTitle("本地模拟支付").setMessage("此操作不会真实扣款。确认后商家可以接单、制作和出餐。").setNegativeButton("返回",null).setPositiveButton("确认模拟支付",(d,w)->simulatePay()).show());
  confirmReceipt.setVisibility(android.view.View.GONE);
  confirmReceipt.setOnClickListener(v->new androidx.appcompat.app.AlertDialog.Builder(this).setMessage("确认已收到餐品？确认后订单将完成，售后/退款入口仍可在订单详情进入。").setNegativeButton("返回",null).setPositiveButton("确认收货",(d,w)->confirmReceipt()).show());
  BusinessApi.IO.execute(()->{try{boolean enabled=new BusinessApi(this).get("features").getAsJsonObject().get("demoPayment").getAsBoolean();runOnUiThread(()->{if(isFinishing()||isDestroyed())return;demoPayment=enabled;load();});}catch(Exception ignored){}});
  load();
 }
 private void load(){content.setText("正在查询…");BusinessApi.IO.execute(()->{try{JsonObject order=new BusinessApi(this).get("orders/"+orderId).getAsJsonObject();runOnUiThread(()->{if(isFinishing()||isDestroyed())return;StringBuilder text=new StringBuilder();
  String orderState=order.get("status").getAsString();
  shopId=order.has("shopId")&&!order.get("shopId").isJsonNull()?order.get("shopId").getAsLong():0;
  shopName=order.has("shopName")&&!order.get("shopName").isJsonNull()?order.get("shopName").getAsString():null;
  statusHeading.setText(statusText(orderState));renderSteps(stepBar,stepIndex(orderState));refreshFavorite();
  for(String[] key:new String[][]{{"订单编号","orderNo"},{"店铺","shopName"},{"状态","status"},{"创建时间（北京时间）","createdAt"},{"支付截止（北京时间）","expiresAt"},{"收货人","contactName"},{"收货地址","address"},{"电话","phone"},{"备注","remark"},{"商品小计","subtotal"},{"包装费","packagingFee"},{"配送费","deliveryFee"},{"活动优惠","discount"},{"优惠券抵扣","couponDiscount"},{"订单总价","total"},{"支付时间","paidAt"},{"完成时间","completedAt"}}){if(order.has(key[1])&&!order.get(key[1]).isJsonNull()&&!order.get(key[1]).getAsString().isEmpty()){String value=order.get(key[1]).getAsString();text.append(key[0]).append("：").append(key[1].equals("status")?statusText(value):value).append("\n");}}
  if(order.has("refundStatus")&&!order.get("refundStatus").isJsonNull()&&!order.get("refundStatus").getAsString().isEmpty()){String rs=order.get("refundStatus").getAsString();text.append("退款状态：").append("SIMULATED_REFUNDED".equals(rs)?"模拟退款已退回（演示，未发生真实资金退回）":rs).append("\n");}
  if(order.has("pickupCode")&&!order.get("pickupCode").isJsonNull()&&!order.get("pickupCode").getAsString().isEmpty())text.append("收货码：").append(order.get("pickupCode").getAsString()).append("（送达时出示给骑手核销）\n");
  if(order.has("reservationStart")&&!order.get("reservationStart").getAsString().isEmpty())text.append("\n预约预计送达：").append(order.get("reservationStart").getAsString()).append(" 至 ").append(order.get("reservationEnd").getAsString()).append("\n计划备餐：").append(order.get("reservationPrepAt").getAsString()).append("\n取消截止：").append(order.get("reservationCancelUntil").getAsString()).append("\n");
  if(order.has("paymentMode")&&"SIMULATED".equals(order.get("paymentMode").getAsString()))text.append("\n支付方式：本地模拟支付（未真实扣款）\n");
  if(order.has("rejectReason")&&!order.get("rejectReason").getAsString().isEmpty())text.append("拒单原因：").append(order.get("rejectReason").getAsString()).append("\n退款：仅模拟退款，未发生真实资金退回\n");
  text.append("\n状态记录：\n");for(JsonElement log:order.getAsJsonArray("logs"))text.append(statusText(log.getAsJsonObject().get("status").getAsString())).append(" ").append(log.getAsJsonObject().get("createdAt").getAsString()).append(" · ").append(log.getAsJsonObject().get("reason").getAsString()).append("\n");content.setText(text.toString());items.removeAllViews();
  LayoutInflater inflater=LayoutInflater.from(this);
  for(JsonElement element:order.getAsJsonArray("items")){JsonObject item=element.getAsJsonObject();android.view.View row=inflater.inflate(R.layout.item_order_detail_item,items,false);ImageView image=row.findViewById(R.id.item_image);TextView label=row.findViewById(R.id.item_label);label.setText(item.get("name").getAsString()+"\n"+item.get("selectionText").getAsString()+" ×"+item.get("quantity").getAsInt()+"\n单价￥"+item.get("price").getAsString()+" 合计￥"+item.get("lineTotal").getAsString());items.addView(row);if(!item.get("imageUrl").isJsonNull())com.bumptech.glide.Glide.with(this).load(item.get("imageUrl").getAsString()).centerCrop().into(image);}
  pay.setVisibility(demoPayment&&order.get("status").getAsString().equals("PENDING_PAYMENT")?android.view.View.VISIBLE:android.view.View.GONE);
  cancel.setVisibility((order.get("status").getAsString().equals("PENDING_PAYMENT")||order.get("status").getAsString().equals("RESERVED"))?android.view.View.VISIBLE:android.view.View.GONE);
  confirmReceipt.setVisibility(order.get("status").getAsString().equals("DELIVERING")?android.view.View.VISIBLE:android.view.View.GONE);
 });}catch(Exception e){runOnUiThread(()->{if(!isFinishing()&&!isDestroyed())content.setText("查询失败："+e.getMessage());});}});}
 private void renderSteps(LinearLayout bar,int done){
  bar.removeAllViews();final float density=getResources().getDisplayMetrics().density;
  for(int i=0;i<STEP_LABELS.length;i++){
   LinearLayout node=new LinearLayout(this);node.setOrientation(LinearLayout.VERTICAL);node.setGravity(android.view.Gravity.CENTER);
   TextView dot=new TextView(this);int size=(int)(20*density);dot.setWidth(size);dot.setHeight(size);dot.setGravity(android.view.Gravity.CENTER);dot.setText(String.valueOf(i+1));dot.setTextSize(11);
   boolean reached=i<done;dot.setTextColor(reached?0xFF302918:0xFF857F74);dot.setBackgroundResource(reached?R.drawable.step_dot_on:R.drawable.step_dot_off);
   TextView label=new TextView(this);label.setText(STEP_LABELS[i]);label.setTextSize(11);label.setTextColor(reached?0xFF292722:0xFF857F74);label.setPadding(0,(int)(6*density),0,0);
   node.addView(dot);node.addView(label);
   node.setLayoutParams(new LinearLayout.LayoutParams(0,LinearLayout.LayoutParams.WRAP_CONTENT,1f));
   bar.addView(node);
   if(i<STEP_LABELS.length-1){View line=new View(this);line.setBackgroundColor(i<done-1?0xFFC9A227:0xFFE5E0D6);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,(int)(2*density),1f);lp.topMargin=(int)(10*density);line.setLayoutParams(lp);bar.addView(line);}
  }
 }
 private java.util.Set<String> favSet(){String raw=getSharedPreferences("favorite-shops",MODE_PRIVATE).getString("ids","");java.util.LinkedHashSet<String> s=new java.util.LinkedHashSet<>();if(!raw.isEmpty())for(String x:raw.split(","))if(!x.isEmpty())s.add(x);return s;}
 private void refreshFavorite(){boolean fav=shopId>0&&favSet().contains(String.valueOf(shopId));favorite.setText(fav?"已收藏":"收藏店铺");}
 private void toggleFavorite(){if(shopId<=0){Toast.makeText(this,"暂不支持收藏",Toast.LENGTH_SHORT).show();return;}java.util.Set<String> s=favSet();String key=String.valueOf(shopId);if(s.contains(key)){s.remove(key);Toast.makeText(this,"已取消收藏",Toast.LENGTH_SHORT).show();}else{s.add(key);Toast.makeText(this,"已收藏店铺",Toast.LENGTH_SHORT).show();}StringBuilder sb=new StringBuilder();for(String x:s)sb.append(x).append(",");getSharedPreferences("favorite-shops",MODE_PRIVATE).edit().putString("ids",sb.toString()).apply();refreshFavorite();}
 private void loadTracking(){if(trackingLoading)return;trackingLoading=true;BusinessApi.IO.execute(()->{try{JsonObject data=new BusinessApi(this).get("orders/"+orderId+"/delivery").getAsJsonObject();runOnUiThread(()->{trackingLoading=false;if(isFinishing()||isDestroyed())return;String state=data.get("status").getAsString();StringBuilder t=new StringBuilder("\n配送进度："+RiderActivity.status(state));if(data.has("message"))t.append("\n").append(data.get("message").getAsString());if(data.has("riderName"))t.append("\n骑手：").append(data.get("riderName").getAsString());if(data.has("exception")&&!data.get("exception").getAsString().isEmpty())t.append("\n配送异常待处理：").append(data.get("exception").getAsString());if(data.has("coordinateSource")&&"SIMULATED".equals(data.get("coordinateSource").getAsString()))t.append("\n路线坐标为模拟取送点，非真实地址坐标");if(data.has("position")){JsonObject p=data.getAsJsonObject("position");t.append("\n位置：").append(p.get("latitude").getAsString()).append(", ").append(p.get("longitude").getAsString()).append("\n更新时间：").append(p.get("observed_at").getAsString()).append("\n来源：").append(p.get("source").getAsString());if(data.get("stale").getAsBoolean())t.append("\n位置超过60秒未更新，请勿视为实时位置");}tracking.setText(t);positionView.setData(data);positionView.setVisibility(data.has("position")?android.view.View.VISIBLE:android.view.View.GONE);if(!state.equals(lastDeliveryState)){lastDeliveryState=state;load();}});}catch(Exception e){runOnUiThread(()->{trackingLoading=false;if(!isFinishing()&&!isDestroyed())tracking.setText("配送查询失败："+e.getMessage());});}});}
 @Override protected void onResume(){super.onResume();trackingActive=true;trackingTimer.removeCallbacks(trackingTick);trackingTimer.post(trackingTick);}
 @Override protected void onPause(){trackingActive=false;trackingTimer.removeCallbacks(trackingTick);super.onPause();}
 private void simulatePay(){pay.setEnabled(false);BusinessApi.IO.execute(()->{try{new BusinessApi(this).post("orders/"+orderId+"/simulate-pay",new JsonObject());runOnUiThread(()->{if(isFinishing()||isDestroyed())return;pay.setEnabled(true);load();});}catch(Exception e){runOnUiThread(()->{if(isFinishing()||isDestroyed())return;pay.setEnabled(true);Toast.makeText(this,e.getMessage(),Toast.LENGTH_LONG).show();load();});}});}
 private void cancel(){cancel.setEnabled(false);BusinessApi.IO.execute(()->{try{new BusinessApi(this).post("orders/"+orderId+"/cancel",new JsonObject());runOnUiThread(()->{cancel.setEnabled(true);load();});}catch(Exception e){runOnUiThread(()->{if(isFinishing()||isDestroyed())return;cancel.setEnabled(true);Toast.makeText(this,e.getMessage(),Toast.LENGTH_LONG).show();});}});}
 private void confirmReceipt(){confirmReceipt.setEnabled(false);BusinessApi.IO.execute(()->{try{new BusinessApi(this).post("orders/"+orderId+"/confirm-receipt",new JsonObject());runOnUiThread(()->{confirmReceipt.setEnabled(true);load();});}catch(Exception e){runOnUiThread(()->{if(isFinishing()||isDestroyed())return;confirmReceipt.setEnabled(true);Toast.makeText(this,e.getMessage(),Toast.LENGTH_LONG).show();});}});}
}
