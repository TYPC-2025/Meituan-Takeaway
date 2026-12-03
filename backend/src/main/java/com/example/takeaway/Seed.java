package com.example.takeaway;
import com.fasterxml.jackson.databind.*;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
@org.springframework.core.annotation.Order(100)
@Component public class Seed implements CommandLineRunner {
 private final JdbcTemplate db;private final ObjectMapper json;
 public Seed(JdbcTemplate db,ObjectMapper json){this.db=db;this.json=json;}
 public void run(String... args)throws Exception{
  BCryptPasswordEncoder encoder=new BCryptPasswordEncoder();
  for(String account:new String[]{"08192977","08192978"})
   db.update("INSERT IGNORE INTO users(account,password_hash) VALUES(?,?)",account,encoder.encode("123456"));
  JsonNode shops=json.readTree(getClass().getResourceAsStream("/catalog.json"));
  for(JsonNode shop:shops){
   db.update("INSERT IGNORE INTO shops(id,name,offer_price,delivery_fee) VALUES(?,?,?,?)",shop.get("id").asLong(),shop.get("shopName").asText(),shop.get("offerPrice").decimalValue(),shop.get("distributionCost").decimalValue());
   for(JsonNode food:shop.get("foodList"))db.update("INSERT IGNORE INTO products(id,shop_id,name,price,image_url,category) VALUES(?,?,?,?,?,?)",food.get("foodId").asLong(),shop.get("id").asLong(),food.get("foodName").asText(),food.get("price").decimalValue(),"http://10.0.2.2:8080/order/"+food.get("foodPic").asText(),food.has("category")?food.get("category").asText():"招牌套餐");
  }
 }
}
