package com.example.takeaway;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalTime;
import java.util.*;
import jakarta.validation.constraints.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;

@Service
public class Merchant {
 private final JdbcTemplate db; private final Business business; private final Reservation reservation; private final boolean demo;
 public Merchant(JdbcTemplate db,Business business,Reservation reservation,Environment env,@Value("${takeaway.demo-payment-enabled:false}")boolean enabled){
  this.db=db;this.business=business;this.reservation=reservation;this.demo=enabled&&env.matchesProfiles("local-demo");
 }
 public List<Map<String,Object>> shops(long user){
  var rows=db.queryForList("SELECT s.* FROM shops s JOIN merchant_members m ON m.shop_id=s.id WHERE m.user_id=? ORDER BY s.id",user);
  if(rows.isEmpty())throw new ApiError(403,"此账号没有商家权限");return rows;
 }
 private void access(long user,long shop){
  if(db.queryForObject("SELECT COUNT(*) FROM merchant_members WHERE user_id=? AND shop_id=?",Integer.class,user,shop)==0)throw new ApiError(404,"店铺不存在或无权限");
 }
 public Map<String,Object> detail(long user,long id){
  shops(user);var rows=db.queryForList("SELECT user_id,shop_id FROM orders WHERE id=?",id);
  if(rows.isEmpty())throw new ApiError(404,"订单不存在");var row=rows.get(0);access(user,((Number)row.get("shop_id")).longValue());
  return business.detail(((Number)row.get("user_id")).longValue(),id);
 }
 public Map<String,Object> list(long user,long shop,String status,int page,int size){
  access(user,shop);if(page<0||size<1||size>50)throw new ApiError(400,"分页参数错误");
  String clause;
  if(status.equals("ALL"))clause="";
  else if(status.equals("HISTORY"))clause=" AND status IN ('REJECTED','CANCELLED','CLOSED','COMPLETED')";
  else if(Set.of("PENDING_PAYMENT","RESERVED","PAID","ACCEPTED","PREPARING","READY","DELIVERING","COMPLETED").contains(status))clause=" AND status='"+status+"'";
  else throw new ApiError(400,"订单筛选无效");
  var rows=db.queryForList("SELECT id,user_id FROM orders WHERE shop_id=?"+clause+" ORDER BY id DESC LIMIT ? OFFSET ?",shop,size,(long)page*size);
  var items=rows.stream().map(r->business.detail(((Number)r.get("user_id")).longValue(),((Number)r.get("id")).longValue())).toList();
  return Map.of("items",items,"total",db.queryForObject("SELECT COUNT(*) FROM orders WHERE shop_id=?"+clause,Long.class,shop),"page",page);
 }
 public Map<String,Object> stats(long user,long shop){
  access(user,shop);
  Long todayOrders=db.queryForObject("SELECT COUNT(*) FROM orders WHERE shop_id=? AND DATE(created_at)=CURDATE()",Long.class,shop);
  BigDecimal todayRevenue=db.queryForObject("SELECT COALESCE(SUM(total),0) FROM orders WHERE shop_id=? AND DATE(created_at)=CURDATE() AND status NOT IN ('CANCELLED','CLOSED','REJECTED')",BigDecimal.class,shop);
  Long totalOrders=db.queryForObject("SELECT COUNT(*) FROM orders WHERE shop_id=?",Long.class,shop);
  BigDecimal totalRevenue=db.queryForObject("SELECT COALESCE(SUM(total),0) FROM orders WHERE shop_id=? AND status NOT IN ('CANCELLED','CLOSED','REJECTED')",BigDecimal.class,shop);
  Long activeOrders=db.queryForObject("SELECT COUNT(*) FROM orders WHERE shop_id=? AND status IN ('ACCEPTED','PREPARING','READY','DELIVERING')",Long.class,shop);
  Long completedOrders=db.queryForObject("SELECT COUNT(*) FROM orders WHERE shop_id=? AND status='COMPLETED'",Long.class,shop);
  return Map.of("todayOrders",todayOrders,"todayRevenue",todayRevenue.toPlainString(),"totalOrders",totalOrders,"totalRevenue",totalRevenue.toPlainString(),"activeOrders",activeOrders,"completedOrders",completedOrders);
 }
 private void log(long id,String state,String reason,long actor,String role){
  db.update("INSERT INTO order_status_logs(order_id,status,reason,actor_id,actor_role) VALUES(?,?,?,?,?)",id,state,reason,actor,role);
 }
 @Transactional(isolation=Isolation.READ_COMMITTED) public Map<String,Object> pay(long user,long id){
  if(!demo)throw new ApiError(404,"模拟支付未开启");
  var rows=db.queryForList("SELECT * FROM orders WHERE id=? AND user_id=? FOR UPDATE",id,user);
  if(rows.isEmpty())throw new ApiError(404,"订单不存在");var row=rows.get(0);
  if("SIMULATED".equals(row.get("payment_mode")))return business.detail(user,id);
  if(!"PENDING_PAYMENT".equals(row.get("status")))throw new ApiError(409,"当前订单不能支付");
  if(!((Timestamp)row.get("expires_at")).toInstant().isAfter(Instant.now()))throw new ApiError(409,"支付期限已过，请刷新订单");
  String paidState=row.get("reservation_prep_at")!=null&&((Timestamp)row.get("reservation_prep_at")).toInstant().isAfter(Instant.now())?"RESERVED":"PAID";
  db.update("UPDATE orders SET status=?,payment_mode='SIMULATED',paid_at=CURRENT_TIMESTAMP(3) WHERE id=?",paidState,id);
  db.update("UPDATE inventory_reservations SET state='CONSUMED' WHERE order_id=? AND state='HELD'",id);
  log(id,paidState,"本地模拟支付成功，未发生真实扣款",user,"CUSTOMER");return business.detail(user,id);
 }
 public boolean demoEnabled(){return demo;}
 public record Reason(@NotBlank @Size(max=150)String reason){}
 @Transactional(isolation=Isolation.READ_COMMITTED) public Map<String,Object> transition(long user,long id,String action,String reason){
  shops(user);
  var rows=db.queryForList("SELECT * FROM orders WHERE id=? FOR UPDATE",id);
  if(rows.isEmpty())throw new ApiError(404,"订单不存在");var row=rows.get(0);access(user,((Number)row.get("shop_id")).longValue());
  String expected,target,column,message;
  switch(action){
   case "accept" -> {expected="PAID";target="ACCEPTED";column="accepted_at";message="商家已接单";}
   case "start-preparing" -> {expected="ACCEPTED";target="PREPARING";column="preparing_at";message="商家开始制作";}
   case "ready" -> {expected="PREPARING";target="READY";column="ready_at";message="商家已出餐，等待骑手取餐";}
   case "reject" -> {expected="PAID";target="REJECTED";column="rejected_at";message="商家拒单（仅模拟退款）："+reason;}
   default -> throw new ApiError(400,"不支持的订单操作");
  }
  String state=(String)row.get("status");
  if(state.equals(target))return detail(user,id); // Idempotent retry: no duplicate log or stock restoration.
  if(!state.equals(expected))throw new ApiError(409,"订单状态已变化或不允许此操作，请刷新");
  if(action.equals("reject")){
   if(reason==null||reason.isBlank()||reason.length()>150)throw new ApiError(400,"请填写150字以内拒单原因");
   if(!demo||!"SIMULATED".equals(row.get("payment_mode")))throw new ApiError(409,"仅支持模拟支付订单的演示拒单，真实退款尚未接入");
  }
  int changed=db.update("UPDATE orders SET status=?,"+column+"=CURRENT_TIMESTAMP(3) WHERE id=? AND status=?",target,id,expected);
  if(changed!=1)throw new ApiError(409,"订单状态已变化，请刷新");
  if(action.equals("reject")){
   reservation.release(id);
   db.update("UPDATE orders SET reject_reason=?,refund_status='SIMULATED_REFUNDED' WHERE id=?",reason.trim(),id);
   for(var stock:db.queryForList("SELECT * FROM inventory_reservations WHERE order_id=? ORDER BY sku_id",id))
    if(db.update("UPDATE inventory_reservations SET state='RELEASED' WHERE order_id=? AND sku_id=? AND state='CONSUMED'",id,stock.get("sku_id"))==1)
     db.update("UPDATE product_skus SET stock=stock+? WHERE id=?",stock.get("quantity"),stock.get("sku_id"));
  }
  log(id,target,message,user,"MERCHANT");return detail(user,id);
 }
 public List<Map<String,Object>> products(long user,long shop){
  access(user,shop);var products=db.queryForList("SELECT * FROM products WHERE shop_id=? ORDER BY id",shop);
  for(var p:products)p.put("skus",db.queryForList("SELECT * FROM product_skus WHERE product_id=? ORDER BY id",p.get("id")));return products;
 }
 public record Product(@NotBlank @Size(max=120)String name,@NotNull @DecimalMin("0.01") @DecimalMax("999999.99") @Digits(integer=6,fraction=2)BigDecimal price,boolean onSale){}
 @Transactional public void product(long user,long id,Product value){
  var rows=db.queryForList("SELECT shop_id FROM products WHERE id=?",id);if(rows.isEmpty())throw new ApiError(404,"商品不存在");
  access(user,((Number)rows.get(0).get("shop_id")).longValue());
  db.update("UPDATE products SET name=?,price=?,on_sale=? WHERE id=?",value.name.trim(),value.price,value.onSale,id);
 }
 public record Stock(@Min(0) @Max(1000000)int stock,@NotNull @Min(0)Integer expectedStock,@Min(1) @Max(999)int maxQuantity,boolean enabled){}
 @Transactional public void stock(long user,long id,Stock value){
  var rows=db.queryForList("SELECT p.shop_id FROM product_skus s JOIN products p ON p.id=s.product_id WHERE s.id=?",id);if(rows.isEmpty())throw new ApiError(404,"规格不存在");
  access(user,((Number)rows.get(0).get("shop_id")).longValue());
  if(db.update("UPDATE product_skus SET stock=?,max_quantity=?,enabled=? WHERE id=? AND stock=?",value.stock,value.maxQuantity,value.enabled,id,value.expectedStock)!=1)
   throw new ApiError(409,"库存已被订单更新，请刷新商品后重新编辑");
 }
 public record Settings(@NotBlank @Pattern(regexp="OPEN|REST|PAUSED")String operatingStatus,
  @NotBlank @Pattern(regexp="([01][0-9]|2[0-3]):[0-5][0-9]")String openTime,
  @NotBlank @Pattern(regexp="([01][0-9]|2[0-3]):[0-5][0-9]")String closeTime,
  @NotNull @DecimalMin("0") @DecimalMax("9999.99") @Digits(integer=4,fraction=2)BigDecimal offerPrice,
  @NotNull @DecimalMin("0") @DecimalMax("9999.99") @Digits(integer=4,fraction=2)BigDecimal deliveryFee){}
 @Transactional public void settings(long user,long shop,Settings value){
  access(user,shop);LocalTime.parse(value.openTime);LocalTime.parse(value.closeTime);
  db.update("UPDATE shops SET operating_status=?,open_time=?,close_time=?,offer_price=?,delivery_fee=? WHERE id=?",value.operatingStatus,value.openTime,value.closeTime,value.offerPrice,value.deliveryFee,shop);
 }
}
