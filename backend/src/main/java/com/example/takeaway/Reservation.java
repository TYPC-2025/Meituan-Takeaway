package com.example.takeaway;
import org.springframework.stereotype.Service;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.scheduling.annotation.Scheduled;
import jakarta.validation.constraints.*;
import java.sql.Timestamp;
import java.time.*;
import java.util.*;
@Service public class Reservation {
 private final JdbcTemplate db;private volatile boolean ready;private static final ZoneId ZONE=ZoneId.of("Asia/Shanghai");
 public Reservation(JdbcTemplate db){this.db=db;}
 @org.springframework.context.event.EventListener(org.springframework.boot.context.event.ApplicationReadyEvent.class) public void ready(){ready=true;}
 public record Config(boolean enabled,@Min(1) @Max(14)int days,@Min(30) @Max(10080)int leadMinutes,@Min(1) @Max(1000)int capacity,@Min(5) @Max(720)int prepMinutes,@Min(0) @Max(10080)int cancelCutoffMinutes){}
 @Transactional public Object configure(long user,long shop,Config c){if(db.queryForObject("SELECT COUNT(*) FROM merchant_members WHERE user_id=? AND shop_id=?",Integer.class,user,shop)==0)throw new ApiError(404,"店铺不存在");if(c.leadMinutes<c.prepMinutes||c.leadMinutes<c.cancelCutoffMinutes)throw new ApiError(400,"提前下单时间必须不小于备餐及取消提前时间");db.update("UPDATE shops SET supports_reservation=?,reservation_days=?,reservation_lead_minutes=?,reservation_capacity=?,reservation_prep_minutes=?,reservation_cutoff_minutes=? WHERE id=?",c.enabled,c.days,c.leadMinutes,c.capacity,c.prepMinutes,c.cancelCutoffMinutes,shop);return Map.of("ok",true);}
 private boolean open(Map<String,Object>s,LocalTime t){LocalTime a=LocalTime.parse((String)s.get("open_time")),b=LocalTime.parse((String)s.get("close_time"));return a.equals(b)||(a.isBefore(b)?!t.isBefore(a)&&t.isBefore(b):!t.isBefore(a)||t.isBefore(b));}
 private int num(Map<String,Object>s,String key){return ((Number)s.get(key)).intValue();}
 private boolean enabled(Map<String,Object>s){Object v=s.get("supports_reservation");return Boolean.TRUE.equals(v)||(v instanceof Number&&((Number)v).intValue()!=0);}
 public Instant validate(Map<String,Object>s,String value){
  if(value==null||value.isBlank())return null;if(!enabled(s))throw new ApiError(409,"店铺不支持预约");
  Instant time;try{time=Instant.parse(value);}catch(Exception e){throw new ApiError(400,"预约时间格式无效");}ZonedDateTime local=time.atZone(ZONE),now=Instant.now().atZone(ZONE);
  if(local.getMinute()%30!=0||local.getSecond()!=0||local.getNano()!=0)throw new ApiError(400,"预约时段必须为30分钟整点");
  if(time.isBefore(Instant.now().plusSeconds(num(s,"reservation_lead_minutes")*60L)))throw new ApiError(409,"预约时间过近或已过期");
  if(local.toLocalDate().isAfter(now.toLocalDate().plusDays(num(s,"reservation_days")-1L)))throw new ApiError(409,"预约日期超出可预约天数");
  if(!"OPEN".equals(s.get("operating_status")))throw new ApiError(409,"店铺休息或暂停，暂不接受预约");
  if(!open(s,local.toLocalTime())||!open(s,local.plusMinutes(29).toLocalTime()))throw new ApiError(409,"预约时段不在营业时间内");
  return time;
 }
 public Map<String,Object> shop(long id){var rows=db.queryForList("SELECT * FROM shops WHERE id=?",id);if(rows.isEmpty())throw new ApiError(404,"店铺不存在");return rows.get(0);}
 public Object slots(long shop){var s=shop(shop);if(!enabled(s))return Map.of("enabled",false,"slots",List.of());List<Map<String,Object>> out=new ArrayList<>();ZonedDateTime now=Instant.now().atZone(ZONE),cursor=now.toLocalDate().atStartOfDay(ZONE);ZonedDateTime end=now.toLocalDate().plusDays(num(s,"reservation_days")).atStartOfDay(ZONE);
  while(cursor.isBefore(end)){Instant instant=cursor.toInstant();try{validate(s,instant.toString());int used=db.queryForObject("SELECT COALESCE((SELECT used FROM reservation_slots WHERE shop_id=? AND slot_start=?),0)",Integer.class,shop,Timestamp.from(instant));out.add(Map.of("start",instant.toString(),"end",instant.plusSeconds(1800).toString(),"label",cursor.format(java.time.format.DateTimeFormatter.ofPattern("MM-dd HH:mm"))+"–"+cursor.plusMinutes(30).format(java.time.format.DateTimeFormatter.ofPattern("HH:mm")),"remaining",Math.max(0,num(s,"reservation_capacity")-used)));}catch(ApiError ignored){}cursor=cursor.plusMinutes(30);}
  return Map.of("enabled",true,"slots",out,"leadMinutes",num(s,"reservation_lead_minutes"),"prepMinutes",num(s,"reservation_prep_minutes"),"cancelCutoffMinutes",num(s,"reservation_cutoff_minutes"));
 }
 public boolean full(long shop,Instant slot,Map<String,Object>s){if(slot==null)return false;int used=db.queryForObject("SELECT COALESCE((SELECT used FROM reservation_slots WHERE shop_id=? AND slot_start=?),0)",Integer.class,shop,Timestamp.from(slot));return used>=num(s,"reservation_capacity");}
 public void hold(long order,long shop,Instant slot,Map<String,Object>s){if(slot==null)return;Timestamp start=Timestamp.from(slot);db.update("INSERT IGNORE INTO reservation_slots(shop_id,slot_start,used) VALUES(?,?,0)",shop,start);if(db.update("UPDATE reservation_slots SET used=used+1 WHERE shop_id=? AND slot_start=? AND used<?",shop,start,num(s,"reservation_capacity"))!=1)throw new ApiError(409,"该预约时段已满，请重新选择");db.update("UPDATE orders SET reservation_start=?,reservation_end=?,reservation_prep_at=?,reservation_cancel_until=?,reservation_slot_state='HELD' WHERE id=?",start,Timestamp.from(slot.plusSeconds(1800)),Timestamp.from(slot.minusSeconds(num(s,"reservation_prep_minutes")*60L)),Timestamp.from(slot.minusSeconds(Math.max(num(s,"reservation_cutoff_minutes"),num(s,"reservation_prep_minutes"))*60L)),order);}
 public void release(long order){var rows=db.queryForList("SELECT shop_id,reservation_start FROM orders WHERE id=? AND reservation_slot_state='HELD'",order);if(!rows.isEmpty()&&db.update("UPDATE orders SET reservation_slot_state='RELEASED' WHERE id=? AND reservation_slot_state='HELD'",order)==1)db.update("UPDATE reservation_slots SET used=used-1 WHERE shop_id=? AND slot_start=? AND used>0",rows.get(0).get("shop_id"),rows.get(0).get("reservation_start"));}
 @Scheduled(fixedDelay=30000) @Transactional(isolation=Isolation.READ_COMMITTED) public void activate(){if(!ready)return;for(var row:db.queryForList("SELECT id FROM orders WHERE status='RESERVED' AND reservation_prep_at<=CURRENT_TIMESTAMP(3)")){if(db.update("UPDATE orders SET status='PAID' WHERE id=? AND status='RESERVED' AND reservation_prep_at<=CURRENT_TIMESTAMP(3)",row.get("id"))==1)db.update("INSERT INTO order_status_logs(order_id,status,reason,actor_role) VALUES(?,'PAID','预约到达计划备餐时间，等待商家接单','SYSTEM')",row.get("id"));}}
}
