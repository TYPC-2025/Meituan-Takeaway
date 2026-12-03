package com.example.takeaway;

import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
import java.util.Map;

@RestController @RequestMapping("/api/v1")
public class MerchantController {
 private final Identity auth;private final Merchant merchant;private final Reservation reservation;
 public MerchantController(Identity auth,Merchant merchant,Reservation reservation){this.auth=auth;this.merchant=merchant;this.reservation=reservation;}
 @GetMapping("/features") public Object features(){return Map.of("demoPayment",merchant.demoEnabled());}
 @PostMapping("/orders/{id}/simulate-pay") public Object pay(@RequestHeader(value="Authorization",required=false)String token,@PathVariable long id){return merchant.pay(auth.user(token),id);}
 @PostMapping("/merchant/auth/login") public Object login(@Valid @RequestBody Controller.Login data){
  var result=auth.login(data.account(),data.password());
  try{merchant.shops(((Number)result.get("userId")).longValue());return result;}
  catch(ApiError e){auth.logout("Bearer "+result.get("token"));throw e;}
 }
 @GetMapping("/merchant/shops") public Object shops(@RequestHeader(value="Authorization",required=false)String token){return merchant.shops(auth.user(token));}
 @GetMapping("/merchant/orders") public Object orders(@RequestHeader(value="Authorization",required=false)String token,@RequestParam long shopId,@RequestParam(defaultValue="ALL")String status,@RequestParam(defaultValue="0")int page,@RequestParam(defaultValue="20")int size){return merchant.list(auth.user(token),shopId,status,page,size);}
 @GetMapping("/merchant/stats") public Object stats(@RequestHeader(value="Authorization",required=false)String token,@RequestParam long shopId){return merchant.stats(auth.user(token),shopId);}
 @GetMapping("/merchant/orders/{id}") public Object detail(@RequestHeader(value="Authorization",required=false)String token,@PathVariable long id){return merchant.detail(auth.user(token),id);}
 @PostMapping("/merchant/orders/{id}/reject") public Object reject(@RequestHeader(value="Authorization",required=false)String token,@PathVariable long id,@Valid @RequestBody Merchant.Reason reason){return merchant.transition(auth.user(token),id,"reject",reason.reason());}
 @PostMapping("/merchant/orders/{id}/{action:accept|start-preparing|ready}") public Object change(@RequestHeader(value="Authorization",required=false)String token,@PathVariable long id,@PathVariable String action){return merchant.transition(auth.user(token),id,action,null);}
 @GetMapping("/merchant/products") public Object products(@RequestHeader(value="Authorization",required=false)String token,@RequestParam long shopId){return merchant.products(auth.user(token),shopId);}
 @PutMapping("/merchant/products/{id}") public Object product(@RequestHeader(value="Authorization",required=false)String token,@PathVariable long id,@Valid @RequestBody Merchant.Product data){merchant.product(auth.user(token),id,data);return Map.of("ok",true);}
 @PutMapping("/merchant/skus/{id}") public Object stock(@RequestHeader(value="Authorization",required=false)String token,@PathVariable long id,@Valid @RequestBody Merchant.Stock data){merchant.stock(auth.user(token),id,data);return Map.of("ok",true);}
 @PutMapping("/merchant/shops/{id}/reservation") public Object reservation(@RequestHeader(value="Authorization",required=false)String token,@PathVariable long id,@Valid @RequestBody Reservation.Config data){return reservation.configure(auth.user(token),id,data);}
 @PutMapping("/merchant/shops/{id}/settings") public Object settings(@RequestHeader(value="Authorization",required=false)String token,@PathVariable long id,@Valid @RequestBody Merchant.Settings data){merchant.settings(auth.user(token),id,data);return Map.of("ok",true);}
}
