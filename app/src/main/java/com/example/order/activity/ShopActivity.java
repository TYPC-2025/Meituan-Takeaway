package com.example.order.activity;
import android.os.Bundle;
import android.os.Handler;

import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.RelativeLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.example.order.R;
import com.example.order.adapter.ShopAdapter;
import com.example.order.bean.ShopBean;
import com.example.order.utils.Constant;
import com.example.order.utils.JsonParse;
import com.example.order.views.ShopListView;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;


import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
public class ShopActivity extends AppCompatActivity {

    private androidx.viewpager2.widget.ViewPager2 pager;
    private android.widget.LinearLayout dots;
    private com.example.order.adapter.BannerAdapter banners;
    private List<ShopBean> bannerShops = new ArrayList<>();
    private final Handler timer = new Handler(android.os.Looper.getMainLooper());
    private boolean active;
    private final Runnable advance = new Runnable() {
        public void run() {
            if (active && banners.getItemCount() > 1) {
                pager.setCurrentItem((pager.getCurrentItem() + 1) % banners.getItemCount(), true);
                schedule();
            }
        }
    };
    private final androidx.viewpager2.widget.ViewPager2.OnPageChangeCallback callback =
        new androidx.viewpager2.widget.ViewPager2.OnPageChangeCallback() {
            public void onPageSelected(int position) { renderDots(position); }
            public void onPageScrollStateChanged(int state) {
                timer.removeCallbacks(advance);
                if (state == 0) schedule();
            }
        };
    private void initBanner() {
        pager = findViewById(R.id.banner_pager);
        dots = findViewById(R.id.banner_dots);
        banners = new com.example.order.adapter.BannerAdapter(id -> {
            for (ShopBean shop : bannerShops) {
                if (shop.getId() == id) {
                    android.content.Intent intent = new android.content.Intent(this, ShopDetailActivity.class);
                    intent.putExtra("shop", shop);
                    startActivity(intent);
                    return;
                }
            }
            Toast.makeText(this, "对应店铺暂不可用", Toast.LENGTH_SHORT).show();
        });
        pager.setAdapter(banners);
        pager.registerOnPageChangeCallback(callback);
        View container = findViewById(R.id.banner_container);
        container.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob) -> {
            if (r > l && v.getLayoutParams().height != (r-l)/3) {
                android.view.ViewGroup.LayoutParams params = v.getLayoutParams();
                params.height = (r-l)/3;
                v.setLayoutParams(params);
            }
        });
    }
    private void showShops(List<ShopBean> data) {
        bannerShops = data == null ? new ArrayList<>() : new ArrayList<>(data);
        applySearch();
        List<com.example.order.bean.BannerBean> items = new ArrayList<>();
        for (int i=0; i<bannerShops.size(); i++) {
            items.add(new com.example.order.bean.BannerBean(bannerShops.get(i).getId(),
                bannerShops.get(i).getBannerPic() != null ? bannerShops.get(i).getBannerPic() :
                "file:///android_asset/banners/banner_1.png"));
        }
        showBanners(items);
    }
    private void showBanners(List<com.example.order.bean.BannerBean> items) {
        banners.setData(items);
        findViewById(R.id.banner_container).setVisibility(items.isEmpty()?View.GONE:View.VISIBLE);
        dots.removeAllViews();
        int size = Math.round(8 * getResources().getDisplayMetrics().density);
        for (int i=0;i<items.size();i++) {
            View dot = new View(this);
            android.widget.LinearLayout.LayoutParams params = new android.widget.LinearLayout.LayoutParams(size,size);
            params.setMargins(size/2,0,size/2,0);
            dots.addView(dot,params);
        }
        dots.setVisibility(items.size()>1?View.VISIBLE:View.GONE);
        pager.setCurrentItem(0,false);
        renderDots(0);
        schedule();
    }
    private final Runnable searchTask=()->applySearch();
    private String category="全部";
    private static final Object[][] CATEGORIES={{"全部",new String[]{""}},{"家常菜",new String[]{"家常","炒","鸡","蛋","饭"}},{"便当",new String[]{"便当","饭盒","套餐"}},{"面馆",new String[]{"面","粉","粥"}}};
    private void initSearch(){
        android.widget.EditText search=findViewById(R.id.search_shops);
        search.setOnFocusChangeListener((v,hasFocus)->{if(hasFocus)renderHistory();});
        search.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){timer.removeCallbacks(searchTask);timer.postDelayed(searchTask,300);findViewById(R.id.clear_search).setVisibility(s.length()>0?View.VISIBLE:View.GONE);}
            public void afterTextChanged(android.text.Editable e){}
        });
        findViewById(R.id.clear_search).setOnClickListener(v->{search.setText("");search.requestFocus();});
        android.widget.Spinner sort=findViewById(R.id.shop_sort);
        sort.setAdapter(new android.widget.ArrayAdapter<>(this,R.layout.sort_option,new String[]{"默认排序","销量从高到低","起送价从低到高"}));
        sort.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
            public void onItemSelected(android.widget.AdapterView<?> p,View v,int position,long id){applySearch();}
            public void onNothingSelected(android.widget.AdapterView<?> p){}
        });
        renderCategories();
    }
    private boolean matchesCategory(ShopBean shop){
        String[] keys=null;
        for(Object[] c:CATEGORIES)if(((String)c[0]).equals(category))keys=(String[])c[1];
        if(keys==null||keys.length==0||(keys.length==1&&keys[0].isEmpty()))return true;
        String hay=(shop.getShopName()+" "+foodNames(shop)).toLowerCase(java.util.Locale.ROOT);
        for(String k:keys)if(hay.contains(k.toLowerCase(java.util.Locale.ROOT)))return true;
        return false;
    }
    private String foodNames(ShopBean shop){StringBuilder sb=new StringBuilder();for(com.example.order.bean.FoodBean f:shop.getFoodList())sb.append(f.getFoodName()).append(" ");return sb.toString();}
    private void renderCategories(){
        com.example.order.views.FlowLayout box=findViewById(R.id.category_tags);box.removeAllViews();
        for(Object[] c:CATEGORIES){
            android.widget.TextView tag=new android.widget.TextView(this);
            String name=(String)c[0];
            tag.setText(name);
            boolean selected=name.equals(category);
            tag.setPadding(dp(14),dp(8),dp(14),dp(8));
            tag.setTextSize(13);
            tag.setOnClickListener(v->{category=name;renderCategories();applySearch();});
            applyTagStyle(tag,selected);
            box.addView(tag);
        }
    }
    private void applyTagStyle(android.widget.TextView tag,boolean selected){
        tag.setBackgroundResource(selected?R.drawable.ui_primary:R.drawable.ui_soft);
        tag.setTextColor(selected?0xFF302918:0xFF514C43);
        tag.setClickable(true);tag.setFocusable(true);
        android.widget.LinearLayout.LayoutParams lp=new android.widget.LinearLayout.LayoutParams(android.widget.LinearLayout.LayoutParams.WRAP_CONTENT,android.widget.LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.rightMargin=dp(8);lp.bottomMargin=dp(8);tag.setLayoutParams(lp);
    }
    private int dp(int value){return Math.round(value*getResources().getDisplayMetrics().density);}
    private java.util.List<String> loadHistory(){
        String raw=getSharedPreferences("search-history",MODE_PRIVATE).getString("words","");
        java.util.LinkedHashSet<String> set=new java.util.LinkedHashSet<>();
        if(!raw.isEmpty())for(String w:raw.split(","))if(!w.trim().isEmpty())set.add(w.trim());
        return new java.util.ArrayList<>(set);
    }
    private void saveHistory(String word){
        word=word.trim();if(word.isEmpty())return;
        java.util.List<String> list=loadHistory();list.remove(word);list.add(0,word);
        while(list.size()>10)list.remove(list.size()-1);
        StringBuilder sb=new StringBuilder();for(String w:list)sb.append(w).append(",");
        getSharedPreferences("search-history",MODE_PRIVATE).edit().putString("words",sb.toString()).apply();
    }
    private void renderHistory(){
        com.example.order.views.FlowLayout box=findViewById(R.id.history_tags);box.removeAllViews();
        java.util.List<String> history=loadHistory();
        android.widget.ScrollView scroll=findViewById(R.id.history_scroll);
        if(history.isEmpty()){scroll.setVisibility(View.GONE);return;}
        scroll.setVisibility(View.VISIBLE);
        for(String w:history){
            android.widget.TextView tag=new android.widget.TextView(this);tag.setText(w);tag.setTextSize(13);
            tag.setPadding(dp(14),dp(8),dp(14),dp(8));tag.setTextColor(0xFF514C43);tag.setBackgroundResource(R.drawable.ui_soft);
            tag.setOnClickListener(v->{android.widget.EditText s=findViewById(R.id.search_shops);s.setText(w);saveHistory(w);applySearch();});
            android.widget.LinearLayout.LayoutParams lp=new android.widget.LinearLayout.LayoutParams(android.widget.LinearLayout.LayoutParams.WRAP_CONTENT,android.widget.LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.rightMargin=dp(8);tag.setLayoutParams(lp);box.addView(tag);
        }
        android.widget.TextView clear=new android.widget.TextView(this);clear.setText("清空");clear.setTextSize(13);clear.setTextColor(0xFFBA4636);
        clear.setOnClickListener(v->{getSharedPreferences("search-history",MODE_PRIVATE).edit().remove("words").apply();renderHistory();});
        box.addView(clear);
    }
    private void applySearch(){
        android.widget.EditText search=findViewById(R.id.search_shops);
        if(search==null)return;
        String query=search.getText().toString().trim().toLowerCase(java.util.Locale.ROOT);
        if(!query.isEmpty())saveHistory(query);
        List<ShopBean> displayShops=new ArrayList<>();
        for(ShopBean shop:bannerShops){
            if(!matchesCategory(shop))continue;
            boolean match=query.isEmpty()||shop.getShopName().toLowerCase(java.util.Locale.ROOT).contains(query);
            if(!match)for(com.example.order.bean.FoodBean food:shop.getFoodList())if(food.getFoodName().toLowerCase(java.util.Locale.ROOT).contains(query)){match=true;break;}
            if(match)displayShops.add(shop);
        }
        int sort=((android.widget.Spinner)findViewById(R.id.shop_sort)).getSelectedItemPosition();
        if(sort==1)java.util.Collections.sort(displayShops,(a,b)->Integer.compare(b.getSaleNum(),a.getSaleNum()));
        if(sort==2)java.util.Collections.sort(displayShops,(a,b)->a.getOfferPrice().compareTo(b.getOfferPrice()));
        adapter.setData(displayShops);
        findViewById(R.id.search_empty).setVisibility((!query.isEmpty()||!category.equals("全部"))&&displayShops.isEmpty()?View.VISIBLE:View.GONE);
    }
    private void renderDots(int selected) {
        for (int i=0;i<dots.getChildCount();i++) {
            View dot = dots.getChildAt(i);
            android.graphics.drawable.GradientDrawable shape = new android.graphics.drawable.GradientDrawable();
            shape.setShape(android.graphics.drawable.GradientDrawable.OVAL);
            shape.setColor(i==selected ? android.graphics.Color.WHITE : 0x88777777);
            dot.setBackground(shape);
            dot.setSelected(i==selected);
            dot.setContentDescription("广告指示器 " + (i+1) + (i==selected ? " 已选中" : ""));
        }
    }
    private void schedule() {
        timer.removeCallbacks(advance);
        if (active && banners.getItemCount()>1) timer.postDelayed(advance,5000);
    }
    @Override protected void onResume() { super.onResume(); active=true; schedule(); }
    @Override protected void onPause() { active=false; timer.removeCallbacks(advance); super.onPause(); }
    @Override protected void onDestroy() {
        timer.removeCallbacks(searchTask);
        destroyed = true;
        generation++;
        repository.close();
        worker.shutdownNow();
        timer.removeCallbacks(advance);
        pager.unregisterOnPageChangeCallback(callback);
        super.onDestroy();
    }

    private ShopListView slv_list;              //列表控件
    private ShopAdapter adapter;                //列表的适配器
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_shop);
        // 设置隐藏状态栏
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN,WindowManager.LayoutParams.FLAG_FULLSCREEN);

        init();
        initBanner();
        initSearch();
        String presetShop=getIntent().getStringExtra("searchShop");
        if(presetShop!=null&&!presetShop.isEmpty())((android.widget.EditText)findViewById(R.id.search_shops)).setText(presetShop);
        findViewById(R.id.nav_home).setOnClickListener(v->showSection(false));
        findViewById(R.id.nav_profile).setOnClickListener(v->showSection(true));
        findViewById(R.id.open_profile).setOnClickListener(v->showSection(true));
        findViewById(R.id.home_address).setOnClickListener(v->startActivityForResult(new android.content.Intent(this,AddressActivity.class).putExtra("homePicker",true),101));
        findViewById(R.id.profile_refresh).setOnClickListener(v->{showSection(false);loadCatalog();});
        findViewById(R.id.profile_offline).setOnClickListener(v->{showSection(false);openOffline();});
        ((TextView)findViewById(R.id.profile_account)).setText("账号："+getSharedPreferences("business-session",MODE_PRIVATE).getString("account","未登录"));
        loadDefaultAddress();
        findViewById(R.id.change_password).setOnClickListener(v->startActivity(new android.content.Intent(this,AccountActivity.class).putExtra("mode","CHANGE")));
        findViewById(R.id.btn_profile).setOnClickListener(v->startActivity(new android.content.Intent(this,ProfileActivity.class)));
        findViewById(R.id.btn_change_phone).setOnClickListener(v->startActivity(new android.content.Intent(this,ProfileActivity.class)));
        loadProfileSummary();
        findViewById(R.id.my_orders).setOnClickListener(v->{
            if(!new com.example.order.api.BusinessApi(this).loggedIn())startActivity(new android.content.Intent(this,LoginActivity.class));
            else startActivity(new android.content.Intent(this,OrderHistoryActivity.class));
        });
        findViewById(R.id.logout).setOnClickListener(v->{
            com.example.order.api.BusinessApi.IO.execute(()->{try{new com.example.order.api.BusinessApi(this).logout();}catch(Exception ignored){}
                runOnUiThread(()->{android.content.Intent login=new android.content.Intent(this,LoginActivity.class);login.setFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK|android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK);startActivity(login);});});
        });
        findViewById(R.id.retry_button).setOnClickListener(v -> loadCatalog());
        findViewById(R.id.offline_button).setOnClickListener(v -> openOffline());
        findViewById(R.id.banner_container).setVisibility(View.GONE);
        loadCatalog();

    }
    /**
     * 初始化界面控件
     */
    private void init(){
        slv_list= (ShopListView) findViewById(R.id.slv_list);
        adapter=new ShopAdapter(this);
        slv_list.setAdapter(adapter);
    }
    private void showSection(boolean profile){
        findViewById(R.id.home_header).setVisibility(profile?View.GONE:View.VISIBLE);
        findViewById(R.id.home_content).setVisibility(profile?View.GONE:View.VISIBLE);findViewById(R.id.profile_content).setVisibility(profile?View.VISIBLE:View.GONE);
        ((TextView)findViewById(R.id.nav_home)).setTextColor(profile?0xFF817C73:0xFFA77B00);((TextView)findViewById(R.id.nav_profile)).setTextColor(profile?0xFFA77B00:0xFF817C73);
    }
    private long selectedHomeAddress;
    private void loadProfileSummary(){if(!new com.example.order.api.BusinessApi(this).loggedIn())return;com.example.order.api.BusinessApi.IO.execute(()->{try{com.google.gson.JsonObject p=new com.example.order.api.BusinessApi(this).get("auth/profile").getAsJsonObject();runOnUiThread(()->{if(isFinishing()||isDestroyed())return;String nick=p.has("nickname")&&!p.get("nickname").isJsonNull()?p.get("nickname").getAsString():"";String phone=p.has("phone")&&!p.get("phone").isJsonNull()?p.get("phone").getAsString():"";String gender=p.has("gender")&&!p.get("gender").isJsonNull()?p.get("gender").getAsString():"";((TextView)findViewById(R.id.profile_detail)).setText((nick.isEmpty()?"未设置昵称":nick)+(gender.isEmpty()?"":" · "+gender)+(phone.isEmpty()?"":" · "+phone));});}catch(Exception ignored){}});}
    private void loadDefaultAddress(){if(!new com.example.order.api.BusinessApi(this).loggedIn())return;final String user=new com.example.order.api.BusinessApi(this).user();final long preferred=getSharedPreferences("home-address",MODE_PRIVATE).getLong("user-"+user,0);com.example.order.api.BusinessApi.IO.execute(()->{try{java.util.List<com.example.order.data.AddressBean> rows=new com.example.order.api.RemoteAddresses(this).addresses();runOnUiThread(()->{if(!isFinishing()&&!isDestroyed()){com.example.order.data.AddressBean picked=null;for(com.example.order.data.AddressBean row:rows)if(row.id==preferred){picked=row;break;}if(picked==null&&!rows.isEmpty())picked=rows.get(0);if(picked!=null){selectedHomeAddress=picked.id;((TextView)findViewById(R.id.address_label)).setText(picked.fullAddress()+"  ⌄");}else{selectedHomeAddress=0;((TextView)findViewById(R.id.address_label)).setText("选择收货地址  ⌄");}}});}catch(Exception ignored){}});}
    @Override protected void onActivityResult(int request,int result,android.content.Intent data){super.onActivityResult(request,result,data);if(request==101&&result==RESULT_OK&&data!=null){com.example.order.data.AddressBean a=(com.example.order.data.AddressBean)data.getSerializableExtra("address");if(a!=null){selectedHomeAddress=a.id;String user=new com.example.order.api.BusinessApi(this).user();getSharedPreferences("home-address",MODE_PRIVATE).edit().putLong("user-"+user,a.id).apply();((TextView)findViewById(R.id.address_label)).setText(a.fullAddress()+"  ⌄");}}}
    // Offline sample data for demonstrating this repository without its original server.
    private void initDemoData() {
        try (java.io.InputStream input = getAssets().open("shop_list_data.json");
             java.io.Reader reader = new java.io.InputStreamReader(input, java.nio.charset.StandardCharsets.UTF_8)) {
            StringBuilder json = new StringBuilder();
            char[] buffer = new char[4096];
            int length;
            while ((length = reader.read(buffer)) != -1) {
                json.append(buffer, 0, length);
            }
            showShops(JsonParse.getInstance().getShopList(json.toString()));
        } catch (IOException e) {
            android.util.Log.e("ShopActivity", "Cannot read demo data", e);
            Toast.makeText(this, "Demo data could not be loaded", Toast.LENGTH_LONG).show();
        }
    }

    private final java.util.concurrent.ExecutorService worker = java.util.concurrent.Executors.newSingleThreadExecutor();
    private com.example.order.utils.CatalogRepository repository = new com.example.order.utils.CatalogRepository();
    private String baseUrl = Constant.WEB_SITE;
    private boolean loading, destroyed;
    private int generation;
    private void setStatus(String text, boolean busy, boolean failed) {
        ((TextView)findViewById(R.id.load_status)).setText(text);
        ((TextView)findViewById(R.id.profile_mode)).setText(text);
        findViewById(R.id.network_actions).setVisibility(failed?View.VISIBLE:View.GONE);
        findViewById(R.id.load_progress).setVisibility(busy?View.VISIBLE:View.GONE);
        findViewById(R.id.retry_button).setEnabled(!busy);
        ((android.widget.Button)findViewById(R.id.retry_button)).setText(failed?"重试":"刷新服务器数据");
    }
    private void loadCatalog() {
        if(loading || destroyed) return;
        loading=true;
        int request=++generation;
        showShops(new ArrayList<>());
        setStatus("正在加载服务器数据…",true,false);
        final com.example.order.utils.CatalogRepository currentRepository=repository;
        final String requestBase=baseUrl;
        worker.execute(() -> {
            try {
                com.example.order.utils.CatalogRepository.Catalog catalog=currentRepository.load(requestBase);
                runOnUiThread(() -> {
                    if(destroyed || request!=generation) return;
                    loading=false;
                    showShops(catalog.shops);
                    showBanners(catalog.banners);
                    setStatus(catalog.shops.isEmpty()?"暂无店铺（服务器数据）":"已连接服务器 · 店铺 " + catalog.shops.size() + " 家",false,false);
                });
            } catch(Exception error) {
                android.util.Log.e("ShopActivity","Catalog load failed",error);
                String message=error instanceof com.example.order.utils.CatalogRepository.HttpFailure ? error.getMessage()
                    : error instanceof java.net.SocketTimeoutException ? "网络请求超时，请检查服务器后重试"
                    : error instanceof IOException ? "无法连接服务器，请检查服务与网络后重试"
                    : "服务器数据格式错误，请修正 JSON 后重试";
                runOnUiThread(() -> {
                    if(destroyed || request!=generation) return;
                    loading=false;
                    setStatus(message,false,true);
                });
            }
        });
    }
    private void openOffline() {
        generation++;
        repository.close();
        repository=new com.example.order.utils.CatalogRepository();
        loading=false;
        initDemoData();
        setStatus("当前为离线演示数据",false,false);
    }

    protected long exitTime;//记录第一次点击时的时间
    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK
                && event.getAction() == KeyEvent.ACTION_DOWN) {
            if(findViewById(R.id.profile_content).getVisibility()==View.VISIBLE){showSection(false);return true;}
            if ((System.currentTimeMillis() - exitTime) > 2000) {
                Toast.makeText(ShopActivity.this, "再按一次退出食刻",
                        Toast.LENGTH_SHORT).show();
                exitTime = System.currentTimeMillis();
            } else {
                ShopActivity.this.finish();
            }
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }
}
