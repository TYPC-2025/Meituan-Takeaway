package com.example.takeaway;

import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Additive migration for the local demo business closure: pickup code, receipt confirmation, coupons, profile fields. */
@Component
@Order(20)
public class ClosureMigration implements CommandLineRunner {
 private final JdbcTemplate db;
 public ClosureMigration(JdbcTemplate db){this.db=db;}
 private void column(String table,String name,String definition){
  if(db.queryForObject("SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME=? AND COLUMN_NAME=?",Integer.class,table,name)==0)
   db.execute("ALTER TABLE "+table+" ADD COLUMN "+name+" "+definition);
 }
 public void run(String...args){
  column("orders","pickup_code","VARCHAR(6) NULL");
  column("orders","receipt_confirmed","BOOLEAN NOT NULL DEFAULT FALSE");
  column("orders","coupon_id","BIGINT NULL");
  column("orders","coupon_discount","DECIMAL(12,2) NOT NULL DEFAULT 0.00");
  column("users","nickname","VARCHAR(40) NULL");
  column("users","gender","VARCHAR(10) NULL");
  column("users","avatar","VARCHAR(200) NULL");
  db.execute("CREATE TABLE IF NOT EXISTS user_coupons(id BIGINT AUTO_INCREMENT PRIMARY KEY,user_id BIGINT NOT NULL,code VARCHAR(40) NOT NULL,title VARCHAR(120) NOT NULL,threshold DECIMAL(12,2) NOT NULL,amount DECIMAL(12,2) NOT NULL,status VARCHAR(15) NOT NULL DEFAULT 'UNUSED',created_at TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),used_at TIMESTAMP(3) NULL,UNIQUE KEY uq_user_coupon(user_id,code))");
  // Seed one demo coupon per existing user: 满30减3.
  for(var user:db.queryForList("SELECT id FROM users")){
   long uid=((Number)user.get("id")).longValue();
   db.update("INSERT IGNORE INTO user_coupons(user_id,code,title,threshold,amount,status) VALUES(?,?,?,?,?,'UNUSED')",uid,"DEMO30","新人满30减3券",new java.math.BigDecimal("30.00"),new java.math.BigDecimal("3.00"));
  }
  // 演示坐标兜底：店铺取餐点与历史演示地址缺坐标时补齐，避免配送范围校验误拒下单。
  db.update("UPDATE shops SET pickup_latitude=?,pickup_longitude=? WHERE id=1 AND pickup_latitude IS NULL",31.2304,121.4737);
  db.update("UPDATE shops SET pickup_latitude=?,pickup_longitude=? WHERE id=2 AND pickup_latitude IS NULL",31.2314,121.4747);
  db.update("UPDATE shops SET pickup_latitude=?,pickup_longitude=? WHERE id=3 AND pickup_latitude IS NULL",31.2294,121.4727);
  db.update("UPDATE user_addresses SET latitude=?,longitude=? WHERE latitude IS NULL OR longitude IS NULL",31.2354,121.4837);
 }
}
