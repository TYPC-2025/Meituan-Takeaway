package com.example.takeaway;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;
@Component @Order(4)
public class SupportMigration implements CommandLineRunner {
 private final JdbcTemplate db;private final Environment env;
 public SupportMigration(JdbcTemplate db,Environment env){this.db=db;this.env=env;}
 public void run(String...args){
  db.execute("CREATE TABLE IF NOT EXISTS support_admins(user_id BIGINT PRIMARY KEY,FOREIGN KEY(user_id) REFERENCES users(id))");
  db.execute("CREATE TABLE IF NOT EXISTS support_images(id VARCHAR(36) PRIMARY KEY,user_id BIGINT NOT NULL,image_data MEDIUMBLOB NOT NULL,created_at TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),FOREIGN KEY(user_id) REFERENCES users(id))");
  db.execute("CREATE TABLE IF NOT EXISTS aftersales(id BIGINT PRIMARY KEY AUTO_INCREMENT,order_id BIGINT NOT NULL,user_id BIGINT NOT NULL,shop_id BIGINT NOT NULL,type VARCHAR(30) NOT NULL,amount DECIMAL(12,2) NOT NULL,reason VARCHAR(1000) NOT NULL,images TEXT NOT NULL,status VARCHAR(30) NOT NULL DEFAULT 'PENDING',request_id VARCHAR(64) NOT NULL,payload_hash CHAR(64) NOT NULL,decision_reason VARCHAR(1000) NOT NULL DEFAULT '',created_at TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),updated_at TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),UNIQUE KEY uq_support_request(user_id,request_id),FOREIGN KEY(order_id) REFERENCES orders(id))");
  db.execute("CREATE TABLE IF NOT EXISTS refund_records(id BIGINT PRIMARY KEY AUTO_INCREMENT,case_id BIGINT NOT NULL UNIQUE,order_id BIGINT NOT NULL,amount DECIMAL(12,2) NOT NULL,status VARCHAR(30) NOT NULL,channel VARCHAR(30) NOT NULL DEFAULT 'SIMULATED',attempt INT NOT NULL DEFAULT 1,simulate_failure BOOLEAN NOT NULL DEFAULT FALSE,created_at TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),updated_at TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),FOREIGN KEY(case_id) REFERENCES aftersales(id))");
  db.execute("CREATE TABLE IF NOT EXISTS support_logs(id BIGINT PRIMARY KEY AUTO_INCREMENT,case_id BIGINT NOT NULL,status VARCHAR(30) NOT NULL,reason VARCHAR(1000) NOT NULL,actor_id BIGINT NULL,actor_role VARCHAR(30) NOT NULL,created_at TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),FOREIGN KEY(case_id) REFERENCES aftersales(id))");
  db.execute("CREATE TABLE IF NOT EXISTS reviews(id BIGINT PRIMARY KEY AUTO_INCREMENT,order_id BIGINT NOT NULL UNIQUE,user_id BIGINT NOT NULL,shop_id BIGINT NOT NULL,rating INT NOT NULL,content VARCHAR(1000) NOT NULL,images TEXT NOT NULL,reply VARCHAR(1000) NOT NULL DEFAULT '',request_id VARCHAR(64) NOT NULL,payload_hash CHAR(64) NOT NULL,created_at TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),replied_at TIMESTAMP(3) NULL,UNIQUE KEY uq_review_request(user_id,request_id),FOREIGN KEY(order_id) REFERENCES orders(id))");
  if(env.matchesProfiles("local-demo")){db.update("INSERT IGNORE INTO users(account,password_hash) VALUES('supportadmin',?)",new BCryptPasswordEncoder().encode("123456"));db.update("INSERT IGNORE INTO support_admins(user_id) SELECT id FROM users WHERE account='supportadmin'");}
 }
}
