package com.example.takeaway;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.jdbc.core.JdbcTemplate;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.constraints.*;
import jakarta.validation.Valid;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;

@Service public class Business {
 private final JdbcTemplate db;private final ObjectMapper json;private final Commerce commerce;private final Reservation reservation;
 public Business(JdbcTemplate db,ObjectMapper json,Commerce commerce,Reservation reservation){this.db=db;this.json=json;this.commerce=commerce;this.reservation=reservation;}
 public record Address(@NotBlank @Size(max=80) String contactName,@Pattern(regexp="^1[3-9]\\d{9}$") @NotNull String phone,@NotBlank @Size(max=120) String region,@NotBlank @Size(max=240) String detail,@NotNull @Size(max=40) String label,boolean isDefault,@DecimalMin("-90") @DecimalMax("90") Double latitude,@DecimalMin("-180") @DecimalMax("180") Double longitude){}
 public record Item(@Positive long productId,@Min(1) @Max(999) int quantity,Long skuId,@Size(max=10) List<Long> optionIds){}
 public record Preview(@Positive long shopId,@Positive long addressId,@NotEmpty @Size(max=100) List<@Valid Item> items,@Size(max=64) String reservationStart,Long couponId){}
 public record Create(@Positive long shopId,@Positive long addressId,@NotEmpty @Size(max=100) List<@Valid Item> items,@NotNull @Size(max=300) String remark,@NotBlank @Pattern(regexp="[a-zA-Z0-9_-]{8,64}") String requestId,@NotBlank String quoteId,@Size(max=64) String reservationStart,Long couponId){}
 private void lockUser(long user){db.queryForObject("SELECT id FROM users WHERE id=? FOR UPDATE",Long.class,user);}
 private Map<String,Object> address(long user,long id){var rows=db.queryForList("SELECT * FROM user_addresses WHERE id=? AND user_id=?",id,user);if(rows.isEmpty())throw new ApiError(404,"地址不存在");return rows.get(0);}
 private Map<String,Object> addressView(Map<String,Object> row){Map<String,Object> out=new LinkedHashMap<>(Map.of("id",row.get("id"),"contactName",row.get("contact_name"),"phone",row.get("phone"),"region",row.get("region"),"detail",row.get("detail"),"label",row.get("label"),"isDefault",row.get("is_default")));out.put("latitude",row.get("latitude"));out.put("longitude",row.get("longitude"));return out;}
 public List<Map<String,Object>> addresses(long user){return db.queryForList("SELECT * FROM user_addresses WHERE user_id=? ORDER BY is_default DESC,id",user).stream().map(this::addressView).toList();}
 @Transactional public Map<String,Object> saveAddress(long user,Long id,Address data){
  if((data.latitude==null)!=(data.longitude==null))throw new ApiError(400,"经纬度必须同时填写");
  lockUser(user);if(id!=null)address(user,id);
  boolean first=db.queryForObject("SELECT COUNT(*) FROM user_addresses WHERE user_id=?",Integer.class,user)==0;
  if(data.isDefault||first)db.update("UPDATE user_addresses SET is_default=FALSE WHERE user_id=?",user);
  if(id==null){db.update("INSERT INTO user_addresses(user_id,contact_name,phone,region,detail,label,is_default) VALUES(?,?,?,?,?,?,?)",user,data.contactName.trim(),data.phone,data.region.trim(),data.detail.trim(),data.label.trim(),data.isDefault||first);id=db.queryForObject("SELECT LAST_INSERT_ID()",Long.class);}
  else db.update("UPDATE user_addresses SET contact_name=?,phone=?,region=?,detail=?,label=?,is_default=? WHERE id=? AND user_id=?",data.contactName.trim(),data.phone,data.region.trim(),data.detail.trim(),data.label.trim(),data.isDefault,id,user);
  db.update("UPDATE user_addresses SET latitude=?,longitude=? WHERE id=?",data.latitude,data.longitude,id);
  ensureDefault(user);return addressView(address(user,id));
 }
 private void ensureDefault(long user){if(db.queryForObject("SELECT COUNT(*) FROM user_addresses WHERE user_id=? AND is_default=TRUE",Integer.class,user)==0){var ids=db.queryForList("SELECT id FROM user_addresses WHERE user_id=? ORDER BY id LIMIT 1",user);if(!ids.isEmpty())db.update("UPDATE user_addresses SET is_default=TRUE WHERE id=?",ids.get(0).get("id"));}}
 @Transactional public void deleteAddress(long user,long id){lockUser(user);address(user,id);db.update("DELETE FROM user_addresses WHERE id=? AND user_id=?",id,user);ensureDefault(user);}
 @Transactional public void defaultAddress(long user,long id){lockUser(user);address(user,id);db.update("UPDATE user_addresses SET is_default=FALSE WHERE user_id=?",user);db.update("UPDATE user_addresses SET is_default=TRUE WHERE id=? AND user_id=?",id,user);}
 @Transactional public Map<String,Object> create(long user,Create request){
  lockUser(user); // Serializes same-user retries; UNIQUE(user_id,request_id) is the final DB guarantee.
  String fingerprint;try{fingerprint=Identity.hash(json.writeValueAsString(request));}catch(Exception e){throw new IllegalArgumentException(e);}
  var existing=db.queryForList("SELECT id,payload_hash FROM orders WHERE user_id=? AND request_id=?",user,request.requestId);
  if(!existing.isEmpty()){
   if(!fingerprint.equals(existing.get(0).get("payload_hash")))throw new ApiError(409,"同一请求标识不能用于不同订单内容");
   return detail(user,((Number)existing.get(0).get("id")).longValue());
  }
  Commerce.Evaluation value=commerce.verify(user,request);
  var shop=db.queryForList("SELECT * FROM shops WHERE id=?",request.shopId).get(0);
  var addr=address(user,request.addressId);
  BigDecimal subtotal=value.subtotal(),fee=value.deliveryFee(),total=value.total();
  String no="MT"+UUID.randomUUID().toString().replace("-","").toUpperCase(Locale.ROOT);
  String pickupCode=String.format(Locale.ROOT,"%06d",new java.security.SecureRandom().nextInt(1000000));
  db.update("INSERT INTO orders(order_no,user_id,shop_id,shop_name,status,request_id,payload_hash,contact_name,address,phone,remark,subtotal,delivery_fee,total,expires_at,pickup_code) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",no,user,request.shopId,shop.get("name"),"PENDING_PAYMENT",request.requestId,fingerprint,addr.get("contact_name"),addr.get("region")+" "+addr.get("detail"),addr.get("phone"),request.remark,subtotal,fee,total,java.sql.Timestamp.from(Instant.now().plusSeconds(900)),pickupCode);
  long id=db.queryForObject("SELECT LAST_INSERT_ID()",Long.class);
  db.update("UPDATE orders SET destination_latitude=?,destination_longitude=? WHERE id=?",addr.get("latitude"),addr.get("longitude"),id);
  db.update("UPDATE orders SET packaging_fee=?,discount=?,coupon_discount=?,coupon_id=? WHERE id=?",value.packagingFee(),value.discount(),value.couponDiscount(),request.couponId(),id);
  for(var line:value.lines())db.update("INSERT INTO order_items(order_id,product_id,product_name,price,quantity,line_total,image_url,sku_id,selection_text,option_ids) VALUES(?,?,?,?,?,?,?,?,?,?)",id,line.productId(),line.name(),line.price(),line.quantity(),line.amount(),line.image(),line.skuId(),line.selection(),line.optionIds().toString());
  reservation.hold(id,request.shopId,reservation.validate(shop,request.reservationStart),shop);
  commerce.reserve(id,value);
  if(request.couponId()!=null)db.update("UPDATE user_coupons SET status='USED',used_at=CURRENT_TIMESTAMP(3) WHERE id=? AND user_id=? AND status='UNUSED'",request.couponId(),user);
  db.update("INSERT INTO order_status_logs(order_id,status,reason,actor_id,actor_role) VALUES(?,?,?,?,?)",id,"PENDING_PAYMENT","订单创建",user,"CUSTOMER");return detail(user,id);
 }
 private Map<String,Object> orderRow(long user,long id){var rows=db.queryForList("SELECT * FROM orders WHERE id=? AND user_id=?",id,user);if(rows.isEmpty())throw new ApiError(404,"订单不存在");return rows.get(0);}
 private String time(Object timestamp){return ((java.sql.Timestamp)timestamp).toInstant().atZone(java.time.ZoneId.of("Asia/Shanghai")).format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));}
 private Map<String,Object> view(Map<String,Object> row){
  Map<String,Object> out=new LinkedHashMap<>();String[][] keys={{"orderId","id"},{"orderNo","order_no"},{"shopId","shop_id"},{"shopName","shop_name"},{"status","status"},{"requestId","request_id"},{"contactName","contact_name"},{"address","address"},{"phone","phone"},{"remark","remark"},{"createdAt","created_at"},{"expiresAt","expires_at"}};
  for(String[] key:keys)out.put(key[0],row.get(key[1]) instanceof java.sql.Timestamp ? time(row.get(key[1])) : String.valueOf(row.get(key[1])));
  for(String[] key:new String[][]{{"subtotal","subtotal"},{"packagingFee","packaging_fee"},{"deliveryFee","delivery_fee"},{"discount","discount"},{"total","total"}})out.put(key[0],((BigDecimal)row.get(key[1])).toPlainString());
  for(String[] key:new String[][]{{"paymentMode","payment_mode"},{"refundStatus","refund_status"},{"rejectReason","reject_reason"},{"paidAt","paid_at"},{"acceptedAt","accepted_at"},{"preparingAt","preparing_at"},{"readyAt","ready_at"},{"rejectedAt","rejected_at"},{"completedAt","completed_at"},{"pickupCode","pickup_code"},{"receiptConfirmed","receipt_confirmed"},{"couponDiscount","coupon_discount"},{"reservationStart","reservation_start"},{"reservationEnd","reservation_end"},{"reservationPrepAt","reservation_prep_at"},{"reservationCancelUntil","reservation_cancel_until"}}){Object v=row.get(key[1]);out.put(key[0],v instanceof java.sql.Timestamp?time(v):v==null?"":String.valueOf(v));}
  return out;
 }
 private Map<String,Object> attachSummary(Map<String,Object> out,Map<String,Object> row){
  List<Map<String,Object>> items=new ArrayList<>();
  for(var it:db.queryForList("SELECT product_name,quantity,image_url FROM order_items WHERE order_id=? ORDER BY id",row.get("id"))){
   Map<String,Object> line=new LinkedHashMap<>();line.put("name",it.get("product_name"));line.put("quantity",it.get("quantity"));line.put("imageUrl",it.get("image_url"));items.add(line);
  }
  out.put("items",items);return out;
 }
 public Map<String,Object> detail(long user,long id){
  var out=view(orderRow(user,id));List<Map<String,Object>> items=new ArrayList<>();
  for(var row:db.queryForList("SELECT * FROM order_items WHERE order_id=? ORDER BY id",id)){Map<String,Object> line=new LinkedHashMap<>();line.put("productId",row.get("product_id"));line.put("name",row.get("product_name"));line.put("quantity",row.get("quantity"));line.put("price",((BigDecimal)row.get("price")).toPlainString());line.put("lineTotal",((BigDecimal)row.get("line_total")).toPlainString());line.put("imageUrl",row.get("image_url"));line.put("skuId",row.get("sku_id"));line.put("selectionText",row.get("selection_text"));line.put("optionIds",row.get("option_ids"));items.add(line);}
  out.put("items",items);
  List<Map<String,Object>> logs=new ArrayList<>();
  for(var log:db.queryForList("SELECT status,reason,created_at,actor_id,actor_role FROM order_status_logs WHERE order_id=? ORDER BY id",id))logs.add(Map.of("status",log.get("status"),"reason",log.get("reason"),"createdAt",time(log.get("created_at")),"actorRole",log.get("actor_role"),"actorId",String.valueOf(log.get("actor_id"))));
  out.put("logs",logs);return out;
 }
 public Map<String,Object> byRequest(long user,String requestId){var rows=db.queryForList("SELECT id FROM orders WHERE user_id=? AND request_id=?",user,requestId);if(rows.isEmpty())throw new ApiError(404,"尚未查询到该请求的订单");return detail(user,((Number)rows.get(0).get("id")).longValue());}
 public Map<String,Object> list(long user,String filter,int page,int size){
  if(page<0||size<1||size>50)throw new ApiError(400,"分页参数错误");
  List<String> statuses=switch(filter){case "ALL"->List.of();case "ACTIVE"->List.of("RESERVED","PAID","ACCEPTED","PREPARING","READY","DELIVERING");case "FINISHED"->List.of("COMPLETED","CANCELLED","CLOSED","REJECTED");case "PENDING_PAYMENT","CANCELLED","CLOSED"->List.of(filter);default->throw new ApiError(400,"状态筛选无效");};
  String clause=statuses.isEmpty()?"":" AND status IN ("+String.join(",",Collections.nCopies(statuses.size(),"?"))+")";
  List<Object> args=new ArrayList<>();args.add(user);args.addAll(statuses);
  long count=db.queryForObject("SELECT COUNT(*) FROM orders WHERE user_id=?"+clause,Long.class,args.toArray());
  args.add(size);args.add((long)page*size);
  var rows=db.queryForList("SELECT * FROM orders WHERE user_id=?"+clause+" ORDER BY id DESC LIMIT ? OFFSET ?",args.toArray());
  return Map.of("items",rows.stream().map(row->attachSummary(view(row),row)).toList(),"total",count,"page",page,"size",size);
 }
 @Transactional public Map<String,Object> cancel(long user,long id){
  lockUser(user);var row=orderRow(user,id);String status=(String)row.get("status");
  if("CANCELLED".equals(status))return detail(user,id);
  if("RESERVED".equals(status)){
   if(!"SIMULATED".equals(row.get("payment_mode")))throw new ApiError(409,"真实退款尚未接入");
   if(row.get("reservation_cancel_until")==null||!((java.sql.Timestamp)row.get("reservation_cancel_until")).toInstant().isAfter(Instant.now())||row.get("reservation_prep_at")==null||!((java.sql.Timestamp)row.get("reservation_prep_at")).toInstant().isAfter(Instant.now()))throw new ApiError(409,"已超过预约取消时间或已到计划备餐时间");
   if(db.update("UPDATE orders SET status='CANCELLED',refund_status='SIMULATED_REFUNDED' WHERE id=? AND user_id=? AND status='RESERVED' AND reservation_cancel_until>CURRENT_TIMESTAMP(3) AND reservation_prep_at>CURRENT_TIMESTAMP(3)",id,user)!=1)throw new ApiError(409,"订单状态已更新，请刷新");
   reservation.release(id);for(var stock:db.queryForList("SELECT * FROM inventory_reservations WHERE order_id=? ORDER BY sku_id",id))if(db.update("UPDATE inventory_reservations SET state='RELEASED' WHERE order_id=? AND sku_id=? AND state='CONSUMED'",id,stock.get("sku_id"))==1)db.update("UPDATE product_skus SET stock=stock+? WHERE id=?",stock.get("quantity"),stock.get("sku_id"));
   db.update("INSERT INTO order_status_logs(order_id,status,reason,actor_id,actor_role) VALUES(?,'CANCELLED','预约取消，模拟退款，未发生实际资金退回',?,'CUSTOMER')",id,user);return detail(user,id);
  }
  if(!"PENDING_PAYMENT".equals(status))throw new ApiError(409,"当前状态不能取消订单");
  int updated=db.update("UPDATE orders SET status='CANCELLED' WHERE id=? AND user_id=? AND status='PENDING_PAYMENT'",id,user);
  if(updated!=1)throw new ApiError(409,"订单状态已更新，请刷新");
  commerce.release(id);reservation.release(id);
  db.update("INSERT INTO order_status_logs(order_id,status,reason,actor_id,actor_role) VALUES(?,?,?,?,?)",id,"CANCELLED","用户取消",user,"CUSTOMER");return detail(user,id);
 }
 @Transactional public Map<String,Object> confirmReceipt(long user,long id){
  lockUser(user);var row=orderRow(user,id);String status=(String)row.get("status");
  if("COMPLETED".equals(status))return detail(user,id);
  if(!"DELIVERING".equals(status))throw new ApiError(409,"当前状态不能确认收货");
  if(db.update("UPDATE orders SET status='COMPLETED',completed_at=COALESCE(completed_at,CURRENT_TIMESTAMP(3)),receipt_confirmed=TRUE WHERE id=? AND user_id=? AND status='DELIVERING'",id,user)!=1)throw new ApiError(409,"订单状态已更新，请刷新");
  db.update("INSERT INTO order_status_logs(order_id,status,reason,actor_id,actor_role) VALUES(?,?,?,?,?)",id,"COMPLETED","用户确认收货",user,"CUSTOMER");return detail(user,id);
 }
 @Scheduled(fixedDelay=30000) @Transactional public void expire(){
  var rows=db.queryForList("SELECT id FROM orders WHERE status='PENDING_PAYMENT' AND expires_at<=CURRENT_TIMESTAMP");
  for(var row:rows){long id=((Number)row.get("id")).longValue();if(db.update("UPDATE orders SET status='CLOSED' WHERE id=? AND status='PENDING_PAYMENT' AND expires_at<=CURRENT_TIMESTAMP",id)==1){commerce.release(id);reservation.release(id);db.update("INSERT INTO order_status_logs(order_id,status,reason) VALUES(?,?,?)",id,"CLOSED","待支付超过15分钟");}}
 }
}
