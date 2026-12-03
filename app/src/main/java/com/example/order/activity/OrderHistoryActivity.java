package com.example.order.activity;
import android.os.Bundle;
import android.content.Intent;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import com.example.order.R;
import com.example.order.api.BusinessApi;
import com.bumptech.glide.Glide;
import com.google.gson.*;
public class OrderHistoryActivity extends AppCompatActivity {
 private LinearLayout list;private TextView status;private Button more;private int page;private String filter="ALL";private boolean loading;private int generation;
 @Override protected void onCreate(Bundle state){super.onCreate(state);
  setContentView(R.layout.activity_order_history);
  TextView back=findViewById(R.id.tv_back);back.setOnClickListener(v->finish());
  ((TextView)findViewById(R.id.tv_title)).setText("我的订单");
  Spinner tabs=findViewById(R.id.filter_tabs);
  tabs.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"全部","待支付","进行中","已完成 / 已取消"}));
  status=findViewById(R.id.order_status);
  findViewById(R.id.refresh_orders).setOnClickListener(v->load(true));
  list=findViewById(R.id.order_list);
  more=findViewById(R.id.more_page);more.setOnClickListener(v->load(false));
  tabs.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onItemSelected(AdapterView<?> p,android.view.View v,int position,long id){filter=new String[]{"ALL","PENDING_PAYMENT","ACTIVE","FINISHED"}[position];load(true);}public void onNothingSelected(AdapterView<?> p){}});
 }
 @Override protected void onResume(){super.onResume();if(list!=null)load(true);}
 private void load(boolean reset){
  if(loading&&!reset)return;int request=++generation;loading=true;if(reset){page=0;list.removeAllViews();}int requestedPage=page;String requestedFilter=filter;
  status.setText("正在查询本人订单…");more.setEnabled(false);
  BusinessApi.IO.execute(()->{try{
   BusinessApi api=new BusinessApi(this);String pending=getSharedPreferences("pending-order-"+api.user(),MODE_PRIVATE).getString("body",null);
   if(pending!=null){try{String id=new JsonParser().parse(pending).getAsJsonObject().get("requestId").getAsString();api.get("orders/by-request/"+id);getSharedPreferences("pending-order-"+api.user(),MODE_PRIVATE).edit().clear().commit();}catch(Exception ignored){}}
   JsonObject result=api.get("orders?status="+requestedFilter+"&page="+requestedPage+"&size=20").getAsJsonObject();
   runOnUiThread(()->{if(isFinishing()||isDestroyed()||request!=generation)return;loading=false;page=requestedPage+1;
    status.setText("共 "+result.get("total").getAsString()+" 笔订单");
    LayoutInflater inflater=LayoutInflater.from(this);
    for(JsonElement element:result.getAsJsonArray("items")){JsonObject order=element.getAsJsonObject();
     View card=inflater.inflate(R.layout.item_order_history,list,false);
     TextView heading=card.findViewById(R.id.order_heading);
     TextView summary=card.findViewById(R.id.order_summary);
     TextView detail=card.findViewById(R.id.order_detail);
     ImageView thumb=card.findViewById(R.id.order_thumb);
     Button row=card.findViewById(R.id.order_detail_btn);
     heading.setText(order.get("shopName").getAsString()+"    "+OrderDetailActivity.statusText(order.get("status").getAsString()));
     int totalQty=0;String firstImage=null;StringBuilder names=new StringBuilder();
     if(order.has("items")&&order.get("items").isJsonArray()){
      for(JsonElement it:order.getAsJsonArray("items").getAsJsonArray()){JsonObject line=it.getAsJsonObject();totalQty+=line.get("quantity").getAsInt();if(firstImage==null&&line.has("imageUrl")&&!line.get("imageUrl").isJsonNull())firstImage=line.get("imageUrl").getAsString();if(names.length()>0)names.append("、");names.append(line.get("name").getAsString());}
     }
     summary.setText(totalQty>0?totalQty+" 件商品 · "+names:"");
     detail.setText((order.has("createdAt")&&!order.get("createdAt").isJsonNull()?order.get("createdAt").getAsString()+"\n":"")+"订单号 "+order.get("orderNo").getAsString()+"\n订单金额 ￥"+order.get("total").getAsString());
     if(firstImage!=null)com.bumptech.glide.Glide.with(this).load(firstImage).placeholder(R.drawable.image_placeholder).error(R.drawable.image_error).centerCrop().into(thumb);
     row.setOnClickListener(v->{Intent i=new Intent(this,OrderDetailActivity.class);i.putExtra("orderId",order.get("orderId").getAsString());startActivity(i);});
     list.addView(card);}
    more.setEnabled((long)page*20<result.get("total").getAsLong());
   });
  }catch(Exception e){runOnUiThread(()->{if(isFinishing()||isDestroyed()||request!=generation)return;loading=false;status.setText("查询失败："+e.getMessage());more.setEnabled(true);});}});
 }
}
