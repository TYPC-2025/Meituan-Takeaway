package com.example.order.activity;

import android.app.Dialog;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.animation.Animation;
import android.view.animation.AnimationUtils;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.RelativeLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.bumptech.glide.Glide;
import com.example.order.R;
import com.example.order.adapter.CarAdapter;
import com.example.order.adapter.MenuAdapter;
import com.example.order.bean.FoodBean;
import com.example.order.bean.ShopBean;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;



public class ShopDetailActivity extends AppCompatActivity implements View.
        OnClickListener{
    private ShopBean bean;
    private TextView tv_shop_name, tv_time, tv_notice, tv_title, tv_back,
            tv_settle_accounts, tv_count, tv_money, tv_distribution_cost,
            tv_not_enough, tv_clear;
    private ImageView iv_shop_pic, iv_shop_car;
    private ListView lv_list, lv_car;
    private int totalCount = 0;
    private BigDecimal totalMoney;            //购物车中菜品的总价格
    private List<FoodBean> carFoodList;      //购物车中的菜品数据
    private MenuAdapter adapter;
    private CarAdapter carAdapter;
    private RelativeLayout rl_car_list;
    private TextView tv_invalid;
    private final List<String> invalidItems = new ArrayList<>();
    private String selectedCategory="全部";private String foodQuery="";
    private final List<FoodBean> filteredFoods=new ArrayList<>();
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_shop_detail);

        // 设置隐藏状态栏
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN,WindowManager.LayoutParams.FLAG_FULLSCREEN);

        bean = (ShopBean) getIntent().getSerializableExtra("shop"); //获取店铺详情数据
        if (bean == null) { finish(); return; }
        totalMoney = BigDecimal.ZERO;
        carFoodList = new ArrayList<>(); //初始化集合carFoodList
        initView();     //初始化界面控件
        initAdapter(); //初始化adapter
        setData();      //设置界面数据
        restoreCart();

    }
    /**
     * 初始化界面控件
     */
    private void initView() {
        tv_back = (TextView) findViewById(R.id.tv_back);
        tv_title = (TextView) findViewById(R.id.tv_title);
        tv_title.setText("店铺详情");
        tv_shop_name = (TextView) findViewById(R.id.tv_shop_name);
        tv_time = (TextView) findViewById(R.id.tv_time);
        tv_notice = (TextView) findViewById(R.id.tv_notice);
        iv_shop_pic = (ImageView) findViewById(R.id.iv_shop_pic);
        lv_list = (ListView) findViewById(R.id.lv_list);
        tv_settle_accounts = (TextView) findViewById(R.id.tv_settle_accounts);
        tv_distribution_cost = (TextView) findViewById(R.id.tv_distribution_cost);
        tv_count = (TextView) findViewById(R.id.tv_count);
        iv_shop_car = (ImageView) findViewById(R.id.iv_shop_car);
        tv_money = (TextView) findViewById(R.id.tv_money);
        tv_not_enough = (TextView) findViewById(R.id.tv_not_enough);
        tv_clear = (TextView) findViewById(R.id.tv_clear);
        lv_car = (ListView) findViewById(R.id.lv_car);
        rl_car_list = (RelativeLayout) findViewById(R.id.rl_car_list);
        //点击购物车列表界面外的其他部分会隐藏购物车列表界面
        rl_car_list.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                if (rl_car_list.getVisibility() == View.VISIBLE) {
                    rl_car_list.setVisibility(View.GONE);
                }
                return false;
            }
        });
        //设置返回键、去结算按钮、购物车图片、清空购物车按钮的点击监听事件
        tv_back.setOnClickListener(this);
        tv_settle_accounts.setOnClickListener(this);
        iv_shop_car.setOnClickListener(this);
        tv_clear.setOnClickListener(this);
        tv_invalid = findViewById(R.id.tv_invalid);
        tv_invalid.setOnClickListener(v -> new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle("已失效的商品")
                .setMessage(android.text.TextUtils.join("\n", invalidItems))
                .setPositiveButton("知道了", null).show());
        EditText searchFood=findViewById(R.id.et_search_food);
        searchFood.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){}
            public void afterTextChanged(android.text.Editable s){foodQuery=s.toString();applyFilter();}
        });
    }
    /**
     * 初始化adapter
     */
    private void initAdapter(){
        carAdapter = new CarAdapter(this, new CarAdapter.OnSelectListener() {
            @Override public void onAdd(String key) { changeVariant(key, 1); }
            @Override public void onMinus(String key) { changeVariant(key, -1); }
        });
        carAdapter.setData(carFoodList);
        lv_car.setAdapter(carAdapter);
        adapter = new MenuAdapter(this, position -> {
            FoodBean food = adapter.getItem(position);
            if(food==null)return;
            if(food.skus!=null&&!food.skus.isEmpty())pickSpecification(food);else changeCartQuantity(food.getFoodId(),1);
        });
        lv_list.setAdapter(adapter);
    }

    private boolean restoring=true;
    private void restoreCart(){
        lv_list.setEnabled(false);
        com.example.order.data.LocalDatabase.IO.execute(()->{
            java.util.List<com.example.order.data.CartRow> saved=com.example.order.data.LocalDatabase.get(this).dao().cart(bean.getId());
            runOnUiThread(()->{
                if(isFinishing()||isDestroyed())return;
                invalidItems.clear();
                for(com.example.order.data.CartRow row:saved){
                    FoodBean match=null;for(FoodBean food:bean.getFoodList())if(food.getFoodId()==row.foodId){match=food;break;}
                    String label=match!=null?match.getFoodName():"商品#"+row.foodId;
                    if(match!=null&&row.quantity>0){
                        try{
                            java.util.List<Long> options=row.optionIds==null?null:new com.google.gson.Gson().fromJson(row.optionIds,new com.google.gson.reflect.TypeToken<java.util.List<Long>>(){}.getType());
                            FoodBean selected=com.example.order.utils.Selections.choose(match,row.skuId,options);
                            int limit=999;
                            if(selected!=null&&selected.skus!=null)for(FoodBean.Sku sku:selected.skus)if(sku.id==selected.skuId)limit=Math.min(sku.stock,sku.maxQuantity);
                            if(selected!=null&&limit>0){selected.setCount(Math.min(row.quantity,limit));carFoodList.add(selected);if(row.quantity>limit)invalidItems.add(label+"（超出库存/限购，已减量）");}else invalidItems.add(label+"（规格已售罄）");
                        }catch(Exception e){invalidItems.add(label+"（规格失效）");}
                    }else invalidItems.add(label+"（商品已下架）");
                }
                restoring=false;lv_list.setEnabled(true);refreshCart();
                if(!invalidItems.isEmpty()){tv_invalid.setVisibility(View.VISIBLE);tv_invalid.setText("已失效 "+invalidItems.size()+" 件商品，点击查看明细");}
            });
        });
    }

    private void changeVariant(String key,int delta){
        if(restoring)return;
        for(FoodBean item:carFoodList)if(item.cartKey().equals(key)){
            int max=999;for(FoodBean.Sku sku:item.skus==null?new java.util.ArrayList<FoodBean.Sku>():item.skus)if(sku.id==item.skuId)max=Math.min(sku.stock,sku.maxQuantity);
            int all=0;for(FoodBean food:carFoodList)if(food.skuId==item.skuId&&food.getFoodId()==item.getFoodId())all+=food.getCount();
            if(delta>0&&all>=max){Toast.makeText(this,"达到该规格库存或限购数量",Toast.LENGTH_SHORT).show();return;}
            item.setCount(Math.max(0,item.getCount()+delta));if(item.getCount()==0){carFoodList.remove(item);Toast.makeText(this,"已移出购物车",Toast.LENGTH_SHORT).show();}refreshCart();return;
        }
    }
    private void pickSpecification(FoodBean product){
        if(restoring)return;
        if(!"营业中".equals(bean.operatingStatus)&&!(bean.supportsReservation&&"休息中".equals(bean.operatingStatus))){Toast.makeText(this,"店铺"+bean.operatingStatus+"，暂不接受即时订单",Toast.LENGTH_LONG).show();return;}
        final float density=getResources().getDisplayMetrics().density;
        android.widget.LinearLayout form=new android.widget.LinearLayout(this);form.setOrientation(1);form.setPadding(24,8,24,8);
        FoodBean.Sku[] selectedSku=new FoodBean.Sku[1];
        java.util.Map<String,FoodBean.Option> single=new java.util.HashMap<>();
        java.util.List<FoodBean.Option> addonList=new java.util.ArrayList<>();
        java.util.List<android.widget.TextView> addonTags=new java.util.ArrayList<>();
        java.util.Map<String,android.widget.TextView> groupError=new java.util.HashMap<>();
        java.util.Map<String,com.example.order.views.FlowLayout> groupBox=new java.util.HashMap<>();

        android.widget.TextView addonCount=new android.widget.TextView(this);

        java.util.function.BiConsumer<android.widget.TextView,Boolean> styleTag=(tag,selected)->{
            tag.setBackgroundResource(selected?R.drawable.ui_primary:R.drawable.ui_soft);
            tag.setTextColor(selected?0xFF302918:0xFF514C43);
            tag.setPadding((int)(14*density),(int)(8*density),(int)(14*density),(int)(8*density));
            tag.setTextSize(13);
            android.widget.LinearLayout.LayoutParams lp=new android.widget.LinearLayout.LayoutParams(android.widget.LinearLayout.LayoutParams.WRAP_CONTENT,android.widget.LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.rightMargin=(int)(8*density);lp.bottomMargin=(int)(8*density);tag.setLayoutParams(lp);
        };

        final Runnable[] summaryRef=new Runnable[1];
        final Runnable[] addonCountRef=new Runnable[1];
        // 规格（单选）
        form.addView(groupHeader("规格（必选）"));
        android.widget.TextView skuError=groupError("sku");form.addView(skuError);groupError.put("sku",skuError);
        com.example.order.views.FlowLayout skuBox=new com.example.order.views.FlowLayout(this);form.addView(skuBox);groupBox.put("sku",skuBox);
        for(FoodBean.Sku sku:product.skus){
            boolean enabled=sku.enabled&&sku.stock>0;
            android.widget.TextView tag=new android.widget.TextView(this);
            tag.setText(sku.name+" ￥"+com.example.order.utils.Money.format(product.getPrice().add(sku.extraPrice))+(enabled?" 库存"+sku.stock+" 限购"+sku.maxQuantity:"（售罄）"));
            tag.setEnabled(enabled);styleTag.accept(tag,false);
            if(!enabled)tag.setTextColor(0xFF9A9388);
            tag.setOnClickListener(v->{selectedSku[0]=sku;for(android.view.View vv:((com.example.order.views.FlowLayout)groupBox.get("sku")).getChildren()){android.widget.TextView t=(android.widget.TextView)vv;styleTag.accept(t,t==tag);}skuError.setVisibility(View.GONE);if(summaryRef[0]!=null)summaryRef[0].run();});
            skuBox.addView(tag);
        }
        // 口味 / 饮料（单选）
        for(String group:new String[]{"taste","drink"}){
            String title=group.equals("taste")?"口味（必选1项）":"饮料（必选1项）";
            form.addView(groupHeader(title));
            android.widget.TextView err=groupError(group);form.addView(err);groupError.put(group,err);
            com.example.order.views.FlowLayout box=new com.example.order.views.FlowLayout(this);form.addView(box);groupBox.put(group,box);
            for(FoodBean.Option option:product.options)if(option.group.equals(group)){
                String label=option.name+(option.price.signum()>0?" +￥"+option.price.toPlainString():"");
                android.widget.TextView tag=new android.widget.TextView(this);tag.setText(label);styleTag.accept(tag,false);
                tag.setOnClickListener(v->{single.put(group,option);for(android.view.View vv:box.getChildren()){android.widget.TextView t=(android.widget.TextView)vv;styleTag.accept(t,t==tag);}err.setVisibility(View.GONE);if(summaryRef[0]!=null)summaryRef[0].run();});
                box.addView(tag);
            }
        }
        // 加料（多选，最多2项）
        form.addView(groupHeader("加料（最多2项）"));
        form.addView(addonCount);
        com.example.order.views.FlowLayout addonBox=new com.example.order.views.FlowLayout(this);form.addView(addonBox);
        for(FoodBean.Option option:product.options)if(option.group.equals("addon")){
            String label=option.name+(option.price.signum()>0?" +￥"+option.price.toPlainString():"");
            android.widget.TextView tag=new android.widget.TextView(this);tag.setText(label);styleTag.accept(tag,false);
            tag.setOnClickListener(v->{
                if(addonList.contains(option)){addonList.remove(option);addonTags.remove(tag);}
                else{if(addonList.size()>=2){Toast.makeText(this,"加料最多2项",Toast.LENGTH_SHORT).show();return;}addonList.add(option);addonTags.add(tag);}
                for(int i=0;i<addonTags.size();i++)styleTag.accept(addonTags.get(i),true);
                if(addonCountRef[0]!=null)addonCountRef[0].run();if(summaryRef[0]!=null)summaryRef[0].run();
            });
            addonBox.addView(tag);
        }
        Runnable refreshAddonCount=()->addonCount.setText("已选 "+addonList.size()+"/2");
        addonCountRef[0]=refreshAddonCount;
        refreshAddonCount.run();

        android.widget.ScrollView scroll=new android.widget.ScrollView(this);scroll.addView(form);
        android.widget.LinearLayout panel=new android.widget.LinearLayout(this);panel.setOrientation(1);
        int maxHeight=(int)(getResources().getDisplayMetrics().heightPixels*0.48f);
        panel.addView(scroll,new android.widget.LinearLayout.LayoutParams(-1,maxHeight));
        TextView summary=new TextView(this);summary.setPadding(32,12,32,12);summary.setTextColor(Color.rgb(180,70,45));panel.addView(summary);
        Runnable updateSummary=()->{BigDecimal price=product.getPrice();StringBuilder chosen=new StringBuilder();
            if(selectedSku[0]!=null){price=price.add(selectedSku[0].extraPrice);chosen.append(selectedSku[0].name);}
            for(String key:new String[]{"taste","drink"}){FoodBean.Option value=single.get(key);if(value!=null){price=price.add(value.price);chosen.append(" / ").append(value.name);}}
            for(FoodBean.Option value:addonList){price=price.add(value.price);chosen.append(" / ").append(value.name);}
            summary.setText("已选："+(chosen.length()==0?"请选择规格":chosen.toString())+"\n参考单价 ￥"+com.example.order.utils.Money.format(price));};
        summaryRef[0]=updateSummary;
        updateSummary.run();
        androidx.appcompat.app.AlertDialog dialog=new androidx.appcompat.app.AlertDialog.Builder(this).setTitle(product.getFoodName()).setView(panel).setNegativeButton("取消",null).setPositiveButton("加入购物车",null).create();
        dialog.setOnShowListener(d->dialog.getButton(-1).setOnClickListener(v->{
            if(selectedSku[0]==null){((android.widget.TextView)groupError.get("sku")).setText("请选择规格");groupError.get("sku").setVisibility(View.VISIBLE);return;}
            java.util.List<Long> ids=new java.util.ArrayList<>();
            for(String group:new String[]{"taste","drink"}){FoodBean.Option option=single.get(group);if(option==null){android.widget.TextView err=groupError.get(group);err.setText(group.equals("taste")?"请选择口味":"请选择饮料");err.setVisibility(View.VISIBLE);return;}ids.add(option.id);}
            for(FoodBean.Option option:addonList)ids.add(option.id);
            FoodBean variant=com.example.order.utils.Selections.choose(product,selectedSku[0].id,ids);
            if(variant==null)return;
            int all=0;for(FoodBean item:carFoodList)if(item.getFoodId()==variant.getFoodId()&&item.skuId==variant.skuId)all+=item.getCount();
            if(all>=Math.min(selectedSku[0].stock,selectedSku[0].maxQuantity)){Toast.makeText(this,"达到库存或限购数量",Toast.LENGTH_LONG).show();return;}
            for(FoodBean item:carFoodList)if(item.cartKey().equals(variant.cartKey())){item.setCount(item.getCount()+1);refreshCart();dialog.dismiss();return;}
            variant.setCount(1);carFoodList.add(variant);refreshCart();dialog.dismiss();
        }));dialog.show();if(dialog.getWindow()!=null){dialog.getWindow().setGravity(android.view.Gravity.BOTTOM);dialog.getWindow().setLayout(android.view.ViewGroup.LayoutParams.MATCH_PARENT,android.view.ViewGroup.LayoutParams.WRAP_CONTENT);}
    }
    private android.widget.TextView groupHeader(String text){android.widget.TextView h=new android.widget.TextView(this);h.setText(text);h.setTextColor(0xFF292722);h.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);h.setTextSize(15);h.setPadding(0,16,0,8);return h;}
    private android.widget.TextView groupError(String key){android.widget.TextView e=new android.widget.TextView(this);e.setTextColor(0xFFBA4636);e.setTextSize(12);e.setVisibility(View.GONE);return e;}
    private void changeCartQuantity(int foodId, int delta) {
        if(restoring)return;
        FoodBean food = null;
        for (FoodBean item : carFoodList) {
            if (item.getFoodId() == foodId) { food = item; break; }
        }
        if (food == null) {
            if (delta <= 0) return;
            for (FoodBean item : bean.getFoodList()) {
                if (item.getFoodId() == foodId) { food = item; break; }
            }
            if (food == null) return;
            food.setCount(0);
            carFoodList.add(food);
        }
        food.setCount(Math.max(0, Math.min(999, food.getCount() + delta)));
        if (food.getCount() == 0) carFoodList.remove(food);
        refreshCart();
    }

    private void recalculateCart() {
        totalCount = 0;
        totalMoney = BigDecimal.ZERO;
        for (FoodBean food : carFoodList) {
            totalCount += food.getCount();
            totalMoney = totalMoney.add(food.getPrice().multiply(BigDecimal.valueOf(food.getCount())));
        }
    }

    private void refreshCart() {
        recalculateCart();
        carAdapter.notifyDataSetChanged();
        renderCartState();
        java.util.List<com.example.order.data.CartRow> rows=new ArrayList<>();
        for(FoodBean food:carFoodList){com.example.order.data.CartRow row=new com.example.order.data.CartRow();row.shopId=bean.getId();row.foodId=food.getFoodId();row.quantity=food.getCount();row.variantKey=food.cartKey();row.skuId=food.skuId;row.optionIds=new com.google.gson.Gson().toJson(food.optionIds);row.updatedAt=System.currentTimeMillis();rows.add(row);}
        com.example.order.data.LocalDatabase.IO.execute(()->com.example.order.data.LocalDatabase.get(this).dao().saveCart(bean.getId(),rows));
    }

    private void renderCartState() {
        boolean empty = totalCount == 0;
        tv_count.setVisibility(empty ? View.GONE : View.VISIBLE);
        tv_distribution_cost.setVisibility(empty ? View.GONE : View.VISIBLE);
        iv_shop_car.setImageResource(empty ? R.drawable.shop_car_empty : R.drawable.shop_car);
        tv_money.setTextColor(empty ? getResources().getColor(R.color.light_gray) : Color.WHITE);
        tv_money.getPaint().setFakeBoldText(!empty);
        if (empty) {
            rl_car_list.clearAnimation();
            rl_car_list.setVisibility(View.GONE);
            tv_money.setText("未选购商品");
            tv_count.setText("0");
            tv_distribution_cost.setText("");
            tv_settle_accounts.setVisibility(View.GONE);
            tv_not_enough.setVisibility(View.VISIBLE);
            tv_not_enough.setText("￥" + com.example.order.utils.Money.format(bean.getOfferPrice()) + "起送");
            return;
        }
        tv_count.setText(String.valueOf(totalCount));
        tv_money.setText("￥" + com.example.order.utils.Money.format(totalMoney));
        tv_distribution_cost.setText("另需配送费￥" + com.example.order.utils.Money.format(bean.getDistributionCost()));
        boolean eligible = totalMoney.compareTo(bean.getOfferPrice()) >= 0;
        tv_settle_accounts.setVisibility(eligible ? View.VISIBLE : View.GONE);
        tv_not_enough.setVisibility(eligible ? View.GONE : View.VISIBLE);
        if (!eligible) tv_not_enough.setText("还差￥" + com.example.order.utils.Money.format(bean.getOfferPrice().subtract(totalMoney)) + "起送");
    }

    @Override
    public void onClick(View v) {
        if(restoring && v.getId()!=R.id.tv_back)return;
        switch (v.getId()){
            case R.id.tv_back:               //返回按钮的点击事件
                finish();
                break;
            case R.id.tv_settle_accounts: //去结算按钮的点击事件
                refreshCart();
                if (totalCount <= 0) {
                    Toast.makeText(this, "请先选择商品", Toast.LENGTH_SHORT).show();
                    return;
                }
                if (totalMoney.compareTo(bean.getOfferPrice()) < 0) {
                    Toast.makeText(this, "还差￥" + com.example.order.utils.Money.format(
                            bean.getOfferPrice().subtract(totalMoney)) + "起送", Toast.LENGTH_SHORT).show();
                    return;
                }
                Intent intent = new Intent(this, OrderActivity.class);
                intent.putExtra("shopId", bean.getId());
                intent.putExtra("carFoodList", (Serializable) new ArrayList<>(carFoodList));
                intent.putExtra("totalMoney", totalMoney.toPlainString());
                intent.putExtra("distributionCost", bean.getDistributionCost().toPlainString());
                startActivity(intent);
                break;
            case R.id.iv_shop_car:          //购物车的点击事件
                if (totalCount <= 0) return;
                if (rl_car_list != null) {
                    if (rl_car_list.getVisibility() == View.VISIBLE) {
                        rl_car_list.setVisibility(View.GONE);
                    } else {
                        rl_car_list.setVisibility(View.VISIBLE);
                        //创建一个从底部滑出的动画
                        Animation animation = AnimationUtils.loadAnimation(
                                ShopDetailActivity.this, R.anim.slide_bottom_to_top);
                        rl_car_list.startAnimation(animation);//将动画加载到购物车列表界面
                    }
                }
                carAdapter.setData(carFoodList);
                lv_car.setAdapter(carAdapter);
                break;
            case R.id.tv_clear://清空按钮的点击事件
                dialogClear(); //弹出确认清空购物车的对话框
                break;
        }
    }
    /**
     * 弹出清空购物车的对话框
     */
    private void dialogClear() {
        //创建一个对话框Dialog
        final Dialog dialog = new Dialog(ShopDetailActivity.this, R.style.Dialog_Style);
        dialog.setContentView(R.layout.dialog_clear); //将布局文件加载到对话框中
        dialog.show();                                     //显示对话框
        TextView tv_clear = dialog.findViewById(R.id.tv_clear);  //获取对话框清除按钮
        TextView tv_cancel = dialog.findViewById(R.id.tv_cancel);//获取对话框取消按钮
        tv_cancel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                dialog.dismiss();//关闭对话框
            }
        });
        tv_clear.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                if (carFoodList == null) return;
                for (FoodBean bean : carFoodList) {
                    bean.setCount(0);//设置购物车中所有菜品的数量为0
                }
                carFoodList.clear();//清空购物车中的数据
                refreshCart();
                dialog.dismiss();   //关闭对话框
            }
        });
    }
    private void renderCategories(){
        com.example.order.views.FlowLayout box=findViewById(R.id.category_tags_detail);box.removeAllViews();
        java.util.LinkedHashSet<String> cats=new java.util.LinkedHashSet<>();cats.add("全部");
        for(FoodBean f:bean.getFoodList())if(f.category!=null&&!f.category.isEmpty())cats.add(f.category);
        final float density=getResources().getDisplayMetrics().density;
        for(String c:cats){
            TextView tag=new TextView(this);tag.setText(c);tag.setTextSize(13);
            tag.setPadding((int)(14*density),(int)(8*density),(int)(14*density),(int)(8*density));
            boolean selected=c.equals(selectedCategory);
            tag.setBackgroundResource(selected?R.drawable.ui_primary:R.drawable.ui_soft);
            tag.setTextColor(selected?0xFF302918:0xFF514C43);
            android.widget.LinearLayout.LayoutParams lp=new android.widget.LinearLayout.LayoutParams(android.widget.LinearLayout.LayoutParams.WRAP_CONTENT,android.widget.LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.rightMargin=(int)(8*density);lp.bottomMargin=(int)(6*density);tag.setLayoutParams(lp);
            tag.setOnClickListener(v->{selectedCategory=c;renderCategories();applyFilter();});
            box.addView(tag);
        }
    }
    private void applyFilter(){
        filteredFoods.clear();
        String q=foodQuery==null?"":foodQuery.trim().toLowerCase(java.util.Locale.ROOT);
        for(FoodBean f:bean.getFoodList()){
            if(!"全部".equals(selectedCategory)&&!selectedCategory.equals(f.category))continue;
            if(!q.isEmpty()&&!f.getFoodName().toLowerCase(java.util.Locale.ROOT).contains(q))continue;
            filteredFoods.add(f);
        }
        adapter.setData(filteredFoods);
    }
    /**
     * 设置界面数据
     */
    private void setData() {
        if (bean == null) return;
        tv_shop_name.setText(bean.getShopName()); //设置店铺名称
        tv_time.setText(bean.getTime()+" · "+bean.operatingStatus+" · "+bean.businessHours);            //设置配送时间
        tv_notice.setText(bean.getShopNotice()+" · 点击查看店铺评价");tv_notice.setOnClickListener(v->{android.content.Intent reviews=new android.content.Intent(this,SupportActivity.class);reviews.putExtra("shopId",(long)bean.getId());startActivity(reviews);});  //设置店铺公告
        tv_not_enough.setText("￥" + bean.getOfferPrice() + "起送"); //设置起送价格
        Glide.with(this)
                .load(bean.getShopPic())
                .placeholder(R.drawable.image_placeholder)
                    .error(R.drawable.image_error).centerCrop()
                .into(iv_shop_pic);             //设置店铺图片
        renderCategories();
        applyFilter();
    }
}
