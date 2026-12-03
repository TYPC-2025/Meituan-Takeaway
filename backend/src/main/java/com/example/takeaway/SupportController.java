package com.example.takeaway;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.*;
@RestController @RequestMapping("/api/v1/support")
public class SupportController {
 private final Identity auth;private final Support support;
 public SupportController(Identity auth,Support support){this.auth=auth;this.support=support;}
 @PostMapping("/{role:customer|merchant|admin}/login") public Object login(@PathVariable String role,@Valid @RequestBody Controller.Login data){var result=auth.login(data.account(),data.password());try{support.role(((Number)result.get("userId")).longValue(),role);return result;}catch(ApiError e){auth.logout("Bearer "+result.get("token"));throw e;}}
 @GetMapping("/me/{role:customer|merchant|admin}") public Object me(@RequestHeader(value="Authorization",required=false)String token,@PathVariable String role){long user=auth.user(token);support.role(user,role);return java.util.Map.of("userId",user);}
 @GetMapping("/orders") public Object orders(@RequestHeader(value="Authorization",required=false)String token,@RequestParam(defaultValue="0")int page){return support.orders(auth.user(token),page);}
 @GetMapping("/orders/{id}") public Object order(@RequestHeader(value="Authorization",required=false)String token,@PathVariable long id){return support.customerOrder(auth.user(token),id);}
 @PostMapping("/orders/{id}/cases") public Object apply(@RequestHeader(value="Authorization",required=false)String token,@PathVariable long id,@Valid @RequestBody Support.Apply data){return support.apply(auth.user(token),id,data);}
 @GetMapping("/{role:customer|merchant|admin}/cases") public Object cases(@RequestHeader(value="Authorization",required=false)String token,@PathVariable String role,@RequestParam(defaultValue="0")int page){return support.list(auth.user(token),role,page);}
 @PostMapping("/{role:merchant|admin}/cases/{id}/decision") public Object decision(@RequestHeader(value="Authorization",required=false)String token,@PathVariable String role,@PathVariable long id,@Valid @RequestBody Support.Decision data){return support.decide(auth.user(token),role,id,data);}
 @PostMapping("/cases/{id}/appeal") public Object appeal(@RequestHeader(value="Authorization",required=false)String token,@PathVariable long id,@Valid @RequestBody Support.Reason data){return support.appeal(auth.user(token),id,data);}
 @PostMapping("/{role:merchant|admin}/cases/{id}/refund") public Object refund(@RequestHeader(value="Authorization",required=false)String token,@PathVariable String role,@PathVariable long id,@Valid @RequestBody Support.Execute data){return support.execute(auth.user(token),role,id,data);}
 @PostMapping("/orders/{id}/review") public Object review(@RequestHeader(value="Authorization",required=false)String token,@PathVariable long id,@Valid @RequestBody Support.Review data){return support.review(auth.user(token),id,data);}
 @GetMapping("/{role:customer|merchant|admin}/reviews") public Object reviews(@RequestHeader(value="Authorization",required=false)String token,@PathVariable String role,@RequestParam(required=false)Long shopId,@RequestParam(defaultValue="0")int page){return support.reviews(auth.user(token),role,shopId,page);}
 @PostMapping("/reviews/{id}/reply") public Object reply(@RequestHeader(value="Authorization",required=false)String token,@PathVariable long id,@Valid @RequestBody Support.Reason data){return support.reply(auth.user(token),id,data);}
 @PostMapping("/images") public Object upload(@RequestHeader(value="Authorization",required=false)String token,@Valid @RequestBody Support.Upload data){return support.upload(auth.user(token),data);}
 @GetMapping(value="/images/{id}",produces="image/png") public ResponseEntity<byte[]> image(@RequestHeader(value="Authorization",required=false)String token,@PathVariable String id){return ResponseEntity.ok().cacheControl(CacheControl.noStore()).header("X-Content-Type-Options","nosniff").body(support.image(auth.user(token),id));}
}
