package com.example.order.activity;

import android.app.Dialog;
import android.os.Bundle;
import android.view.View;
import android.view.WindowManager;
import android.widget.ListView;
import android.widget.RelativeLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.example.order.R;
import com.example.order.adapter.OrderAdapter;
import com.example.order.bean.FoodBean;

import java.math.BigDecimal;
import java.util.List;



public class OrderActivity extends AppCompatActivity {
    private android.widget.EditText addressEdit, phoneEdit;
    private final java.util.List<String> slotStarts=new java.util.ArrayList<>();private android.widget.Spinner slots;
    private final java.util.List<com.google.gson.JsonObject> allSlots=new java.util.ArrayList<>();
    private com.example.order.bean.OrderInfo orderInfo;
    private Dialog paymentDialog;
    private ListView lv_order;
    private OrderAdapter adapter;
    private List<FoodBean> carFoodList;
    private TextView tv_title, tv_back,tv_distribution_cost,tv_total_cost,
            tv_cost,tv_payment;
    private RelativeLayout rl_title_bar;
    private BigDecimal money,distributionCost;
    private Long selectedCouponId;private String selectedCouponTitle="未使用";
    private final java.util.List<com.google.gson.JsonObject> couponCache=new java.util.ArrayList<>();
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_order);
        // 设置隐藏状态栏
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN,WindowManager.LayoutParams.FLAG_FULLSCREEN);
        //获取购物车中的数据
        carFoodList= (List<FoodBean>) getIntent().getSerializableExtra("carFoodList");
        //获取购物车中菜的总价格
        money=new BigDecimal(getIntent().getStringExtra("totalMoney"));
        //获取店铺的配送费
        distributionCost=new BigDecimal(getIntent().getStringExtra(
                "distributionCost"));
        orderInfo = new com.example.order.bean.OrderInfo(getIntent().getIntExtra("shopId", 0),
                "", "", carFoodList, distributionCost);
        carFoodList = orderInfo.getItems();
        money = orderInfo.getSubtotal();
        initView();
        setData();
        loadReservationSlots();
        findViewById(R.id.choose_delivery_time).setOnClickListener(v->showDeliveryTimes());
        findViewById(R.id.refresh_reservation_slots).setOnClickListener(v->loadReservationSlots());
        findViewById(R.id.choose_address).setOnClickListener(v->startActivityForResult(new android.content.Intent(this,AddressActivity.class),100));
        if(new com.example.order.api.BusinessApi(this).loggedIn())com.example.order.api.BusinessApi.IO.execute(()->{
            try{java.util.List<com.example.order.data.AddressBean> rows=new com.example.order.api.RemoteAddresses(this).addresses();long preferred=getSharedPreferences("home-address",MODE_PRIVATE).getLong("user-"+new com.example.order.api.BusinessApi(this).user(),0);com.example.order.data.AddressBean selected=null;for(com.example.order.data.AddressBean row:rows)if(row.id==preferred){selected=row;break;}final com.example.order.data.AddressBean initial=selected!=null?selected:(rows.isEmpty()?null:rows.get(0));
            runOnUiThread(()->{if(!isFinishing()&&!isDestroyed()&&addressEdit.getText().length()==0&&initial!=null)applyAddress(initial);});}catch(Exception ignored){}
        });
    }
    /**
     * 初始化界面控件
     */
    private void loadReservationSlots(){
        slots=findViewById(R.id.reservation_slots);slotStarts.clear();slotStarts.add("");java.util.ArrayList<String> labels=new java.util.ArrayList<>();labels.add("立即送达");
        slots.setAdapter(new android.widget.ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,labels));
        com.example.order.api.BusinessApi.IO.execute(()->{try{
            com.google.gson.JsonObject data=api().get("shops/"+orderInfo.getShopId()+"/reservation-slots").getAsJsonObject();
            java.util.ArrayList<String> values=new java.util.ArrayList<>(),titles=new java.util.ArrayList<>();java.util.ArrayList<com.google.gson.JsonObject> fetched=new java.util.ArrayList<>();values.add("");titles.add("立即送达");
            for(com.google.gson.JsonElement element:data.getAsJsonArray("slots")){com.google.gson.JsonObject slot=element.getAsJsonObject();fetched.add(slot);if(slot.get("remaining").getAsInt()>0){values.add(slot.get("start").getAsString());titles.add("预约预计送达 "+slot.get("label").getAsString()+"（剩余"+slot.get("remaining").getAsInt()+"）");}}
            runOnUiThread(()->{if(isFinishing()||isDestroyed())return;allSlots.clear();allSlots.addAll(fetched);slotStarts.clear();slotStarts.addAll(values);slots.setAdapter(new android.widget.ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,titles));((TextView)findViewById(R.id.choose_delivery_time)).setText("立即送达 · 选择配送时间");((TextView)findViewById(R.id.reservation_status)).setText(data.get("enabled").getAsBoolean()?"选择配送方式（时间为北京时间预计送达）":"该店暂不支持预约配送");});
        }catch(Exception e){runOnUiThread(()->{if(!isFinishing()&&!isDestroyed())((TextView)findViewById(R.id.reservation_status)).setText("预约时段查询失败："+e.getMessage());});}});
    }
    private void openCouponPicker(){
        if(!api().loggedIn()){startActivity(new android.content.Intent(this,LoginActivity.class));return;}
        com.example.order.api.BusinessApi.IO.execute(()->{try{
            com.google.gson.JsonArray arr=api().get("coupons").getAsJsonArray();
            couponCache.clear();for(com.google.gson.JsonElement e:arr)couponCache.add(e.getAsJsonObject());
            runOnUiThread(()->{if(isFinishing()||isDestroyed())return;showCouponDialog();});
        }catch(Exception e){runOnUiThread(()->{if(!isFinishing()&&!isDestroyed())Toast.makeText(this,"优惠券加载失败："+e.getMessage(),Toast.LENGTH_LONG).show();});}});
    }
    private void showCouponDialog(){
        android.widget.LinearLayout body=new android.widget.LinearLayout(this);body.setOrientation(1);body.setPadding(24,8,24,12);
        android.widget.ScrollView scroll=new android.widget.ScrollView(this);android.widget.LinearLayout list=new android.widget.LinearLayout(this);list.setOrientation(1);scroll.addView(list);
        body.addView(scroll,new android.widget.LinearLayout.LayoutParams(-1,(int)(getResources().getDisplayMetrics().heightPixels*.55f)));
        androidx.appcompat.app.AlertDialog dialog=new androidx.appcompat.app.AlertDialog.Builder(this).setTitle("选择优惠券").setView(body).setNegativeButton("关闭",null).create();
        android.widget.Button none=new android.widget.Button(this);none.setText("不使用优惠券");none.setOnClickListener(v->{selectedCouponId=null;selectedCouponTitle="未使用";refreshCouponLabel();clearDisplayedQuote();dialog.dismiss();});list.addView(none);
        for(com.google.gson.JsonObject c:couponCache){
            boolean unused="UNUSED".equals(c.get("status").getAsString());
            android.widget.Button b=new android.widget.Button(this);
            b.setText(c.get("title").getAsString()+" 满"+c.get("threshold").getAsString()+"减"+c.get("amount").getAsString()+(unused?"":"（已使用）"));
            b.setEnabled(unused);
            b.setOnClickListener(v->{selectedCouponId=c.get("id").getAsLong();selectedCouponTitle=c.get("title").getAsString();refreshCouponLabel();clearDisplayedQuote();dialog.dismiss();});
            list.addView(b);
        }
        dialog.show();if(dialog.getWindow()!=null){dialog.getWindow().setGravity(android.view.Gravity.BOTTOM);dialog.getWindow().setLayout(-1,-2);}
    }
    private void refreshCouponLabel(){((TextView)findViewById(R.id.tv_coupon)).setText("优惠券："+selectedCouponTitle+(selectedCouponId==null?"":"（已选）"));}
    private void showDeliveryTimes(){
        android.widget.LinearLayout body=new android.widget.LinearLayout(this);body.setOrientation(1);body.setPadding(24,8,24,12);
        TextView hint=new TextView(this);hint.setText("北京时间 · 预约时间为预计送达时间；约满即止，下单后占用库存，取消截止前可释放库存");body.addView(hint);
        android.widget.ScrollView scroll=new android.widget.ScrollView(this);android.widget.LinearLayout list=new android.widget.LinearLayout(this);list.setOrientation(1);scroll.addView(list);
        body.addView(scroll,new android.widget.LinearLayout.LayoutParams(-1,(int)(getResources().getDisplayMetrics().heightPixels*.55f)));
        androidx.appcompat.app.AlertDialog dialog=new androidx.appcompat.app.AlertDialog.Builder(this).setTitle("选择配送时间").setView(body).setNegativeButton("关闭",null).create();
        android.widget.Button now=new android.widget.Button(this);now.setText("立即送达");now.setOnClickListener(v->{if(slots.getSelectedItemPosition()!=0)clearDisplayedQuote();slots.setSelection(0);((TextView)findViewById(R.id.choose_delivery_time)).setText("立即送达 · 选择配送时间");dialog.dismiss();});list.addView(now);
        String lastDate="";
        for(com.google.gson.JsonObject slot:allSlots){String start=slot.get("start").getAsString(),date=start.length()>=10?start.substring(0,10):start;if(!date.equals(lastDate)){TextView heading=new TextView(this);heading.setText(date);heading.setPadding(8,20,8,8);heading.setTextSize(16);heading.setTypeface(null,android.graphics.Typeface.BOLD);list.addView(heading);lastDate=date;}int remaining=slot.get("remaining").getAsInt();android.widget.Button button=new android.widget.Button(this);button.setText(slot.get("label").getAsString()+(remaining>0?" · 剩余"+remaining:" · 已满"));button.setEnabled(remaining>0);button.setOnClickListener(v->{int index=slotStarts.indexOf(start);if(index>0){if(slots.getSelectedItemPosition()!=index)clearDisplayedQuote();slots.setSelection(index);((TextView)findViewById(R.id.choose_delivery_time)).setText(String.valueOf(slots.getAdapter().getItem(index)));dialog.dismiss();}});list.addView(button);}
        dialog.show();if(dialog.getWindow()!=null){dialog.getWindow().setGravity(android.view.Gravity.BOTTOM);dialog.getWindow().setLayout(-1,-2);}
    }
    private void clearDisplayedQuote(){lastQuote=null;stopCountdown();((TextView)findViewById(R.id.checkout_breakdown)).setText("配送时间已更改，请重新获取服务端报价");tv_payment.setText("获取报价并结算");tv_cost.setText("￥"+com.example.order.utils.Money.format(money));tv_distribution_cost.setText("￥"+com.example.order.utils.Money.format(distributionCost));tv_total_cost.setText("￥"+com.example.order.utils.Money.format(money.add(distributionCost)));}
    private void initRemarkTags(){
        com.example.order.views.FlowLayout box=findViewById(R.id.remark_tags);
        final float density=getResources().getDisplayMetrics().density;
        for(String preset:REMARK_PRESETS){
            TextView tag=new TextView(this);tag.setText(preset);tag.setTextSize(12);
            tag.setPadding((int)(12*density),(int)(7*density),(int)(12*density),(int)(7*density));
            tag.setBackgroundResource(R.drawable.ui_soft);tag.setTextColor(0xFF514C43);
            android.widget.LinearLayout.LayoutParams lp=new android.widget.LinearLayout.LayoutParams(android.widget.LinearLayout.LayoutParams.WRAP_CONTENT,android.widget.LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.rightMargin=(int)(8*density);lp.bottomMargin=(int)(6*density);tag.setLayoutParams(lp);
            tag.setOnClickListener(v->{
                android.widget.EditText remark=findViewById(R.id.et_remark);String current=remark.getText().toString().trim();
                if(current.contains(preset))return;
                String next=current.isEmpty()?preset:current+"，"+preset;
                remark.setText(next);remark.setSelection(next.length());
            });
            box.addView(tag);
        }
    }
    private void startCountdown(String expiresAt){
        stopCountdown();quoteExpireAt=parseExpiry(expiresAt);
        if(quoteExpireAt<=0)return;
        TextView tv=findViewById(R.id.quote_countdown);tv.setVisibility(View.VISIBLE);
        countdownTask=new Runnable(){public void run(){
            long left=quoteExpireAt-System.currentTimeMillis();
            if(left<=0){tv.setText("报价已过期，请重新预览");lastQuote=null;tv_payment.setText("获取报价并结算");return;}
            long sec=left/1000;tv.setText("报价剩余有效 "+(sec/60)+" 分 "+(sec%60)+" 秒");
            countdownHandler.postDelayed(this,1000);
        }};
        countdownHandler.post(countdownTask);
    }
    private void stopCountdown(){if(countdownTask!=null)countdownHandler.removeCallbacks(countdownTask);countdownTask=null;TextView tv=findViewById(R.id.quote_countdown);if(tv!=null)tv.setVisibility(View.GONE);}
    private long parseExpiry(String iso){
        if(iso==null||iso.isEmpty())return 0;
        String[] patterns={"yyyy-MM-dd'T'HH:mm:ss.SSSX","yyyy-MM-dd'T'HH:mm:ssX","yyyy-MM-dd'T'HH:mm:ss"};
        for(String p:patterns){try{java.text.SimpleDateFormat f=new java.text.SimpleDateFormat(p,java.util.Locale.ROOT);f.setTimeZone(java.util.TimeZone.getTimeZone("UTC"));return f.parse(iso).getTime();}catch(Exception ignored){}}
        return 0;
    }
    private void initView(){
        addressEdit = findViewById(R.id.et_address);
        phoneEdit = findViewById(R.id.et_phone);
        tv_title = (TextView) findViewById(R.id.tv_title);
        tv_title.setText("订单");
        rl_title_bar = (RelativeLayout) findViewById(R.id.title_bar);
        rl_title_bar.setBackgroundColor(getResources().getColor(R.color.yellow2_color));
        tv_back = (TextView) findViewById(R.id.tv_back);
        lv_order= (ListView) findViewById(R.id.lv_order);
        tv_distribution_cost = (TextView) findViewById(R.id.tv_distribution_cost);
        tv_total_cost = (TextView) findViewById(R.id.tv_total_cost);
        tv_cost = (TextView) findViewById(R.id.tv_cost);
        tv_payment = (TextView) findViewById(R.id.tv_payment);
        tv_payment.setText("获取报价并结算");
        // 返回键的点击事件
        tv_back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        initRemarkTags();
        findViewById(R.id.tv_coupon).setOnClickListener(v->openCouponPicker());
        tv_payment.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) { //“去支付”按钮的点击事件
                String address = addressEdit.getText().toString().trim();
                String phone = phoneEdit.getText().toString().trim();
                addressEdit.setError(null);
                phoneEdit.setError(null);
                if (address.isEmpty()) {
                    addressEdit.setError("请填写收货地址");
                    addressEdit.requestFocus();
                    return;
                }
                if (!phone.matches("^1[3-9]\\d{9}$")) {
                    phoneEdit.setError("请输入正确的11位手机号");
                    phoneEdit.requestFocus();
                    return;
                }
                orderInfo = new com.example.order.bean.OrderInfo(orderInfo.getShopId(), address, phone,
                        carFoodList, distributionCost, contactName);
                android.view.inputmethod.InputMethodManager keyboard = (android.view.inputmethod.InputMethodManager)
                        getSystemService(INPUT_METHOD_SERVICE);
                keyboard.hideSoftInputFromWindow(phoneEdit.getWindowToken(), 0);
                submitOrder();
            }
        });
    }
    private String contactName="";
    private void applyAddress(com.example.order.data.AddressBean address){
        selectedAddress=address;contactName=address.contactName;addressEdit.setText(address.fullAddress());phoneEdit.setText(address.phone);
        ((TextView)findViewById(R.id.selected_contact)).setText("收货人："+contactName+" ["+address.label+"]");
    }
    @Override protected void onActivityResult(int request,int result,android.content.Intent data){
        super.onActivityResult(request,result,data);
        if(request==100&&result==RESULT_OK&&data!=null){com.example.order.data.AddressBean a=(com.example.order.data.AddressBean)data.getSerializableExtra("address");if(a!=null)applyAddress(a);}
    }
    private com.example.order.data.AddressBean selectedAddress;
    private com.example.order.api.BusinessApi api(){return new com.example.order.api.BusinessApi(this);}
    private android.content.SharedPreferences pending(){return getSharedPreferences("pending-order-"+api().user(),MODE_PRIVATE);}
    private void openCreated(com.google.gson.JsonObject result){
        pending().edit().clear().commit();
        runOnUiThread(()->{if(isFinishing()||isDestroyed())return;
            android.content.Intent intent=new android.content.Intent(this,OrderDetailActivity.class);
            intent.putExtra("orderId",result.get("orderId").getAsString());startActivity(intent);finish();
        });
    }
    private com.example.order.bean.CheckoutQuote lastQuote;
    private final android.os.Handler countdownHandler=new android.os.Handler(android.os.Looper.getMainLooper());
    private Runnable countdownTask;private long quoteExpireAt;
    private static final String[] REMARK_PRESETS={"少辣","不要香菜","少饭","不要餐具","多放餐具","不要葱蒜"};
    private void submitOrder(){
        if(!api().loggedIn()){startActivity(new android.content.Intent(this,LoginActivity.class));return;}
        tv_payment.setEnabled(false);tv_payment.setText("正在获取服务端报价…");
        final String address=addressEdit.getText().toString().trim(),phone=phoneEdit.getText().toString().trim();
        final com.example.order.data.AddressBean chosen=selectedAddress;
        final int slotIndex=slots.getSelectedItemPosition();final String chosenSlot=slotIndex>=0&&slotIndex<slotStarts.size()?slotStarts.get(slotIndex):"";final String slotLabel=slots.getSelectedItem()==null?"":slots.getSelectedItem().toString();
        final String remark=((android.widget.EditText)findViewById(R.id.et_remark)).getText().toString().trim();
        com.example.order.api.BusinessApi.IO.execute(()->{
            try{
                String saved=pending().getString("body",null);
                if(saved!=null){sendConfirmed(new com.google.gson.JsonParser().parse(saved).getAsJsonObject());return;}
                com.example.order.data.AddressBean target=chosen;
                if(target==null||!target.fullAddress().equals(address)||!target.phone.equals(phone)){
                    target=new com.example.order.data.AddressBean();target.contactName=contactName.isEmpty()?"收货人":contactName;
                    target.phone=phone;target.region="手动填写";target.detail=address;target.label="订单";
                    new com.example.order.api.RemoteAddresses(this).saveAddress(target);
                }
                com.google.gson.JsonObject body=new com.google.gson.JsonObject();body.addProperty("shopId",orderInfo.getShopId());body.addProperty("addressId",target.id);
                com.google.gson.JsonArray items=new com.google.gson.JsonArray();
                for(com.example.order.bean.FoodBean food:carFoodList){
                    com.google.gson.JsonObject item=new com.google.gson.JsonObject();item.addProperty("productId",food.getFoodId());item.addProperty("quantity",food.getCount());
                    if(food.skuId>0){item.addProperty("skuId",food.skuId);item.add("optionIds",new com.google.gson.Gson().toJsonTree(food.optionIds));}items.add(item);
                }
                body.add("items",items);if(!chosenSlot.isEmpty())body.addProperty("reservationStart",chosenSlot);
                if(selectedCouponId!=null)body.addProperty("couponId",selectedCouponId);
                lastQuote=new com.google.gson.Gson().fromJson(api().post("checkout/preview",body),com.example.order.bean.CheckoutQuote.class);
                body.addProperty("quoteId",lastQuote.quoteId);body.addProperty("remark",remark);body.addProperty("requestId",java.util.UUID.randomUUID().toString());
                runOnUiThread(()->{
                    if(isFinishing()||isDestroyed())return;
                    ((TextView)findViewById(R.id.checkout_breakdown)).setText(lastQuote.summary());
                    startCountdown(lastQuote.expiresAt);
                    tv_cost.setText("￥"+lastQuote.subtotal);tv_distribution_cost.setText("￥"+lastQuote.deliveryFee);tv_total_cost.setText("￥"+lastQuote.total);
                    if(lastQuote.couponId!=null)selectedCouponId=lastQuote.couponId;refreshCouponLabel();
                    tv_payment.setEnabled(true);tv_payment.setText("重新预览报价");
                    androidx.appcompat.app.AlertDialog dialog=new androidx.appcompat.app.AlertDialog.Builder(this).setTitle(lastQuote.allowed?"确认服务端结算金额":"暂时无法下单").setMessage((chosenSlot.isEmpty()?"立即送达\n":(slotLabel+"\n"))+lastQuote.summary()).setNegativeButton("返回修改",null)
                        .setPositiveButton("确认金额并下单",(d,w)->{tv_payment.setEnabled(false);tv_payment.setText("正在提交…");pending().edit().putString("body",body.toString()).commit();com.example.order.api.BusinessApi.IO.execute(()->sendConfirmed(body));}).create();
                    dialog.show();dialog.getButton(-1).setEnabled(lastQuote.allowed);
                });
            }catch(Exception e){submissionError(e);}
        });
    }
    private void sendConfirmed(com.google.gson.JsonObject body){
        try{openCreated(api().post("orders",body).getAsJsonObject());}
        catch(Exception error){
            try{openCreated(api().get("orders/by-request/"+body.get("requestId").getAsString()).getAsJsonObject());return;}catch(Exception ignored){}
            if(error instanceof com.example.order.api.BusinessApi.Failure){int code=((com.example.order.api.BusinessApi.Failure)error).status;if(code==400||code==404||code==409)pending().edit().clear().commit();}
            submissionError(error);
        }
    }
    private void submissionError(Exception error){
        runOnUiThread(()->{if(isFinishing()||isDestroyed())return;tv_payment.setEnabled(true);tv_payment.setText("重新预览 / 查询重试");
            new androidx.appcompat.app.AlertDialog.Builder(this).setTitle("订单尚未确认").setMessage(error.getMessage()+"。若价格或库存已变化，请重新获取报价并确认；网络重试沿用原请求标识。")
                .setPositiveButton("重新预览 / 重试",(d,w)->submitOrder()).setNeutralButton("我的订单",(d,w)->startActivity(new android.content.Intent(this,OrderHistoryActivity.class))).setNegativeButton("返回修改",null).show();
        });
    }
    @Override protected void onDestroy() {
        stopCountdown();
        if (paymentDialog != null) paymentDialog.dismiss();
        super.onDestroy();
    }

    /**
     * 设置界面数据
     */
    private void setData() {
        adapter=new OrderAdapter(this);
        lv_order.setAdapter(adapter);
        adapter.setData(carFoodList);
        tv_cost.setText("￥"+com.example.order.utils.Money.format(money));
        tv_distribution_cost.setText("￥"+com.example.order.utils.Money.format(distributionCost));
        tv_total_cost.setText("￥"+com.example.order.utils.Money.format(money.add(distributionCost)));
    }
}
