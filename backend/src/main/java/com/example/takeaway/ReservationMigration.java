package com.example.takeaway;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
@Component @Order(5) public class ReservationMigration implements CommandLineRunner {
 private final JdbcTemplate db;public ReservationMigration(JdbcTemplate db){this.db=db;}
 private void column(String table,String name,String definition){if(db.queryForObject("SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME=? AND COLUMN_NAME=?",Integer.class,table,name)==0)db.execute("ALTER TABLE "+table+" ADD COLUMN "+name+" "+definition);}
 public void run(String...args){
  column("shops","reservation_days","INT NOT NULL DEFAULT 3");column("shops","reservation_lead_minutes","INT NOT NULL DEFAULT 90");column("shops","reservation_capacity","INT NOT NULL DEFAULT 10");column("shops","reservation_prep_minutes","INT NOT NULL DEFAULT 45");column("shops","reservation_cutoff_minutes","INT NOT NULL DEFAULT 90");
  column("orders","reservation_start","TIMESTAMP(3) NULL");column("orders","reservation_end","TIMESTAMP(3) NULL");column("orders","reservation_prep_at","TIMESTAMP(3) NULL");column("orders","reservation_cancel_until","TIMESTAMP(3) NULL");column("orders","reservation_slot_state","VARCHAR(20) NOT NULL DEFAULT 'NONE'");
  db.execute("CREATE TABLE IF NOT EXISTS reservation_slots(shop_id BIGINT NOT NULL,slot_start TIMESTAMP(3) NOT NULL,used INT NOT NULL DEFAULT 0,PRIMARY KEY(shop_id,slot_start),FOREIGN KEY(shop_id) REFERENCES shops(id))");
 }
}
