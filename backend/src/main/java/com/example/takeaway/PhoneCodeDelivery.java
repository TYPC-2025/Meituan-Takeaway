package com.example.takeaway;

import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;

/** Replace this adapter with an SMS provider before enabling phone auth in production. */
@Service
public class PhoneCodeDelivery {
 private final boolean demo;
 public PhoneCodeDelivery(Environment env,@Value("${takeaway.auth.demo-codes-enabled:false}")boolean enabled){demo=enabled&&env.matchesProfiles("local-demo");}
 public boolean demo(){return demo;}
 public void requireAvailable(){if(!demo)throw new ApiError(503,"短信服务尚未配置，暂不能发送验证码");}
 public Map<String,Object> send(String phone,String purpose,String code){
  requireAvailable();
  // Deliberately returned only in the explicitly enabled local demo; never written to logs.
  return Map.of("mode","LOCAL_DEMO","demoCode",code,"expiresIn",300,"retryAfter",60,"message","本地演示验证码（不会发送短信）");
 }
}
