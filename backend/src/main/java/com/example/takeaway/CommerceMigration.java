package com.example.takeaway;
import org.springframework.stereotype.Component;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
@Component @Order(1)
public class CommerceMigration implements CommandLineRunner {
 private final JdbcTemplate db;public CommerceMigration(JdbcTemplate db){this.db=db;}
 private void column(String table,String name,String definition){
  if(db.queryForObject("SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME=? AND COLUMN_NAME=?",Integer.class,table,name)==0)db.execute("ALTER TABLE "+table+" ADD COLUMN "+name+" "+definition);
 }
 public void run(String...args){
  column("shops","operating_status","VARCHAR(20) NOT NULL DEFAULT 'OPEN'");column("shops","open_time","VARCHAR(5) NOT NULL DEFAULT '00:00'");column("shops","close_time","VARCHAR(5) NOT NULL DEFAULT '00:00'");column("shops","supports_reservation","BOOLEAN NOT NULL DEFAULT FALSE");
  column("shops","packaging_per_unit","DECIMAL(12,2) NOT NULL DEFAULT 1.00");column("shops","discount_enabled","BOOLEAN NOT NULL DEFAULT TRUE");column("shops","discount_threshold","DECIMAL(12,2) NOT NULL DEFAULT 50.00");column("shops","discount_amount","DECIMAL(12,2) NOT NULL DEFAULT 5.00");
  column("products","on_sale","BOOLEAN NOT NULL DEFAULT TRUE");column("products","discount_eligible","BOOLEAN NOT NULL DEFAULT TRUE");column("products","category","VARCHAR(20) NOT NULL DEFAULT '招牌套餐'");
  column("orders","packaging_fee","DECIMAL(12,2) NOT NULL DEFAULT 0.00");column("orders","discount","DECIMAL(12,2) NOT NULL DEFAULT 0.00");
  column("order_items","sku_id","BIGINT NULL");column("order_items","selection_text","VARCHAR(500) NOT NULL DEFAULT ''");column("order_items","option_ids","TEXT NULL");
  for(var product:db.queryForList("SELECT id FROM products")){
   long id=((Number)product.get("id")).longValue();
   db.update("INSERT IGNORE INTO product_skus(id,product_id,name,extra_price) VALUES(?,?,?,?)",id*10+1,id,"小份",0);
   db.update("INSERT IGNORE INTO product_skus(id,product_id,name,extra_price) VALUES(?,?,?,?)",id*10+2,id,"大份",5);
   String[][] options={{"taste","不辣","0"},{"taste","微辣","0"},{"taste","中辣","0"},{"addon","加蛋","2"},{"addon","加肉","5"},{"drink","矿泉水","0"},{"drink","无糖豆浆","0"}};
   for(int i=0;i<options.length;i++)db.update("INSERT IGNORE INTO product_options(id,product_id,group_key,name,price) VALUES(?,?,?,?,?)",id*100+i+1,id,options[i][0],options[i][1],new java.math.BigDecimal(options[i][2]));
  }
 }
}
