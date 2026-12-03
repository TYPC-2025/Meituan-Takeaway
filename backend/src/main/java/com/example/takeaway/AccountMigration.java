package com.example.takeaway;

import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Additive migration: existing demo accounts and role memberships remain unchanged. */
@Component @Order(10)
public class AccountMigration implements CommandLineRunner {
 private final JdbcTemplate db;
 public AccountMigration(JdbcTemplate db){this.db=db;}
 public void run(String...args){
  if(db.queryForObject("SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='users' AND COLUMN_NAME='phone'",Integer.class)==0)
   db.execute("ALTER TABLE users ADD COLUMN phone VARCHAR(11) NULL");
  if(db.queryForObject("SELECT COUNT(*) FROM information_schema.STATISTICS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='users' AND INDEX_NAME='uq_user_phone'",Integer.class)==0)
   db.execute("CREATE UNIQUE INDEX uq_user_phone ON users(phone)");
  db.execute("CREATE TABLE IF NOT EXISTS auth_phone_guards(phone VARCHAR(11) PRIMARY KEY,last_sent TIMESTAMP(3) NULL,window_started TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),send_count INT NOT NULL DEFAULT 0)");
  db.execute("CREATE TABLE IF NOT EXISTS auth_send_limits(client_hash CHAR(64) PRIMARY KEY,window_started TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),send_count INT NOT NULL DEFAULT 0)");
  db.execute("CREATE TABLE IF NOT EXISTS auth_phone_challenges(phone VARCHAR(11) NOT NULL,purpose VARCHAR(15) NOT NULL,code_hash VARCHAR(100) NOT NULL,expires_at TIMESTAMP(3) NOT NULL,attempts INT NOT NULL DEFAULT 0,verified BOOLEAN NOT NULL DEFAULT FALSE,ticket_hash CHAR(64) NULL,ticket_expires_at TIMESTAMP(3) NULL,consumed BOOLEAN NOT NULL DEFAULT FALSE,PRIMARY KEY(phone,purpose))");
 }
}
