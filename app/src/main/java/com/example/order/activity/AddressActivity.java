package com.example.order.activity;
import android.os.Bundle;
import android.content.Intent;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import com.example.order.R;
import com.example.order.data.*;
import com.example.order.api.RemoteAddresses;
public class AddressActivity extends AppCompatActivity {
 private LinearLayout list;private boolean homePicker;private EditText mapLatitude,mapLongitude;
 private RemoteAddresses dao;
 @Override public void onCreate(Bundle state){super.onCreate(state);setContentView(R.layout.activity_address);
  homePicker=getIntent().getBooleanExtra("homePicker",false);dao=new RemoteAddresses(this);
  findViewById(R.id.tv_back).setOnClickListener(v->finish());
  ((TextView)findViewById(R.id.tv_title)).setText("收货地址");
  findViewById(R.id.add_address).setOnClickListener(v->edit(new AddressBean()));
  list=findViewById(R.id.address_list);
  reload();
 }
 private void reload(){dao=new RemoteAddresses(this);com.example.order.api.BusinessApi.IO.execute(()->{try{java.util.List<AddressBean> rows=dao.addresses();runOnUiThread(()->{
  if(isFinishing()||isDestroyed())return;list.removeAllViews();
  if(rows.isEmpty()){TextView empty=new TextView(this);empty.setText("暂无地址，请新增收货地址");empty.setPadding(16,24,16,16);list.addView(empty);}
  LayoutInflater inflater=LayoutInflater.from(this);
  for(AddressBean a:rows){View card=inflater.inflate(R.layout.item_address,list,false);
   Button select=card.findViewById(R.id.address_select);
   select.setText((a.isDefault?"[默认] ":"")+a.contactName+"  "+a.phone+"\n"+a.fullAddress()+"  ["+a.label+"]"+(a.latitude==null||a.longitude==null?"\n未选配送地点，请编辑选点":""));
   select.setOnClickListener(v->{setResult(RESULT_OK,new Intent().putExtra("address",a));finish();});
   card.findViewById(R.id.address_edit).setOnClickListener(v->edit(a));
   card.findViewById(R.id.address_default).setOnClickListener(v->save(()->dao.setDefault(a.id)));
   card.findViewById(R.id.address_more).setOnClickListener(v->new androidx.appcompat.app.AlertDialog.Builder(this).setItems(new String[]{"删除地址"},(dialog,which)->new androidx.appcompat.app.AlertDialog.Builder(this).setMessage("删除此收货地址？").setNegativeButton("取消",null).setPositiveButton("删除",(d,w)->save(()->dao.deleteAddress(a.id))).show()).show());
   list.addView(card);}
  });}catch(Exception e){error(e);}});}
 @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(request==84&&result==RESULT_OK&&data!=null&&mapLatitude!=null){mapLatitude.setText(String.valueOf(data.getDoubleExtra("latitude",0)));mapLongitude.setText(String.valueOf(data.getDoubleExtra("longitude",0)));Toast.makeText(this,"已选地点："+data.getStringExtra("place")+"；请核对地址和详细门牌",Toast.LENGTH_LONG).show();}}
 interface Action {void run()throws Exception;}
 private void save(Action action){com.example.order.api.BusinessApi.IO.execute(()->{try{action.run();reload();}catch(Exception e){error(e);}});}
 private void error(Exception e){runOnUiThread(()->{if(!isFinishing()&&!isDestroyed())Toast.makeText(this,"地址操作失败："+e.getMessage(),Toast.LENGTH_LONG).show();});}
 private void edit(AddressBean original){
  View form=LayoutInflater.from(this).inflate(R.layout.dialog_address_edit,null);
  EditText contact=form.findViewById(R.id.et_contact),phone=form.findViewById(R.id.et_phone),region=form.findViewById(R.id.et_region),detail=form.findViewById(R.id.et_detail),label=form.findViewById(R.id.et_label);
  mapLatitude=form.findViewById(R.id.et_lat);mapLongitude=form.findViewById(R.id.et_lon);
  CheckBox def=form.findViewById(R.id.check_default);
  contact.setText(original.contactName);phone.setText(original.phone);region.setText(original.region);detail.setText(original.detail);label.setText(original.label);def.setChecked(original.isDefault);
  if(original.latitude!=null)mapLatitude.setText(original.latitude.toString());if(original.longitude!=null)mapLongitude.setText(original.longitude.toString());
  form.findViewById(R.id.btn_pick_map).setOnClickListener(v->startActivityForResult(new Intent(this,DemoMapActivity.class),84));
  androidx.appcompat.app.AlertDialog dialog=new androidx.appcompat.app.AlertDialog.Builder(this).setTitle(original.id==0?"新增地址":"编辑地址").setView(form).setNegativeButton("取消",null).setPositiveButton("保存",null).create();
  dialog.setOnShowListener(d->dialog.getButton(-1).setOnClickListener(v->{
   String[] fields={contact.getText().toString().trim(),phone.getText().toString().trim(),region.getText().toString().trim(),detail.getText().toString().trim()};
   String[] hints={"联系人","11位手机号","省市区","街道、小区、楼栋门牌"};
   for(int i=0;i<4;i++)if(fields[i].isEmpty()){((EditText)new EditText[]{contact,phone,region,detail}[i]).setError("请填写"+hints[i]);return;}
   if(!fields[1].matches("^1[3-9]\\d{9}$")){phone.setError("手机号格式错误");return;}
   AddressBean a=new AddressBean();a.id=original.id;a.contactName=fields[0];a.phone=fields[1];a.region=fields[2];a.detail=fields[3];a.label=label.getText().toString().trim();a.isDefault=def.isChecked();
   String lat=mapLatitude.getText().toString().trim(),lon=mapLongitude.getText().toString().trim();
   if(!lat.isEmpty()||!lon.isEmpty())try{a.latitude=Double.valueOf(lat);a.longitude=Double.valueOf(lon);if(a.latitude.isNaN()||a.longitude.isNaN()||a.latitude.isInfinite()||a.longitude.isInfinite()||Math.abs(a.latitude)>90||Math.abs(a.longitude)>180)throw new NumberFormatException();}catch(Exception e){mapLatitude.setError("请同时填写有效经纬度");return;}
   save(()->dao.saveAddress(a));dialog.dismiss();
  }));dialog.show();
 }
}
