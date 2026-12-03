package com.example.takeaway;
import org.springframework.web.bind.annotation.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;
@RestController @RequestMapping("/api/v1")
public class Controller {
 private final Identity auth;private final Business business;private final Commerce commerce;private final Reservation reservation;
 public Controller(Identity auth,Business business,Commerce commerce,Reservation reservation){this.auth=auth;this.business=business;this.commerce=commerce;this.reservation=reservation;}
 public record Login(@NotBlank @Size(max=40) String account,@NotBlank @Size(max=100) String password){}
 @GetMapping("/health") public Object health(){return Map.of("status","UP");}
 @PostMapping("/auth/login") public Object login(@Valid @RequestBody Login body){return auth.login(body.account(),body.password());}
 @GetMapping("/auth/me") public Object me(@RequestHeader(value="Authorization",required=false)String token){return Map.of("userId",auth.user(token));}
 @PostMapping("/auth/logout") public Object logout(@RequestHeader(value="Authorization",required=false)String token){auth.logout(token);return Map.of("ok",true);}
 @GetMapping("/addresses") public Object addresses(@RequestHeader(value="Authorization",required=false)String token){return business.addresses(auth.user(token));}
 @PostMapping("/addresses") public Object createAddress(@RequestHeader(value="Authorization",required=false)String token,@Valid @RequestBody Business.Address data){return business.saveAddress(auth.user(token),null,data);}
 @PutMapping("/addresses/{id}") public Object saveAddress(@RequestHeader(value="Authorization",required=false)String token,@PathVariable long id,@Valid @RequestBody Business.Address data){return business.saveAddress(auth.user(token),id,data);}
 @DeleteMapping("/addresses/{id}") public Object deleteAddress(@RequestHeader(value="Authorization",required=false)String token,@PathVariable long id){business.deleteAddress(auth.user(token),id);return Map.of("ok",true);}
 @PostMapping("/addresses/{id}/default") public Object defaultAddress(@RequestHeader(value="Authorization",required=false)String token,@PathVariable long id){business.defaultAddress(auth.user(token),id);return Map.of("ok",true);}
 @GetMapping("/shops/{id}/reservation-slots") public Object slots(@PathVariable long id){return reservation.slots(id);}
 @GetMapping("/coupons") public Object coupons(@RequestHeader(value="Authorization",required=false)String token){return commerce.coupons(auth.user(token));}
 @PostMapping("/checkout/preview") public Object preview(@RequestHeader(value="Authorization",required=false)String token,@Valid @RequestBody Business.Preview data){return commerce.preview(auth.user(token),data);}
 @GetMapping("/catalog/shop_list_data.json") public Object catalog(){return commerce.catalog();}
 @GetMapping("/catalog/banner_list_data.json") public Object banners(){return commerce.banners();}
 @PostMapping("/orders") public Object create(@RequestHeader(value="Authorization",required=false)String token,@Valid @RequestBody Business.Create data){return business.create(auth.user(token),data);}
 @GetMapping("/orders") public Object list(@RequestHeader(value="Authorization",required=false)String token,@RequestParam(defaultValue="ALL")String status,@RequestParam(defaultValue="0")int page,@RequestParam(defaultValue="20")int size){return business.list(auth.user(token),status,page,size);}
 @GetMapping("/orders/by-request/{request}") public Object byRequest(@RequestHeader(value="Authorization",required=false)String token,@PathVariable String request){return business.byRequest(auth.user(token),request);}
 @GetMapping("/orders/{id}") public Object detail(@RequestHeader(value="Authorization",required=false)String token,@PathVariable long id){return business.detail(auth.user(token),id);}
 @PostMapping("/orders/{id}/cancel") public Object cancel(@RequestHeader(value="Authorization",required=false)String token,@PathVariable long id){return business.cancel(auth.user(token),id);}
 @PostMapping("/orders/{id}/confirm-receipt") public Object confirmReceipt(@RequestHeader(value="Authorization",required=false)String token,@PathVariable long id){return business.confirmReceipt(auth.user(token),id);}
}
