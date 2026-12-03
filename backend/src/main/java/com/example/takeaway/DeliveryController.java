package com.example.takeaway;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
import java.util.Map;
@RestController @RequestMapping("/api/v1")
public class DeliveryController {
 private final Identity auth;private final Delivery delivery;
 public DeliveryController(Identity auth,Delivery delivery){this.auth=auth;this.delivery=delivery;}
 @PostMapping({"/rider/auth/login","/dispatch/auth/login"}) public Object login(@Valid @RequestBody Controller.Login body,jakarta.servlet.http.HttpServletRequest request){var result=auth.login(body.account(),body.password());try{long user=((Number)result.get("userId")).longValue();if(request.getRequestURI().contains("/dispatch/"))delivery.admin(user);else delivery.rider(user);return result;}catch(ApiError e){auth.logout("Bearer "+result.get("token"));throw e;}}
 @GetMapping("/rider/me") public Object me(@RequestHeader(value="Authorization",required=false)String token){return delivery.rider(auth.user(token));}
 @PostMapping("/rider/availability") public Object availability(@RequestHeader(value="Authorization",required=false)String token,@Valid @RequestBody Delivery.Availability data){return delivery.availability(auth.user(token),data.online());}
 @PostMapping("/rider/location") public Object location(@RequestHeader(value="Authorization",required=false)String token,@Valid @RequestBody Delivery.Location data){return delivery.location(auth.user(token),data);}
 @GetMapping("/rider/tasks") public Object tasks(@RequestHeader(value="Authorization",required=false)String token,@RequestParam(defaultValue="false")boolean history){return delivery.riderTasks(auth.user(token),history);}
 @GetMapping("/rider/tasks/{id}") public Object task(@RequestHeader(value="Authorization",required=false)String token,@PathVariable long id){return delivery.riderDetail(auth.user(token),id);}
 @PostMapping({"/rider/tasks/{id}/{action:accept|arrive|pickup}"}) public Object action(@RequestHeader(value="Authorization",required=false)String token,@PathVariable long id,@PathVariable String action){return delivery.action(auth.user(token),id,action,null,null);}
@PostMapping("/rider/tasks/{id}/complete") public Object complete(@RequestHeader(value="Authorization",required=false)String token,@PathVariable long id,@RequestBody(required=false) Delivery.Completion body){return delivery.action(auth.user(token),id,"complete",null,body==null?null:body.code());}
 @PostMapping({"/rider/tasks/{id}/{action:decline|exception}"}) public Object reason(@RequestHeader(value="Authorization",required=false)String token,@PathVariable long id,@PathVariable String action,@Valid @RequestBody Delivery.Reason reason){return delivery.action(auth.user(token),id,action,reason.reason(),null);}
 @GetMapping("/dispatch/dashboard") public Object dashboard(@RequestHeader(value="Authorization",required=false)String token,@RequestParam(defaultValue="0")int page,@RequestParam(defaultValue="20")int size){return delivery.dashboard(auth.user(token),page,size);}
 @PostMapping("/dispatch/tasks/{id}/assign") public Object assign(@RequestHeader(value="Authorization",required=false)String token,@PathVariable long id,@Valid @RequestBody Delivery.Assign data){return delivery.assign(auth.user(token),id,data);}
 @PostMapping("/dispatch/tasks/{id}/resolve") public Object resolve(@RequestHeader(value="Authorization",required=false)String token,@PathVariable long id,@Valid @RequestBody Delivery.Reason reason){return delivery.resolve(auth.user(token),id,reason.reason());}
 @PostMapping("/dispatch/tasks/{id}/unassign") public Object unassign(@RequestHeader(value="Authorization",required=false)String token,@PathVariable long id,@Valid @RequestBody Delivery.Reason reason){return delivery.unassign(auth.user(token),id,reason.reason());}
@PostMapping("/dispatch/tasks/{id}/terminate") public Object terminate(@RequestHeader(value="Authorization",required=false)String token,@PathVariable long id,@Valid @RequestBody Delivery.Terminate body){return delivery.terminate(auth.user(token),id,body);}
 @PostMapping("/dispatch/tasks/{id}/demo-route") public Object route(@RequestHeader(value="Authorization",required=false)String token,@PathVariable long id){return delivery.demoRoute(auth.user(token),id);}
 @GetMapping("/dispatch/tasks/{id}/trajectory") public Object trajectory(@RequestHeader(value="Authorization",required=false)String token,@PathVariable long id){return delivery.trajectory(auth.user(token),id);}
 @PutMapping("/dispatch/config") public Object config(@RequestHeader(value="Authorization",required=false)String token,@Valid @RequestBody Delivery.Config data){return delivery.config(auth.user(token),data);}
 @PutMapping("/dispatch/shops/{id}/pickup") public Object pickup(@RequestHeader(value="Authorization",required=false)String token,@PathVariable long id,@Valid @RequestBody Delivery.Pickup data){return delivery.pickup(auth.user(token),id,data);}
 @PutMapping("/dispatch/shops/{id}/radius") public Object radius(@RequestHeader(value="Authorization",required=false)String token,@PathVariable long id,@Valid @RequestBody Delivery.Radius data){return delivery.radius(auth.user(token),id,data);}
 @PostMapping("/dispatch/run") public Object run(@RequestHeader(value="Authorization",required=false)String token){return delivery.run(auth.user(token));}
 @GetMapping("/orders/{id}/delivery") public Object tracking(@RequestHeader(value="Authorization",required=false)String token,@PathVariable long id){return delivery.tracking(auth.user(token),id);}
}
