package com.example.takeaway;
import org.springframework.stereotype.Service;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import java.security.*;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;
@Service public class Identity {
 private final JdbcTemplate db;public Identity(JdbcTemplate db){this.db=db;}
 static String hash(String input){try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(input.getBytes(StandardCharsets.UTF_8)));}catch(Exception e){throw new IllegalStateException(e);}}
 @org.springframework.transaction.annotation.Transactional(isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
 public Map<String,Object> login(String account,String password){
  var ids=db.queryForList("SELECT id FROM users WHERE account=?",account);
  var rows=ids.isEmpty()?java.util.List.<java.util.Map<String,Object>>of():db.queryForList("SELECT * FROM users WHERE id=? FOR UPDATE",ids.get(0).get("id"));
  if(rows.isEmpty()||!new BCryptPasswordEncoder().matches(password,(String)rows.get(0).get("password_hash")))throw new ApiError(401,"账号或密码错误");
  long user=((Number)rows.get(0).get("id")).longValue();byte[] bytes=new byte[32];new SecureRandom().nextBytes(bytes);String token=HexFormat.of().formatHex(bytes);
  Instant expires=Instant.now().plusSeconds(86400);
  db.update("INSERT INTO sessions(token_hash,user_id,expires_at) VALUES(?,?,?)",hash(token),user,java.sql.Timestamp.from(expires));
  return Map.of("token",token,"userId",user,"account",account,"expiresAt",expires.toString());
 }
 public long user(String authorization){
  if(authorization==null||!authorization.startsWith("Bearer "))throw new ApiError(401,"请先登录");
  var users=db.queryForList("SELECT user_id FROM sessions WHERE token_hash=? AND expires_at>CURRENT_TIMESTAMP",hash(authorization.substring(7)));
  if(users.isEmpty())throw new ApiError(401,"登录已过期，请重新登录");return ((Number)users.get(0).get("user_id")).longValue();
 }
 public void logout(String authorization){user(authorization);db.update("DELETE FROM sessions WHERE token_hash=?",hash(authorization.substring(7)));}
}
