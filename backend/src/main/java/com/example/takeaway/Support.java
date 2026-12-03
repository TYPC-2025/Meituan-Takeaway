package com.example.takeaway;

import java.util.*;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.io.*;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.constraints.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.scheduling.annotation.Scheduled;

@Service
public class Support {
 private final JdbcTemplate db;private final ObjectMapper json;private final Merchant merchant;private volatile boolean ready;
 public Support(JdbcTemplate db,ObjectMapper json,Merchant merchant){this.db=db;this.json=json;this.merchant=merchant;}
 @org.springframework.context.event.EventListener(org.springframework.boot.context.event.ApplicationReadyEvent.class) public void ready(){ready=true;}
 private long n(Object v){return ((Number)v).longValue();}
 public void role(long user,String role){if(role.equals("admin")){if(db.queryForObject("SELECT COUNT(*) FROM support_admins WHERE user_id=?",Integer.class,user)==0)throw new ApiError(403,"需要售后管理员权限");}else if(role.equals("merchant"))merchant.shops(user);else if(!role.equals("customer"))throw new ApiError(400,"身份无效");}
 private boolean ownsShop(long user,long shop){return db.queryForObject("SELECT COUNT(*) FROM merchant_members WHERE user_id=? AND shop_id=?",Integer.class,user,shop)>0;}
 private Map<String,Object> order(long id){var rows=db.queryForList("SELECT * FROM orders WHERE id=? FOR UPDATE",id);if(rows.isEmpty())throw new ApiError(404,"订单不存在");return rows.get(0);}
 private Map<String,Object> caseRow(long id){var rows=db.queryForList("SELECT * FROM aftersales WHERE id=?",id);if(rows.isEmpty())throw new ApiError(404,"售后不存在");return rows.get(0);}
 private void access(long user,String role,Map<String,Object> c){role(user,role);if(role.equals("customer")&&n(c.get("user_id"))!=user||role.equals("merchant")&&!ownsShop(user,n(c.get("shop_id"))))throw new ApiError(404,"售后不存在");}
 private String encode(Object value){try{return json.writeValueAsString(value);}catch(Exception e){throw new IllegalArgumentException(e);}}
 private List<String> images(String value){try{return json.readValue(value,json.getTypeFactory().constructCollectionType(List.class,String.class));}catch(Exception e){throw new IllegalStateException(e);}}
 private void validateImages(long user,List<String> ids){if(ids==null||ids.size()>3||new HashSet<>(ids).size()!=ids.size())throw new ApiError(400,"最多选择3张不同图片");for(String id:ids)if(db.queryForObject("SELECT COUNT(*) FROM support_images WHERE id=? AND user_id=?",Integer.class,id,user)==0)throw new ApiError(404,"图片不存在或不属于本人");}
 private void log(long id,String status,String reason,Long actor,String role){db.update("INSERT INTO support_logs(case_id,status,reason,actor_id,actor_role) VALUES(?,?,?,?,?)",id,status,reason,actor,role);}
 private Map<String,Object> clean(Map<String,Object> row){Map<String,Object> out=new LinkedHashMap<>();row.forEach((k,v)->out.put(k,v instanceof BigDecimal?((BigDecimal)v).toPlainString():v));out.remove("payload_hash");if(out.containsKey("images"))out.put("images",images((String)out.get("images")));return out;}
 private Map<String,Object> view(Map<String,Object> c){var out=clean(c);out.put("logs",db.queryForList("SELECT status,reason,actor_id,actor_role,created_at FROM support_logs WHERE case_id=? ORDER BY id",c.get("id")));out.put("refunds",db.queryForList("SELECT * FROM refund_records WHERE case_id=?",c.get("id")).stream().map(this::clean).toList());return out;}
 private BigDecimal refunded(long order){return db.queryForObject("SELECT COALESCE(SUM(amount),0) FROM refund_records WHERE order_id=? AND status='SUCCEEDED'",BigDecimal.class,order);}
 private BigDecimal available(Map<String,Object> o){if("SIMULATED_REFUNDED".equals(o.get("refund_status")))return BigDecimal.ZERO.setScale(2);return ((BigDecimal)o.get("total")).subtract(refunded(n(o.get("id")))).setScale(2);}
 private void completed(Map<String,Object> o,int days){if(!"COMPLETED".equals(o.get("status"))||o.get("completed_at")==null)throw new ApiError(409,"仅已完成订单可以申请此操作");if(((Timestamp)o.get("completed_at")).toInstant().isBefore(Instant.now().minusSeconds(days*86400L)))throw new ApiError(409,"已超过"+days+"天操作期限");}
 public record Apply(@NotBlank @Pattern(regexp="QUALITY|MISSING|WRONG|OTHER")String type,@NotNull @DecimalMin("0.01") @Digits(integer=8,fraction=2)BigDecimal amount,@NotBlank @Size(max=1000)String reason,@NotNull @Size(max=3)List<@NotBlank String> images,@NotBlank @Pattern(regexp="[a-zA-Z0-9_-]{8,64}")String requestId){}
 @Transactional(isolation=Isolation.READ_COMMITTED) public Object apply(long user,long orderId,Apply data){
  db.queryForObject("SELECT id FROM users WHERE id=? FOR UPDATE",Long.class,user);var o=order(orderId);if(n(o.get("user_id"))!=user)throw new ApiError(404,"订单不存在");
  String hash=Identity.hash(encode(List.of(orderId,data)));var old=db.queryForList("SELECT * FROM aftersales WHERE user_id=? AND request_id=?",user,data.requestId);
  if(!old.isEmpty()){if(!hash.equals(old.get(0).get("payload_hash")))throw new ApiError(409,"同一请求标识不能提交不同申请");return view(old.get(0));}
  completed(o,7);validateImages(user,data.images);
  if(data.amount.compareTo(available(o))>0)throw new ApiError(409,"申请金额超过剩余可退金额");
  if(db.queryForObject("SELECT COUNT(*) FROM aftersales WHERE order_id=? AND status IN ('PENDING','DISPUTED','APPROVED','PROCESSING','FAILED')",Integer.class,orderId)>0)throw new ApiError(409,"已有进行中的售后，请先完成处理");
  db.update("INSERT INTO aftersales(order_id,user_id,shop_id,type,amount,reason,images,request_id,payload_hash) VALUES(?,?,?,?,?,?,?,?,?)",orderId,user,o.get("shop_id"),data.type,data.amount,data.reason.trim(),encode(data.images),data.requestId,hash);
  long id=db.queryForObject("SELECT LAST_INSERT_ID()",Long.class);log(id,"PENDING","用户提交售后",user,"CUSTOMER");return view(caseRow(id));
 }
 @Transactional(isolation=Isolation.READ_COMMITTED) public Object customerOrder(long user,long id){var o=order(id);if(n(o.get("user_id"))!=user)throw new ApiError(404,"订单不存在");Map<String,Object> out=new LinkedHashMap<>();out.put("order",clean(o));out.put("available",available(o).toPlainString());out.put("refunded",refunded(id).toPlainString());out.put("cases",db.queryForList("SELECT * FROM aftersales WHERE order_id=? ORDER BY id DESC",id).stream().map(this::view).toList());out.put("reviews",db.queryForList("SELECT * FROM reviews WHERE order_id=?",id).stream().map(this::clean).toList());out.put("items",db.queryForList("SELECT product_name,selection_text,quantity,line_total FROM order_items WHERE order_id=?",id).stream().map(this::clean).toList());out.put("demoRefund",merchant.demoEnabled());return out;}
 public Object orders(long user,int page){if(page<0)throw new ApiError(400,"分页参数错误");return Map.of("items",db.queryForList("SELECT id,order_no,shop_name,status,total,completed_at FROM orders WHERE user_id=? ORDER BY id DESC LIMIT 20 OFFSET ?",user,(long)page*20).stream().map(this::clean).toList(),"total",db.queryForObject("SELECT COUNT(*) FROM orders WHERE user_id=?",Long.class,user));}
 public Object list(long user,String role,int page){role(user,role);if(page<0)throw new ApiError(400,"分页参数错误");String where=role.equals("admin")?"1=1":role.equals("merchant")?"a.shop_id IN (SELECT shop_id FROM merchant_members WHERE user_id=?)":"a.user_id=?";List<Object> args=new ArrayList<>();if(!role.equals("admin"))args.add(user);long count=db.queryForObject("SELECT COUNT(*) FROM aftersales a WHERE "+where,Long.class,args.toArray());args.add((long)page*20);return Map.of("items",db.queryForList("SELECT a.*,o.order_no,o.shop_name FROM aftersales a JOIN orders o ON o.id=a.order_id WHERE "+where+" ORDER BY a.id DESC LIMIT 20 OFFSET ?",args.toArray()).stream().map(this::view).toList(),"total",count);}
 public record Decision(boolean approve,@NotBlank @Size(max=1000)String reason){}
 @Transactional(isolation=Isolation.READ_COMMITTED) public Object decide(long user,String role,long id,Decision data){
  var initial=caseRow(id);access(user,role,initial);if(role.equals("customer"))throw new ApiError(403,"用户不能审核售后");var o=order(n(initial.get("order_id")));var c=caseRow(id);String state=(String)c.get("status"),target=data.approve?"APPROVED":"REJECTED";
  if(state.equals(target))return view(c);
  if(!state.equals("PENDING")&&!(role.equals("admin")&&state.equals("DISPUTED")))throw new ApiError(409,"当前申请不能审核或仲裁");
  if(data.approve&&((BigDecimal)c.get("amount")).compareTo(available(o))>0)throw new ApiError(409,"可退金额已变化");
  db.update("UPDATE aftersales SET status=?,decision_reason=?,updated_at=CURRENT_TIMESTAMP(3) WHERE id=?",target,data.reason.trim(),id);log(id,target,data.reason.trim(),user,role.toUpperCase());return view(caseRow(id));
 }
 public record Reason(@NotBlank @Size(max=1000)String reason){}
 @Transactional(isolation=Isolation.READ_COMMITTED) public Object appeal(long user,long id,Reason reason){var initial=caseRow(id);access(user,"customer",initial);order(n(initial.get("order_id")));var c=caseRow(id);if(c.get("status").equals("DISPUTED"))return view(c);if(!c.get("status").equals("REJECTED"))throw new ApiError(409,"仅已拒绝申请可以申诉");if(((Timestamp)c.get("updated_at")).toInstant().isBefore(Instant.now().minusSeconds(7*86400)))throw new ApiError(409,"已超过拒绝后7天申诉期");if(db.queryForObject("SELECT COUNT(*) FROM support_logs WHERE case_id=? AND status='DISPUTED'",Integer.class,id)>0)throw new ApiError(409,"本申请已仲裁，不能重复申诉");if(db.queryForObject("SELECT COUNT(*) FROM aftersales WHERE order_id=? AND id<>? AND status IN ('PENDING','DISPUTED','APPROVED','PROCESSING','FAILED')",Integer.class,c.get("order_id"),id)>0)throw new ApiError(409,"已有其他进行中的申请");db.update("UPDATE aftersales SET status='DISPUTED',updated_at=CURRENT_TIMESTAMP(3) WHERE id=?",id);log(id,"DISPUTED",reason.reason.trim(),user,"CUSTOMER");return view(caseRow(id));}
 public record Execute(boolean simulateFailure){}
 @Transactional(isolation=Isolation.READ_COMMITTED) public Object execute(long user,String role,long id,Execute data){
  var initial=caseRow(id);access(user,role,initial);if(role.equals("customer"))throw new ApiError(403,"用户不能执行退款");if(!merchant.demoEnabled())throw new ApiError(409,"真实退款渠道尚未接入，当前不能退款");
  var o=order(n(initial.get("order_id")));var c=caseRow(id);String state=(String)c.get("status");if(state.equals("SUCCEEDED")||state.equals("PROCESSING"))return view(c);
  if(!Set.of("APPROVED","FAILED").contains(state))throw new ApiError(409,"仅已同意或失败的申请可执行退款");
  if(!"SIMULATED".equals(o.get("payment_mode")))throw new ApiError(409,"只支持本地模拟支付订单退款");
  if(((BigDecimal)c.get("amount")).compareTo(available(o))>0)throw new ApiError(409,"退款金额超过剩余可退金额");
  db.update("INSERT INTO refund_records(case_id,order_id,amount,status,simulate_failure) VALUES(?,?,?,'PROCESSING',?) ON DUPLICATE KEY UPDATE status='PROCESSING',simulate_failure=?,attempt=attempt+1,updated_at=CURRENT_TIMESTAMP(3)",id,o.get("id"),c.get("amount"),data.simulateFailure,data.simulateFailure);
  db.update("UPDATE aftersales SET status='PROCESSING',updated_at=CURRENT_TIMESTAMP(3) WHERE id=?",id);log(id,"PROCESSING","模拟退款已提交，等待模拟渠道结果；未发生真实资金退回",user,role.toUpperCase());return view(caseRow(id));
 }
 @Scheduled(fixedDelay=2000) @Transactional(isolation=Isolation.READ_COMMITTED) public void settle(){
  if(!ready||!merchant.demoEnabled())return;
  for(var pending:db.queryForList("SELECT r.* FROM refund_records r WHERE r.status='PROCESSING' AND r.updated_at<DATE_SUB(NOW(3),INTERVAL 3 SECOND) ORDER BY order_id,id")){
   var o=order(n(pending.get("order_id")));var rows=db.queryForList("SELECT * FROM refund_records WHERE id=? AND status='PROCESSING' AND updated_at<DATE_SUB(NOW(3),INTERVAL 3 SECOND)",pending.get("id"));if(rows.isEmpty())continue;var refund=rows.get(0);
   boolean fail=Boolean.TRUE.equals(refund.get("simulate_failure"))||((BigDecimal)refund.get("amount")).compareTo(available(o))>0;
   String status=fail?"FAILED":"SUCCEEDED";db.update("UPDATE refund_records SET status=?,updated_at=CURRENT_TIMESTAMP(3) WHERE id=?",status,refund.get("id"));db.update("UPDATE aftersales SET status=?,updated_at=CURRENT_TIMESTAMP(3) WHERE id=?",status,refund.get("case_id"));
   if(!fail){BigDecimal sum=refunded(n(o.get("id")));db.update("UPDATE orders SET refund_status=? WHERE id=?",sum.compareTo((BigDecimal)o.get("total"))>=0?"SIMULATED_REFUNDED":"SIMULATED_PARTIAL",o.get("id"));}
   log(n(refund.get("case_id")),status,fail?"模拟渠道退款失败，可修正后重试；未真实退钱":"模拟退款成功；未发生真实资金退回，不恢复已出餐库存",null,"SIMULATOR");
  }
 }
 public record Review(@Min(1) @Max(5)int rating,@NotBlank @Size(max=1000)String content,@NotNull @Size(max=3)List<@NotBlank String> images,@NotBlank @Pattern(regexp="[a-zA-Z0-9_-]{8,64}")String requestId){}
 @Transactional(isolation=Isolation.READ_COMMITTED) public Object review(long user,long orderId,Review data){db.queryForObject("SELECT id FROM users WHERE id=? FOR UPDATE",Long.class,user);var o=order(orderId);if(n(o.get("user_id"))!=user)throw new ApiError(404,"订单不存在");String hash=Identity.hash(encode(List.of(orderId,data)));var old=db.queryForList("SELECT * FROM reviews WHERE user_id=? AND request_id=?",user,data.requestId);if(!old.isEmpty()){if(!hash.equals(old.get(0).get("payload_hash")))throw new ApiError(409,"同一标识不能提交不同评价");return clean(old.get(0));}completed(o,15);validateImages(user,data.images);if(db.queryForObject("SELECT COUNT(*) FROM reviews WHERE order_id=?",Integer.class,orderId)>0)throw new ApiError(409,"该订单已评价");db.update("INSERT INTO reviews(order_id,user_id,shop_id,rating,content,images,request_id,payload_hash) VALUES(?,?,?,?,?,?,?,?)",orderId,user,o.get("shop_id"),data.rating,data.content.trim(),encode(data.images),data.requestId,hash);return clean(db.queryForList("SELECT * FROM reviews WHERE order_id=?",orderId).get(0));}
 public Object reviews(long user,String role,Long shop,int page){role(user,role);if(page<0)throw new ApiError(400,"分页参数错误");String where;List<Object> args=new ArrayList<>();if(shop!=null){where="shop_id=?";args.add(shop);}else if(role.equals("merchant")){where="shop_id IN (SELECT shop_id FROM merchant_members WHERE user_id=?)";args.add(user);}else{where="user_id=?";args.add(user);}long total=db.queryForObject("SELECT COUNT(*) FROM reviews WHERE "+where,Long.class,args.toArray());args.add((long)page*20);var rows=db.queryForList("SELECT id,shop_id,rating,content,images,reply,created_at,replied_at"+(shop==null?",order_id":"")+" FROM reviews WHERE "+where+" ORDER BY id DESC LIMIT 20 OFFSET ?",args.toArray());return Map.of("items",rows.stream().map(this::clean).toList(),"total",total);}
 @Transactional public Object reply(long user,long id,Reason data){role(user,"merchant");var rows=db.queryForList("SELECT * FROM reviews WHERE id=? FOR UPDATE",id);if(rows.isEmpty()||!ownsShop(user,n(rows.get(0).get("shop_id"))))throw new ApiError(404,"评价不存在");var row=rows.get(0);if(!((String)row.get("reply")).isEmpty()){if(row.get("reply").equals(data.reason.trim()))return clean(row);throw new ApiError(409,"本期仅支持一次商家回复");}db.update("UPDATE reviews SET reply=?,replied_at=CURRENT_TIMESTAMP(3) WHERE id=?",data.reason.trim(),id);return clean(db.queryForList("SELECT * FROM reviews WHERE id=?",id).get(0));}
 public record Upload(@NotBlank @Size(max=2800000)String data){}
 public Object upload(long user,Upload data){try{
  byte[] raw=Base64.getDecoder().decode(data.data);if(raw.length>2*1024*1024)throw new ApiError(400,"图片不能超过2MB");
  try(var stream=ImageIO.createImageInputStream(new ByteArrayInputStream(raw))){var readers=ImageIO.getImageReaders(stream);if(!readers.hasNext())throw new ApiError(400,"仅支持JPEG或PNG图片");var reader=readers.next();try{reader.setInput(stream);String format=reader.getFormatName();if(!format.equalsIgnoreCase("JPEG")&&!format.equalsIgnoreCase("PNG"))throw new ApiError(400,"仅支持JPEG或PNG图片");int w=reader.getWidth(0),h=reader.getHeight(0);if(w>2048||h>2048||w<1||h<1)throw new ApiError(400,"图片长宽不能超过2048像素");BufferedImage image=reader.read(0);ByteArrayOutputStream bytes=new ByteArrayOutputStream();ImageIO.write(image,"png",bytes);if(bytes.size()>4*1024*1024)throw new ApiError(400,"处理后图片过大，请压缩");String id=UUID.randomUUID().toString();db.update("INSERT INTO support_images(id,user_id,image_data) VALUES(?,?,?)",id,user,bytes.toByteArray());return Map.of("id",id);}finally{reader.dispose();}}
 }catch(ApiError e){throw e;}catch(Exception e){throw new ApiError(400,"图片无法读取，请使用JPEG/PNG");}}
 public byte[] image(long user,String id){if(!id.matches("[a-f0-9-]{36}"))throw new ApiError(404,"图片不存在");var rows=db.queryForList("SELECT * FROM support_images WHERE id=?",id);if(rows.isEmpty())throw new ApiError(404,"图片不存在");boolean allowed=n(rows.get(0).get("user_id"))==user;
  if(!allowed){for(var review:db.queryForList("SELECT images FROM reviews WHERE images LIKE ?","%"+id+"%"))if(images((String)review.get("images")).contains(id)){allowed=true;break;}}
  if(!allowed){boolean admin=db.queryForObject("SELECT COUNT(*) FROM support_admins WHERE user_id=?",Integer.class,user)>0;for(var c:db.queryForList("SELECT * FROM aftersales WHERE images LIKE ?","%"+id+"%"))if(images((String)c.get("images")).contains(id)&&(admin||ownsShop(user,n(c.get("shop_id"))))){allowed=true;break;}}
  if(!allowed)throw new ApiError(404,"图片不存在");return (byte[])rows.get(0).get("image_data");
 }
}
