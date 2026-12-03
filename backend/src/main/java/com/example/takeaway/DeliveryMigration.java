package com.example.takeaway;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;
@Component @Order(3)
public class DeliveryMigration implements CommandLineRunner {
 private final JdbcTemplate db;private final Environment env;
 public DeliveryMigration(JdbcTemplate db,Environment env){this.db=db;this.env=env;}
 private void column(String table,String name,String type){if(db.queryForObject("SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME=? AND COLUMN_NAME=?",Integer.class,table,name)==0)db.execute("ALTER TABLE "+table+" ADD COLUMN "+name+" "+type);}
 public void run(String...args){
  db.execute("CREATE TABLE IF NOT EXISTS dispatch_config(id INT PRIMARY KEY,auto_dispatch BOOLEAN NOT NULL DEFAULT FALSE,offer_seconds INT NOT NULL DEFAULT 60,radius_km DOUBLE NOT NULL DEFAULT 10)");
  db.update("INSERT IGNORE INTO dispatch_config(id) VALUES(1)");
  db.execute("CREATE TABLE IF NOT EXISTS delivery_admins(user_id BIGINT PRIMARY KEY,FOREIGN KEY(user_id) REFERENCES users(id))");
  db.execute("CREATE TABLE IF NOT EXISTS riders(user_id BIGINT PRIMARY KEY,name VARCHAR(80) NOT NULL,online BOOLEAN NOT NULL DEFAULT FALSE,capacity INT NOT NULL DEFAULT 1,latitude DOUBLE NULL,longitude DOUBLE NULL,accuracy_m DOUBLE NULL,location_at TIMESTAMP(3) NULL,location_source VARCHAR(20) NOT NULL DEFAULT 'GPS',FOREIGN KEY(user_id) REFERENCES users(id))");
  column("shops","delivery_radius_km","DECIMAL(7,2) NOT NULL DEFAULT 3.00");
  column("shops","pickup_address","VARCHAR(400) NOT NULL DEFAULT ''");column("shops","pickup_latitude","DOUBLE NULL");column("shops","pickup_longitude","DOUBLE NULL");
  column("user_addresses","latitude","DOUBLE NULL");column("user_addresses","longitude","DOUBLE NULL");
  column("orders","destination_latitude","DOUBLE NULL");column("orders","destination_longitude","DOUBLE NULL");column("orders","completed_at","TIMESTAMP(3) NULL");
  db.execute("CREATE TABLE IF NOT EXISTS delivery_tasks(id BIGINT PRIMARY KEY AUTO_INCREMENT,order_id BIGINT NOT NULL UNIQUE,rider_id BIGINT NULL,status VARCHAR(20) NOT NULL DEFAULT 'UNASSIGNED',pickup_address VARCHAR(400) NOT NULL,pickup_latitude DOUBLE NULL,pickup_longitude DOUBLE NULL,destination_address VARCHAR(400) NOT NULL,destination_latitude DOUBLE NULL,destination_longitude DOUBLE NULL,coordinate_source VARCHAR(20) NOT NULL DEFAULT 'ACTUAL',assigned_at TIMESTAMP(3) NULL,offer_expires_at TIMESTAMP(3) NULL,accepted_at TIMESTAMP(3) NULL,arrived_at TIMESTAMP(3) NULL,picked_up_at TIMESTAMP(3) NULL,completed_at TIMESTAMP(3) NULL,last_rider_id BIGINT NULL,retry_after TIMESTAMP(3) NULL,dispatch_note VARCHAR(200) NOT NULL DEFAULT '等待派单',exception_reason VARCHAR(200) NOT NULL DEFAULT '',created_at TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),FOREIGN KEY(order_id) REFERENCES orders(id),FOREIGN KEY(rider_id) REFERENCES riders(user_id))");
  db.execute("CREATE TABLE IF NOT EXISTS delivery_logs(id BIGINT PRIMARY KEY AUTO_INCREMENT,task_id BIGINT NOT NULL,status VARCHAR(30) NOT NULL,reason VARCHAR(250) NOT NULL,actor_id BIGINT NULL,created_at TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),FOREIGN KEY(task_id) REFERENCES delivery_tasks(id))");
  if(db.queryForObject("SELECT CHARACTER_MAXIMUM_LENGTH FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='delivery_tasks' AND COLUMN_NAME='dispatch_note'",Long.class)<300)
   db.execute("ALTER TABLE delivery_tasks MODIFY COLUMN dispatch_note VARCHAR(300) NOT NULL DEFAULT '等待派单'");
  db.execute("CREATE TABLE IF NOT EXISTS delivery_locations(id BIGINT PRIMARY KEY AUTO_INCREMENT,task_id BIGINT NOT NULL,rider_id BIGINT NOT NULL,latitude DOUBLE NOT NULL,longitude DOUBLE NOT NULL,accuracy_m DOUBLE NOT NULL,source VARCHAR(20) NOT NULL,observed_at TIMESTAMP(3) NOT NULL,created_at TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),INDEX ix_track(task_id,id),FOREIGN KEY(task_id) REFERENCES delivery_tasks(id))");
  if(env.matchesProfiles("local-demo")){
   var encoder=new BCryptPasswordEncoder();
   for(String account:new String[]{"rider1","rider2","dispatcher"})db.update("INSERT IGNORE INTO users(account,password_hash) VALUES(?,?)",account,encoder.encode("123456"));
   for(int i=1;i<=2;i++)db.update("INSERT IGNORE INTO riders(user_id,name) SELECT id,? FROM users WHERE account=?","演示骑手"+i,"rider"+i);
   db.update("INSERT IGNORE INTO delivery_admins(user_id) SELECT id FROM users WHERE account='dispatcher'");
  }
 }
}
