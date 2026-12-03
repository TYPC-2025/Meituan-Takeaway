package com.example.takeaway;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/v1/auth")
public class AccountController {
 private final Accounts accounts;private final Identity auth;
 public AccountController(Accounts accounts,Identity auth){this.accounts=accounts;this.auth=auth;}
 public record Send(@NotNull @Pattern(regexp="^1[3-9][0-9]{9}$")String phone,@NotNull @Pattern(regexp="REGISTER|RESET|BIND")String purpose){}
 public record Verify(@NotNull @Pattern(regexp="^1[3-9][0-9]{9}$")String phone,@NotNull @Pattern(regexp="REGISTER|RESET|BIND")String purpose,@NotNull @Pattern(regexp="[0-9]{6}")String code){}
 public record Finish(@NotNull @Pattern(regexp="^1[3-9][0-9]{9}$")String phone,@NotNull @Pattern(regexp="[a-f0-9]{64}")String ticket,@NotNull @Size(max=64)String password){}
 public record Change(@NotNull @Size(max=100)String oldPassword,@NotNull @Size(max=64)String password){}
 public record Profile(@Size(max=40)String nickname,@Pattern(regexp="^$|男|女|保密")String gender,@Size(max=200)String avatar){}
 public record ChangePhone(@NotNull @Pattern(regexp="^1[3-9][0-9]{9}$")String phone,@NotNull @Pattern(regexp="[a-f0-9]{64}")String ticket){}
 @GetMapping("/capabilities")public Object features(){return accounts.capabilities();}
 @PostMapping("/codes/send")public Object send(@Valid @RequestBody Send body,jakarta.servlet.http.HttpServletRequest request){return accounts.send(body.phone,body.purpose,request.getRemoteAddr());}
 @PostMapping("/codes/verify")public Object verify(@Valid @RequestBody Verify body){return accounts.verify(body.phone,body.purpose,body.code);}
 @PostMapping("/register")public Object register(@Valid @RequestBody Finish body){return accounts.register(body.phone,body.ticket,body.password);}
 @PostMapping("/password/reset")public Object reset(@Valid @RequestBody Finish body){return accounts.reset(body.phone,body.ticket,body.password);}
 @PostMapping("/password/change")public Object change(@RequestHeader(value="Authorization",required=false)String token,@Valid @RequestBody Change body){return accounts.change(token,body.oldPassword,body.password);}
 @GetMapping("/profile")public Object profile(@RequestHeader(value="Authorization",required=false)String token){return accounts.profile(auth.user(token));}
 @PutMapping("/profile")public Object updateProfile(@RequestHeader(value="Authorization",required=false)String token,@Valid @RequestBody Profile body){return accounts.updateProfile(auth.user(token),body.nickname(),body.gender(),body.avatar());}
 @PostMapping("/phone/change")public Object changePhone(@RequestHeader(value="Authorization",required=false)String token,@Valid @RequestBody ChangePhone body){return accounts.changePhone(auth.user(token),body.ticket(),body.phone());}
}
