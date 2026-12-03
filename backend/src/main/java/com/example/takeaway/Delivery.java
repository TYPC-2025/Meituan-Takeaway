package com.example.takeaway;

import java.util.*;
import java.sql.Timestamp;
import java.time.Instant;
import jakarta.validation.constraints.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.scheduling.annotation.Scheduled;

@Service
public class Delivery {
 private final JdbcTemplate db;private final boolean demo;private volatile boolean ready;
 @org.springframework.context.event.EventListener(org.springframework.boot.context.event.ApplicationReadyEvent.class) public void ready(){ready=true;}
 public Delivery(JdbcTemplate db,Environment env){this.db=db;demo=env.matchesProfiles("local-demo");}
 // All delivery writes share this row lock. Order locks follow it; merchant updates never acquire it.
 private void lock(){db.queryForObject("SELECT id FROM dispatch_config WHERE id=1 FOR UPDATE",Integer.class);}
 public void admin(long user){if(db.queryForObject("SELECT COUNT(*) FROM delivery_admins WHERE user_id=?",Integer.class,user)==0)throw new ApiError(403,"需要调度员权限");}
 public Map<String,Object> rider(long user){var rows=db.queryForList("SELECT * FROM riders WHERE user_id=?",user);if(rows.isEmpty())throw new ApiError(403,"需要骑手权限");return rows.get(0);}
 private void log(long task,String state,String reason,Long actor){db.update("INSERT INTO delivery_logs(task_id,status,reason,actor_id) VALUES(?,?,?,?)",task,state,reason,actor);}
 private Map<String,Object> task(long id){var rows=db.queryForList("SELECT * FROM delivery_tasks WHERE id=?",id);if(rows.isEmpty())throw new ApiError(404,"配送任务不存在");return rows.get(0);}
 private boolean active(String state){return Set.of("OFFERED","TO_SHOP","AT_SHOP","PICKED_UP").contains(state);}
 private long number(Object value){return ((Number)value).longValue();}
 private void sync(){
  for(var o:db.queryForList("SELECT o.*,s.pickup_address,s.pickup_latitude,s.pickup_longitude FROM orders o JOIN shops s ON s.id=o.shop_id LEFT JOIN delivery_tasks t ON t.order_id=o.id WHERE o.status IN ('ACCEPTED','PREPARING','READY') AND t.id IS NULL")){
   int n=db.update("INSERT IGNORE INTO delivery_tasks(order_id,pickup_address,pickup_latitude,pickup_longitude,destination_address,destination_latitude,destination_longitude) VALUES(?,?,?,?,?,?,?)",o.get("id"),o.get("pickup_address"),o.get("pickup_latitude"),o.get("pickup_longitude"),o.get("address"),o.get("destination_latitude"),o.get("destination_longitude"));
   if(n==1){long id=db.queryForObject("SELECT id FROM delivery_tasks WHERE order_id=?",Long.class,o.get("id"));log(id,"UNASSIGNED","商家接单后建立配送任务",null);}
  }
 }
 private Map<String,Object> view(Map<String,Object> t){
  Map<String,Object> v=new LinkedHashMap<>(t);var o=db.queryForList("SELECT order_no,shop_name,status,contact_name,phone,remark FROM orders WHERE id=?",t.get("order_id")).get(0);
  v.put("order",o);v.put("logs",db.queryForList("SELECT status,reason,actor_id,created_at FROM delivery_logs WHERE task_id=? ORDER BY id",t.get("id")));
  v.put("items",db.queryForList("SELECT product_name,selection_text,quantity FROM order_items WHERE order_id=? ORDER BY id",t.get("order_id")));
  return v;
 }
 @Transactional(isolation=Isolation.READ_COMMITTED) public Map<String,Object> dashboard(long user,int page,int size){
  admin(user);if(page<0||size<1||size>50)throw new ApiError(400,"分页参数错误");lock();sync();
  return Map.of("tasks",db.queryForList("SELECT * FROM delivery_tasks ORDER BY (status='COMPLETED'),id DESC LIMIT ? OFFSET ?",size,(long)page*size).stream().map(this::view).toList(),"total",db.queryForObject("SELECT COUNT(*) FROM delivery_tasks",Long.class),"riders",db.queryForList("SELECT r.*,(SELECT COUNT(*) FROM delivery_tasks t WHERE t.rider_id=r.user_id AND t.status IN ('OFFERED','TO_SHOP','AT_SHOP','PICKED_UP')) AS workload FROM riders r ORDER BY user_id"),"shops",db.queryForList("SELECT id,name,pickup_address,pickup_latitude,pickup_longitude,delivery_radius_km FROM shops ORDER BY id"),"config",db.queryForList("SELECT * FROM dispatch_config WHERE id=1").get(0),"demo",demo);
 }
 public List<Map<String,Object>> riderTasks(long user,boolean history){rider(user);return db.queryForList("SELECT * FROM delivery_tasks WHERE rider_id=? AND "+(history?"status='COMPLETED'":"status IN ('OFFERED','TO_SHOP','AT_SHOP','PICKED_UP')")+" ORDER BY id DESC LIMIT 50",user).stream().map(this::view).toList();}
 public Map<String,Object> riderDetail(long user,long id){rider(user);var t=task(id);if(t.get("rider_id")==null||number(t.get("rider_id"))!=user)throw new ApiError(404,"配送任务不存在");return view(t);}
 public record Availability(boolean online){}
 @Transactional public Object availability(long user,boolean online){lock();rider(user);if(!online&&db.queryForObject("SELECT COUNT(*) FROM delivery_tasks WHERE rider_id=? AND status IN ('OFFERED','TO_SHOP','AT_SHOP','PICKED_UP')",Integer.class,user)>0)throw new ApiError(409,"请先完成任务或联系调度员处理后下线");db.update("UPDATE riders SET online=? WHERE user_id=?",online,user);return rider(user);}
 public record Assign(@Positive long riderId,boolean replace){}
 private void offer(Map<String,Object> t,long rider,long actor,boolean replace){
  String state=(String)t.get("status");
  if(!state.equals("UNASSIGNED")&&!replace)throw new ApiError(409,"任务已有配送归属，改派须显式确认");
  if(!Set.of("UNASSIGNED","OFFERED","TO_SHOP","AT_SHOP").contains(state))throw new ApiError(409,"取餐后或结束的任务不能改派");
  var r=rider(rider);if(!Boolean.TRUE.equals(r.get("online")))throw new ApiError(409,"骑手未上线");
  long load=db.queryForObject("SELECT COUNT(*) FROM delivery_tasks WHERE rider_id=? AND id<>? AND status IN ('OFFERED','TO_SHOP','AT_SHOP','PICKED_UP')",Long.class,rider,t.get("id"));
  if(load>=number(r.get("capacity")))throw new ApiError(409,"骑手任务容量已满");
  var order=db.queryForList("SELECT status FROM orders WHERE id=? FOR UPDATE",t.get("order_id")).get(0);
  if(!Set.of("ACCEPTED","PREPARING","READY").contains(order.get("status")))throw new ApiError(409,"订单当前不能配送");
  int seconds=db.queryForObject("SELECT offer_seconds FROM dispatch_config WHERE id=1",Integer.class);
  db.update("UPDATE delivery_tasks SET rider_id=?,status='OFFERED',assigned_at=CURRENT_TIMESTAMP(3),offer_expires_at=?,accepted_at=NULL,arrived_at=NULL,last_rider_id=?,exception_reason='',dispatch_note='等待骑手确认' WHERE id=?",rider,Timestamp.from(Instant.now().plusSeconds(seconds)),t.get("rider_id"),t.get("id"));
  log(number(t.get("id")),"OFFERED",(replace?"调度改派给骑手 ":"派单给骑手 ")+rider,actor==0?null:actor);
 }
 @Transactional(isolation=Isolation.READ_COMMITTED) public Object assign(long user,long id,Assign data){admin(user);lock();offer(task(id),data.riderId,user,data.replace);return view(task(id));}
 public record Reason(@NotBlank @Size(max=200)String reason){}
 public record Completion(@Size(max=6)String code){}
 @Transactional(isolation=Isolation.READ_COMMITTED) public Object action(long user,long id,String action,String reason,String code){
  lock();rider(user);var t=task(id);if(t.get("rider_id")==null||number(t.get("rider_id"))!=user)throw new ApiError(404,"任务不存在");
  String state=(String)t.get("status");
  if(action.equals("exception")){
   if(!active(state))throw new ApiError(409,"任务已结束");if(reason==null||reason.isBlank()||reason.length()>200)throw new ApiError(400,"请填写异常原因");
   db.update("UPDATE delivery_tasks SET exception_reason=? WHERE id=?",reason.trim(),id);log(id,"EXCEPTION",reason.trim(),user);return view(task(id));
  }
  if(action.equals("decline")){
   if(!state.equals("OFFERED"))throw new ApiError(409,"仅能拒绝待确认任务");
   if(reason==null||reason.isBlank())throw new ApiError(400,"请填写拒绝原因");reset(t,"骑手拒绝："+reason,user);return Map.of("ok",true);
  }
  if(!((String)t.get("exception_reason")).isEmpty())throw new ApiError(409,"异常待调度处理，暂不能继续配送");
  String expected,target,column;
  switch(action){
   case "accept" -> {expected="OFFERED";target="TO_SHOP";column="accepted_at";}
   case "arrive" -> {expected="TO_SHOP";target="AT_SHOP";column="arrived_at";}
   case "pickup" -> {expected="AT_SHOP";target="PICKED_UP";column="picked_up_at";}
   case "complete" -> {expected="PICKED_UP";target="COMPLETED";column="completed_at";}
   default -> throw new ApiError(400,"不支持的配送操作");
  }
  if(state.equals(target))return view(t);
  if(!state.equals(expected))throw new ApiError(409,"不允许跳步或任务已变化，请刷新");
  if(action.equals("accept")&&!((Timestamp)t.get("offer_expires_at")).toInstant().isAfter(Instant.now()))throw new ApiError(409,"接单邀请已过期，等待调度重新派单");
  if(action.equals("pickup")||action.equals("complete")){
   String required=action.equals("pickup")?"READY":"DELIVERING",next=action.equals("pickup")?"DELIVERING":"COMPLETED";
   if(action.equals("complete")){
    var orderRow=db.queryForList("SELECT pickup_code FROM orders WHERE id=?",t.get("order_id")).get(0);
    String expect=orderRow.get("pickup_code")==null?"":String.valueOf(orderRow.get("pickup_code"));
    if(!expect.isEmpty()&&!expect.equals(code==null?"":code.trim()))throw new ApiError(409,"收货码不正确，请核对用户出示的6位收货码");
   }
   if(db.update("UPDATE orders SET status=?"+(action.equals("complete")?",completed_at=CURRENT_TIMESTAMP(3),receipt_confirmed=TRUE":"")+" WHERE id=? AND status=?",next,t.get("order_id"),required)!=1)throw new ApiError(409,"商家尚未出餐或订单状态已变化");
   db.update("INSERT INTO order_status_logs(order_id,status,reason,actor_id,actor_role) VALUES(?,?,?,?, 'RIDER')",t.get("order_id"),next,action.equals("pickup")?"骑手已取餐，开始配送":"骑手核验收货码后确认送达",user);
  }
  db.update("UPDATE delivery_tasks SET status=?,"+column+"=CURRENT_TIMESTAMP(3),dispatch_note=? WHERE id=?",target,target,id);
  log(id,target,action.equals("complete")?"骑手确认送达（演示确认）":"骑手操作："+action,user);return view(task(id));
 }
 private void reset(Map<String,Object> t,String reason,Long actor){
  db.update("UPDATE delivery_tasks SET status='UNASSIGNED',last_rider_id=rider_id,rider_id=NULL,retry_after=?,offer_expires_at=NULL,accepted_at=NULL,arrived_at=NULL,exception_reason='',dispatch_note=? WHERE id=?",Timestamp.from(Instant.now().plusSeconds(60)),reason,t.get("id"));log(number(t.get("id")),"UNASSIGNED",reason,actor);
 }
 @Transactional public Object resolve(long user,long id,String reason){admin(user);lock();var t=task(id);if(!active((String)t.get("status")))throw new ApiError(409,"任务当前无可处理异常");db.update("UPDATE delivery_tasks SET exception_reason='' WHERE id=?",id);log(id,"RESOLVED",reason,user);return view(task(id));}
 @Transactional public Object unassign(long user,long id,String reason){admin(user);lock();var t=task(id);if(!Set.of("OFFERED","TO_SHOP","AT_SHOP").contains(t.get("status")))throw new ApiError(409,"仅取餐前的已派任务可撤回");reset(t,"调度撤回："+reason,user);return view(task(id));}
 public record Terminate(@NotBlank @Pattern(regexp="LOST|RETURNED")String outcome,@NotBlank @Size(max=200)String reason){}
 @Transactional(isolation=Isolation.READ_COMMITTED) public Object terminate(long user,long id,Terminate body){
  admin(user);lock();var t=task(id);if(!active((String)t.get("status")))throw new ApiError(409,"任务已结束，不能终止");
  String orderStatus="LOST".equals(body.outcome())?"CLOSED":"REJECTED";
  String prefix="LOST".equals(body.outcome())?"配送丢餐：":"退回商家：";
  db.update("UPDATE delivery_tasks SET status='FAILED',exception_reason=? WHERE id=?",prefix+body.reason().trim(),id);
  db.update("UPDATE orders SET status=?,reject_reason=? WHERE id=?",orderStatus,prefix+body.reason().trim(),t.get("order_id"));
  db.update("INSERT INTO order_status_logs(order_id,status,reason,actor_id,actor_role) VALUES(?,?,?,?,?)",t.get("order_id"),orderStatus,prefix+body.reason().trim(),user,"DISPATCH");
  log(id,"FAILED",prefix+body.reason().trim(),user);return view(task(id));
 }
 public record Location(@NotNull @DecimalMin("-90") @DecimalMax("90")Double latitude,@NotNull @DecimalMin("-180") @DecimalMax("180")Double longitude,@NotNull @DecimalMin("0") @DecimalMax("10000")Double accuracy,@NotNull Instant observedAt,@NotBlank @Pattern(regexp="GPS|BROWSER|SIMULATED")String source){}
 @Transactional public Object location(long user,Location data){
  lock();var r=rider(user);if(!Boolean.TRUE.equals(r.get("online")))throw new ApiError(409,"上线后才能上报位置");
  if(!Double.isFinite(data.latitude)||!Double.isFinite(data.longitude)||!Double.isFinite(data.accuracy))throw new ApiError(400,"坐标无效");
  if(data.source.equals("SIMULATED")&&!demo)throw new ApiError(404,"演示位置未开启");
  Instant now=Instant.now();if(data.observedAt.isBefore(now.minusSeconds(120))||data.observedAt.isAfter(now.plusSeconds(15)))throw new ApiError(400,"位置时间过旧或在未来");
  if(r.get("location_at")!=null&&!data.observedAt.isAfter(((Timestamp)r.get("location_at")).toInstant()))return Map.of("ok",true,"ignored",true);
  db.update("UPDATE riders SET latitude=?,longitude=?,accuracy_m=?,location_at=?,location_source=? WHERE user_id=?",data.latitude,data.longitude,data.accuracy,Timestamp.from(data.observedAt),data.source,user);
  for(var t:db.queryForList("SELECT id FROM delivery_tasks WHERE rider_id=? AND status IN ('TO_SHOP','AT_SHOP','PICKED_UP')",user))
   db.update("INSERT INTO delivery_locations(task_id,rider_id,latitude,longitude,accuracy_m,source,observed_at) VALUES(?,?,?,?,?,?,?)",t.get("id"),user,data.latitude,data.longitude,data.accuracy,data.source,Timestamp.from(data.observedAt));
  return Map.of("ok",true);
 }
 public record Config(boolean autoDispatch,@Min(15) @Max(600)int offerSeconds,@DecimalMin("0.1") @DecimalMax("100")double radiusKm){}
 @Transactional public Object config(long user,Config value){admin(user);lock();db.update("UPDATE dispatch_config SET auto_dispatch=?,offer_seconds=?,radius_km=? WHERE id=1",value.autoDispatch,value.offerSeconds,value.radiusKm);return Map.of("ok",true);}
 public record Radius(@NotNull @DecimalMin("0.10") @DecimalMax("100.00") @Digits(integer=3,fraction=2) java.math.BigDecimal radiusKm){}
 @Transactional public Object radius(long user,long shop,Radius value){admin(user);lock();if(db.update("UPDATE shops SET delivery_radius_km=? WHERE id=?",value.radiusKm(),shop)!=1)throw new ApiError(404,"店铺不存在");return Map.of("ok",true);}
 public record Pickup(@NotBlank @Size(max=400)String address,@NotNull @DecimalMin("-90") @DecimalMax("90")Double latitude,@NotNull @DecimalMin("-180") @DecimalMax("180")Double longitude){}
 @Transactional public Object pickup(long user,long shop,Pickup p){admin(user);lock();if(db.update("UPDATE shops SET pickup_address=?,pickup_latitude=?,pickup_longitude=? WHERE id=?",p.address.trim(),p.latitude,p.longitude,shop)!=1)throw new ApiError(404,"商家不存在");db.update("UPDATE delivery_tasks t JOIN orders o ON t.order_id=o.id SET t.pickup_address=?,t.pickup_latitude=?,t.pickup_longitude=? WHERE o.shop_id=? AND t.status='UNASSIGNED' AND t.coordinate_source='ACTUAL' AND t.pickup_latitude IS NULL AND t.pickup_longitude IS NULL",p.address.trim(),p.latitude,p.longitude,shop);return Map.of("ok",true);}
 @Transactional public Object demoRoute(long user,long id){admin(user);if(!demo)throw new ApiError(404,"演示路线未开启");lock();var t=task(id);if(!t.get("status").equals("UNASSIGNED"))throw new ApiError(409,"仅未分配任务可设置演示路线");db.update("UPDATE delivery_tasks SET pickup_address='演示取餐点（非真实商家地址）',pickup_latitude=31.2304,pickup_longitude=121.4737,destination_latitude=31.2354,destination_longitude=121.4837,coordinate_source='SIMULATED',dispatch_note='已显式设置模拟路线，等待派单' WHERE id=?",id);log(id,"DEMO_ROUTE","调度显式启用模拟坐标，非真实地点",user);return view(task(id));}
 private double distance(double lat1,double lon1,double lat2,double lon2){double a=Math.sin(Math.toRadians(lat2-lat1)/2),b=Math.sin(Math.toRadians(lon2-lon1)/2);double h=a*a+Math.cos(Math.toRadians(lat1))*Math.cos(Math.toRadians(lat2))*b*b;return 6371*2*Math.asin(Math.sqrt(Math.min(1,h)));}
 private void cycle(){
  sync();
  for(var t:db.queryForList("SELECT * FROM delivery_tasks WHERE status='OFFERED' AND offer_expires_at<=CURRENT_TIMESTAMP(3)"))reset(t,"接单超时，等待重新派单",null);
  var cfg=db.queryForList("SELECT * FROM dispatch_config WHERE id=1").get(0);if(!Boolean.TRUE.equals(cfg.get("auto_dispatch")))return;
  for(var t:db.queryForList("SELECT * FROM delivery_tasks WHERE status='UNASSIGNED' ORDER BY id")){
   if(t.get("pickup_latitude")==null||t.get("destination_latitude")==null){db.update("UPDATE delivery_tasks SET dispatch_note='取送坐标缺失，需补充坐标或人工派单' WHERE id=?",t.get("id"));continue;}
   long selected=0;double best=Double.MAX_VALUE;
   for(var r:db.queryForList("SELECT r.* FROM riders r WHERE r.online=TRUE AND r.location_at>=DATE_SUB(NOW(3),INTERVAL 60 SECOND) AND r.accuracy_m<=200 AND (SELECT COUNT(*) FROM delivery_tasks t WHERE t.rider_id=r.user_id AND t.status IN ('OFFERED','TO_SHOP','AT_SHOP','PICKED_UP'))<r.capacity")){
    if(!"SIMULATED".equals(t.get("coordinate_source"))&&"SIMULATED".equals(r.get("location_source")))continue;
    if(t.get("last_rider_id")!=null&&t.get("retry_after")!=null&&((Timestamp)t.get("retry_after")).toInstant().isAfter(Instant.now())&&number(t.get("last_rider_id"))==number(r.get("user_id")))continue;
    double radius=((Number)cfg.get("radius_km")).doubleValue();
    double d=distance(((Number)r.get("latitude")).doubleValue(),((Number)r.get("longitude")).doubleValue(),((Number)t.get("pickup_latitude")).doubleValue(),((Number)t.get("pickup_longitude")).doubleValue());
    double route=distance(((Number)t.get("pickup_latitude")).doubleValue(),((Number)t.get("pickup_longitude")).doubleValue(),((Number)t.get("destination_latitude")).doubleValue(),((Number)t.get("destination_longitude")).doubleValue());
    if(d<=radius&&route<=radius&&d<best){best=d;selected=number(r.get("user_id"));}
   }
   if(selected==0)db.update("UPDATE delivery_tasks SET dispatch_note='暂无符合在线、容量、位置新鲜度及半径条件的骑手' WHERE id=?",t.get("id"));
   else offer(t,selected,0,false);
  }
 }
 @Transactional(isolation=Isolation.READ_COMMITTED) public Object run(long user){admin(user);lock();cycle();return Map.of("ok",true);}
 @Scheduled(fixedDelay=5000) @Transactional(isolation=Isolation.READ_COMMITTED) public void scheduled(){
  if(!ready)return;
  if(db.queryForObject("SELECT COUNT(*) FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='dispatch_config'",Integer.class)==0)return;
  lock();cycle();
 }
 @Transactional(isolation=Isolation.READ_COMMITTED) public Map<String,Object> tracking(long user,long order){
  lock();
  if(db.queryForObject("SELECT COUNT(*) FROM orders WHERE id=? AND user_id=?",Integer.class,order,user)==0)throw new ApiError(404,"订单不存在");
  var rows=db.queryForList("SELECT * FROM delivery_tasks WHERE order_id=?",order);if(rows.isEmpty())return Map.of("status","WAITING","message","商家接单后安排配送");
  var t=rows.get(0);Map<String,Object> out=new LinkedHashMap<>();out.put("taskId",t.get("id"));out.put("status",t.get("status"));out.put("exception",t.get("exception_reason"));out.put("coordinateSource",t.get("coordinate_source"));
  if(!active((String)t.get("status"))||t.get("rider_id")==null){out.put("message",t.get("status").equals("COMPLETED")?"配送已完成，停止公开骑手位置":t.get("dispatch_note"));return out;}
  var r=rider(number(t.get("rider_id")));out.put("riderName",r.get("name"));
  // Only locations sampled during the CURRENT accepted assignment may be shared.
  var positions=db.queryForList("SELECT latitude,longitude,accuracy_m,source,observed_at FROM delivery_locations WHERE task_id=? AND rider_id=? AND observed_at>=? ORDER BY id DESC LIMIT 1",t.get("id"),t.get("rider_id"),t.get("accepted_at")==null?Timestamp.from(Instant.now()):t.get("accepted_at"));
  if(positions.isEmpty()){out.put("message","等待骑手上传本次任务位置");out.put("stale",true);}else{var pos=positions.get(0);out.put("position",pos);out.put("stale",((Timestamp)pos.get("observed_at")).toInstant().isBefore(Instant.now().minusSeconds(60)));out.put("message","坐标为WGS84；位置示意不代表道路导航");}
  out.put("pickupLatitude",t.get("pickup_latitude"));out.put("pickupLongitude",t.get("pickup_longitude"));out.put("destinationLatitude",t.get("destination_latitude"));out.put("destinationLongitude",t.get("destination_longitude"));return out;
 }
 public Object trajectory(long user,long id){admin(user);task(id);return db.queryForList("SELECT rider_id,latitude,longitude,accuracy_m,source,observed_at FROM delivery_locations WHERE task_id=? ORDER BY id DESC LIMIT 200",id);}
}
