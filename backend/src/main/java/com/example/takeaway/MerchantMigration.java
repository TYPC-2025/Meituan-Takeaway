package com.example.takeaway;

import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;

@Component @Order(2)
public class MerchantMigration implements CommandLineRunner {
 private final JdbcTemplate db; private final Environment env;
 public MerchantMigration(JdbcTemplate db,Environment env){this.db=db;this.env=env;}
 private void column(String table,String name,String type){
  if(db.queryForObject("SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME=? AND COLUMN_NAME=?",Integer.class,table,name)==0)
   db.execute("ALTER TABLE "+table+" ADD COLUMN "+name+" "+type);
 }
 public void run(String...args){
  db.execute("CREATE TABLE IF NOT EXISTS merchant_members(user_id BIGINT NOT NULL,shop_id BIGINT NOT NULL,PRIMARY KEY(user_id,shop_id),FOREIGN KEY(user_id) REFERENCES users(id),FOREIGN KEY(shop_id) REFERENCES shops(id))");
  for(String name:new String[]{"paid_at","accepted_at","preparing_at","ready_at","rejected_at"})column("orders",name,"TIMESTAMP(3) NULL");
  column("orders","payment_mode","VARCHAR(30) NOT NULL DEFAULT 'NONE'");
  column("orders","refund_status","VARCHAR(30) NOT NULL DEFAULT 'NONE'");
  column("orders","reject_reason","VARCHAR(150) NOT NULL DEFAULT ''");
  column("order_status_logs","actor_id","BIGINT NULL");
  column("order_status_logs","actor_role","VARCHAR(20) NOT NULL DEFAULT 'SYSTEM'");
  if(db.queryForObject("SELECT CHARACTER_MAXIMUM_LENGTH FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='order_status_logs' AND COLUMN_NAME='reason'",Long.class)<300)
   db.execute("ALTER TABLE order_status_logs MODIFY COLUMN reason VARCHAR(300) NOT NULL");
  if(env.matchesProfiles("local-demo")){
   var encoder=new BCryptPasswordEncoder();
   for(int shop=1;shop<=3;shop++){
    String account="merchant"+shop;
    db.update("INSERT IGNORE INTO users(account,password_hash) VALUES(?,?)",account,encoder.encode("123456"));
    db.update("INSERT IGNORE INTO merchant_members(user_id,shop_id) SELECT id,? FROM users WHERE account=?",shop,account);
   }
  }
 }
}
