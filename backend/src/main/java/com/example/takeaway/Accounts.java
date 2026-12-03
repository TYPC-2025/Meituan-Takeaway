package com.example.takeaway;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class Accounts {
 private final JdbcTemplate db;private final Identity auth;private final PhoneCodeDelivery codes;
 private final SecureRandom random=new SecureRandom();private final BCryptPasswordEncoder bcrypt=new BCryptPasswordEncoder();
 public Accounts(JdbcTemplate db,Identity auth,PhoneCodeDelivery codes){this.db=db;this.auth=auth;this.codes=codes;}
 public Map<String,Object> capabilities(){return Map.of("demoCodes",codes.demo(),"smsAvailable",codes.demo(),"passwordPolicy","8—64位，包含英文字母和数字，不含空白，UTF-8不超过72字节");}
 private Timestamp timestamp(Instant time){return Timestamp.from(time);}
 private String randomToken(){byte[] bytes=new byte[32];random.nextBytes(bytes);return HexFormat.of().formatHex(bytes);}
 private void phoneLock(String phone){
  db.update("INSERT INTO auth_phone_guards(phone) VALUES(?) ON DUPLICATE KEY UPDATE phone=VALUES(phone)",phone);
  db.queryForObject("SELECT phone FROM auth_phone_guards WHERE phone=? FOR UPDATE",String.class,phone);
 }
 private List<Map<String,Object>> userByPhone(String phone,boolean lock){
  var users=db.queryForList("SELECT * FROM users WHERE phone=? OR account=? ORDER BY id",phone,phone);
  if(lock){List<Map<String,Object>> locked=new ArrayList<>();for(var user:users)locked.add(db.queryForList("SELECT * FROM users WHERE id=? FOR UPDATE",user.get("id")).get(0));return locked;}
  return users;
 }
 private void password(String value){
  if(value==null||value.length()<8||value.length()>64||!value.matches("(?s).*[A-Za-z].*")||!value.matches("(?s).*[0-9].*")||value.codePoints().anyMatch(Character::isWhitespace)||value.getBytes(StandardCharsets.UTF_8).length>72)
   throw new ApiError(400,"密码需8—64位，包含英文字母和数字，不含空白，UTF-8不超过72字节");
 }
 @Transactional(isolation=Isolation.READ_COMMITTED,noRollbackFor=ApiError.class)
 public Map<String,Object> send(String phone,String purpose,String client){
  codes.requireAvailable();
  String ipHash=Identity.hash(client);Instant now=Instant.now();
  db.update("INSERT INTO auth_send_limits(client_hash) VALUES(?) ON DUPLICATE KEY UPDATE client_hash=VALUES(client_hash)",ipHash);
  var ip=db.queryForList("SELECT * FROM auth_send_limits WHERE client_hash=? FOR UPDATE",ipHash).get(0);
  boolean newIpWindow=((Timestamp)ip.get("window_started")).toInstant().isBefore(now.minusSeconds(3600));
  int ipCount=newIpWindow?0:((Number)ip.get("send_count")).intValue();
  if(ipCount>=20)throw new ApiError(429,"此网络发送次数过多，请稍后再试");
  phoneLock(phone);var limit=db.queryForList("SELECT * FROM auth_phone_guards WHERE phone=?",phone).get(0);
  if(limit.get("last_sent")!=null&&((Timestamp)limit.get("last_sent")).toInstant().isAfter(now.minusSeconds(60)))throw new ApiError(429,"发送过于频繁，请60秒后重试");
  boolean newWindow=((Timestamp)limit.get("window_started")).toInstant().isBefore(now.minusSeconds(3600));
  int count=newWindow?0:((Number)limit.get("send_count")).intValue();
  if(count>=5)throw new ApiError(429,"此手机号每小时最多获取5次验证码");
  boolean exists=!userByPhone(phone,false).isEmpty();
  if(purpose.equals("REGISTER")&&exists)throw new ApiError(409,"此手机号已注册，请直接登录或找回密码");
  if(purpose.equals("RESET")&&!exists)throw new ApiError(404,"此手机号尚未注册");
  if(purpose.equals("BIND")&&exists)throw new ApiError(409,"该手机号已被其他账号使用");
  String code=String.format(Locale.ROOT,"%06d",random.nextInt(1000000));
  var result=codes.send(phone,purpose,code);
  db.update("INSERT INTO auth_phone_challenges(phone,purpose,code_hash,expires_at) VALUES(?,?,?,?) ON DUPLICATE KEY UPDATE code_hash=VALUES(code_hash),expires_at=VALUES(expires_at),attempts=0,verified=FALSE,ticket_hash=NULL,ticket_expires_at=NULL,consumed=FALSE",phone,purpose,bcrypt.encode(code),timestamp(now.plusSeconds(300)));
  db.update("UPDATE auth_phone_guards SET last_sent=?,window_started=?,send_count=? WHERE phone=?",timestamp(now),newWindow?timestamp(now):limit.get("window_started"),count+1,phone);
  db.update("UPDATE auth_send_limits SET window_started=?,send_count=? WHERE client_hash=?",newIpWindow?timestamp(now):ip.get("window_started"),ipCount+1,ipHash);
  return result;
 }
 private Map<String,Object> challenge(String phone,String purpose){
  var rows=db.queryForList("SELECT * FROM auth_phone_challenges WHERE phone=? AND purpose=? FOR UPDATE",phone,purpose);
  if(rows.isEmpty())throw new ApiError(400,"请先获取验证码");return rows.get(0);
 }
 @Transactional(isolation=Isolation.READ_COMMITTED,noRollbackFor=ApiError.class)
 public Map<String,Object> verify(String phone,String purpose,String code){
  phoneLock(phone);var c=challenge(phone,purpose);
  if(Boolean.TRUE.equals(c.get("consumed"))||Boolean.TRUE.equals(c.get("verified")))throw new ApiError(409,"验证码已使用，请重新获取");
  if(!((Timestamp)c.get("expires_at")).toInstant().isAfter(Instant.now()))throw new ApiError(400,"验证码已过期，请重新获取");
  int attempts=((Number)c.get("attempts")).intValue();if(attempts>=5)throw new ApiError(429,"验证码错误次数已达上限，请重新获取");
  if(!bcrypt.matches(code,(String)c.get("code_hash"))){
   db.update("UPDATE auth_phone_challenges SET attempts=attempts+1 WHERE phone=? AND purpose=?",phone,purpose);
   throw new ApiError(attempts==4?429:400,attempts==4?"验证码错误次数已达上限，请重新获取":"验证码错误，还可尝试"+(4-attempts)+"次");
  }
  String ticket=randomToken();Instant expires=Instant.now().plusSeconds(300);
  db.update("UPDATE auth_phone_challenges SET verified=TRUE,ticket_hash=?,ticket_expires_at=? WHERE phone=? AND purpose=?",Identity.hash(ticket),timestamp(expires),phone,purpose);
  return Map.of("ticket",ticket,"expiresIn",300,"message","验证通过，请设置新密码");
 }
 private void ticket(String phone,String purpose,String value){
  var c=challenge(phone,purpose);
  if(!Boolean.TRUE.equals(c.get("verified"))||Boolean.TRUE.equals(c.get("consumed"))||c.get("ticket_hash")==null||!Identity.hash(value).equals(c.get("ticket_hash"))||!((Timestamp)c.get("ticket_expires_at")).toInstant().isAfter(Instant.now()))
   throw new ApiError(400,"验证凭证无效、已使用或已过期，请重新获取验证码");
 }
 private void consume(String phone,String purpose){db.update("UPDATE auth_phone_challenges SET consumed=TRUE,ticket_hash=NULL WHERE phone=? AND purpose=?",phone,purpose);}
 @Transactional(isolation=Isolation.READ_COMMITTED)
 public Object register(String phone,String ticket,String secret){
  password(secret);phoneLock(phone);ticket(phone,"REGISTER",ticket);
  if(!userByPhone(phone,true).isEmpty())throw new ApiError(409,"此手机号已注册");
  db.update("INSERT INTO users(account,phone,password_hash) VALUES(?,?,?)",phone,phone,bcrypt.encode(secret));
  consume(phone,"REGISTER");return Map.of("ok",true,"account",phone,"message","注册成功，请登录");
 }
 @Transactional(isolation=Isolation.READ_COMMITTED)
 public Object reset(String phone,String ticket,String secret){
  password(secret);phoneLock(phone);ticket(phone,"RESET",ticket);var users=userByPhone(phone,true);
  if(users.size()!=1)throw new ApiError(404,"手机号不存在");var user=users.get(0);
  if(bcrypt.matches(secret,(String)user.get("password_hash")))throw new ApiError(400,"新密码不能与当前密码相同");
  db.update("UPDATE users SET password_hash=? WHERE id=?",bcrypt.encode(secret),user.get("id"));
  db.update("DELETE FROM sessions WHERE user_id=?",user.get("id"));consume(phone,"RESET");
  return Map.of("ok",true,"message","密码已重置，所有设备需重新登录");
 }
 @Transactional(isolation=Isolation.READ_COMMITTED)
 public Object change(String authorization,String old,String secret){
  password(secret);long id=auth.user(authorization);
  var snapshot=db.queryForList("SELECT phone FROM users WHERE id=?",id).get(0);
  if(snapshot.get("phone")!=null)phoneLock((String)snapshot.get("phone"));
  var user=db.queryForList("SELECT * FROM users WHERE id=? FOR UPDATE",id).get(0);
  // A reset may have revoked this session while waiting for the user lock.
  auth.user(authorization);
  if(!bcrypt.matches(old,(String)user.get("password_hash")))throw new ApiError(400,"当前密码不正确");
  if(bcrypt.matches(secret,(String)user.get("password_hash")))throw new ApiError(400,"新密码不能与当前密码相同");
  db.update("UPDATE users SET password_hash=? WHERE id=?",bcrypt.encode(secret),id);
  db.update("DELETE FROM sessions WHERE user_id=?",id);
  if(user.get("phone")!=null)db.update("UPDATE auth_phone_challenges SET consumed=TRUE,ticket_hash=NULL WHERE phone=?",user.get("phone"));
  return Map.of("ok",true,"message","密码已修改，所有设备需重新登录");
 }
 public Map<String,Object> profile(long id){
  var u=db.queryForList("SELECT account,phone,nickname,gender,avatar FROM users WHERE id=?",id).get(0);
  Map<String,Object> out=new LinkedHashMap<>();
  out.put("account",u.get("account"));out.put("phone",u.get("phone"));
  out.put("nickname",u.get("nickname")==null?"":u.get("nickname"));
  out.put("gender",u.get("gender")==null?"":u.get("gender"));
  out.put("avatar",u.get("avatar")==null?"":u.get("avatar"));
  return out;
 }
 @Transactional public Map<String,Object> updateProfile(long id,String nickname,String gender,String avatar){
  if(nickname!=null&&nickname.trim().length()>40)throw new ApiError(400,"昵称最长40字");
  if(gender!=null&&!List.of("","男","女","保密").contains(gender))throw new ApiError(400,"性别取值无效");
  if(avatar!=null&&avatar.length()>200)throw new ApiError(400,"头像地址过长");
  db.update("UPDATE users SET nickname=?,gender=?,avatar=? WHERE id=?",nickname==null?"":nickname.trim(),gender==null?"":gender,avatar==null?"":avatar,id);
  return profile(id);
 }
 @Transactional(isolation=Isolation.READ_COMMITTED) public Object changePhone(long id,String ticket,String newPhone){
  if(newPhone==null||!newPhone.matches("^1[3-9]\\d{9}$"))throw new ApiError(400,"手机号格式不正确");
  ticket(newPhone,"BIND",ticket);
  var existing=userByPhone(newPhone,false);
  if(!existing.isEmpty()&&existing.stream().noneMatch(u->((Number)u.get("id")).longValue()==id))throw new ApiError(409,"该手机号已被其他账号使用");
  db.update("UPDATE users SET phone=?,account=? WHERE id=?",newPhone,newPhone,id);
  consume(newPhone,"BIND");
  return Map.of("ok",true,"phone",newPhone,"message","手机号已换绑");
 }
}
