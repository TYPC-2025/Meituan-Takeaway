package com.example.takeaway;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.jdbc.core.JdbcTemplate;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.*;
import java.util.*;
import java.math.BigDecimal;
import java.time.*;

@Service public class Commerce {
 private final JdbcTemplate db;private final ObjectMapper json;private final Reservation reservation;
 public Commerce(JdbcTemplate db,ObjectMapper json,Reservation reservation){this.db=db;this.json=json;this.reservation=reservation;}
 private static BigDecimal decimal(Object x){return (BigDecimal)x;}
 private static boolean flag(Object x){return Boolean.TRUE.equals(x)||(x instanceof Number&&((Number)x).intValue()!=0);}
 public String status(Map<String,Object> shop){
  String mode=(String)shop.get("operating_status");if(!"OPEN".equals(mode))return "PAUSED".equals(mode)?"暂停接单":"休息中";
  LocalTime start=LocalTime.parse((String)shop.get("open_time")),end=LocalTime.parse((String)shop.get("close_time")),now=LocalTime.now(ZoneId.of("Asia/Shanghai"));
  boolean open=start.equals(end)||(start.isBefore(end)?!now.isBefore(start)&&now.isBefore(end):!now.isBefore(start)||now.isBefore(end));return open?"营业中":"休息中";
 }
 public record Line(long productId,long skuId,String name,String selection,List<Long> optionIds,BigDecimal price,int quantity,BigDecimal amount,String image,boolean eligible){}
 public record Evaluation(List<Line> lines,Map<Long,Integer> quantities,BigDecimal subtotal,BigDecimal packagingFee,BigDecimal deliveryFee,BigDecimal discount,BigDecimal couponDiscount,BigDecimal total,boolean meetsMinimum,boolean allowed,List<String> reasons,String inputHash,String priceHash,Double deliveryDistanceKm,BigDecimal deliveryRadiusKm){}
 private String hash(Object input){try{return Identity.hash(json.writeValueAsString(input));}catch(Exception e){throw new IllegalStateException(e);}}
 public Evaluation evaluate(long user,Business.Preview request,boolean lock){
  var shops=db.queryForList("SELECT * FROM shops WHERE id=?"+(lock?" FOR UPDATE":""),request.shopId());if(shops.isEmpty())throw new ApiError(404,"店铺不存在");var shop=shops.get(0);
  var addresses=db.queryForList("SELECT * FROM user_addresses WHERE id=? AND user_id=?",request.addressId(),user);if(addresses.isEmpty())throw new ApiError(404,"地址不存在");var address=addresses.get(0);
  List<String> reasons=new ArrayList<>();Double distanceKm=null;BigDecimal radius=decimal(shop.get("delivery_radius_km"));
  Object slat=shop.get("pickup_latitude"),slon=shop.get("pickup_longitude"),alat=address.get("latitude"),alon=address.get("longitude");
  if(slat==null||slon==null)reasons.add("商家尚未配置取餐点坐标，暂无法判断配送范围");
  else if(alat==null||alon==null)reasons.add("收货地址缺少坐标，请编辑地址并选择地点");
  else {double lat1=((Number)slat).doubleValue(),lon1=((Number)slon).doubleValue(),lat2=((Number)alat).doubleValue(),lon2=((Number)alon).doubleValue();double a=Math.sin(Math.toRadians(lat2-lat1)/2),b=Math.sin(Math.toRadians(lon2-lon1)/2),h=a*a+Math.cos(Math.toRadians(lat1))*Math.cos(Math.toRadians(lat2))*b*b;distanceKm=6371*2*Math.asin(Math.sqrt(Math.min(1,h)));if(distanceKm>radius.doubleValue())reasons.add("收货地址超出商家直线配送范围");}
  Instant selectedSlot=reservation.validate(shop,request.reservationStart());if(reservation.full(request.shopId(),selectedSlot,shop))reasons.add("该预约时段已满，请重新选择");
  if((request.reservationStart()==null||request.reservationStart().isBlank())&&!status(shop).equals("营业中"))reasons.add("店铺"+status(shop)+"，暂不接受即时订单");
  List<Business.Item> sorted=new ArrayList<>(request.items());sorted.sort(Comparator.comparingLong(Business.Item::productId).thenComparingLong(i->i.skuId()==null?0:i.skuId()));
  List<Line> lines=new ArrayList<>();Map<Long,Integer> quantities=new TreeMap<>();Map<Long,Map<String,Object>> skuRows=new TreeMap<>();Set<String> combinations=new HashSet<>();List<Object> normalized=new ArrayList<>();
  BigDecimal subtotal=BigDecimal.ZERO,eligible=BigDecimal.ZERO;int totalCount=0;
  for(var item:sorted){
   var ps=db.queryForList("SELECT * FROM products WHERE id=? AND shop_id=?"+(lock?" FOR UPDATE":""),item.productId(),request.shopId());if(ps.isEmpty())throw new ApiError(400,"商品不存在或不属于当前店铺");var product=ps.get(0);
   if(!flag(product.get("on_sale")))reasons.add(product.get("name")+"已下架");
   var skus=db.queryForList("SELECT * FROM product_skus WHERE product_id=? ORDER BY id"+(lock?" FOR UPDATE":""),item.productId());if(skus.isEmpty())throw new ApiError(400,"商品没有可选规格");
   long skuId=item.skuId()==null?((Number)skus.get(0).get("id")).longValue():item.skuId();
   var sku=skus.stream().filter(s->((Number)s.get("id")).longValue()==skuId).findFirst().orElseThrow(()->new ApiError(400,"规格不属于当前商品"));skuRows.put(skuId,sku);
   var options=db.queryForList("SELECT * FROM product_options WHERE product_id=? AND enabled=TRUE ORDER BY id"+(lock?" FOR UPDATE":""),item.productId());
   List<Long> ids=item.optionIds()==null?new ArrayList<>():new ArrayList<>(item.optionIds());
   // Legacy callers without selection fields receive the default small/non-spicy/water combination.
   if(item.optionIds()==null){for(String group:List.of("taste","drink"))options.stream().filter(o->group.equals(o.get("group_key"))).findFirst().ifPresent(o->ids.add(((Number)o.get("id")).longValue()));}
   Collections.sort(ids);if(new HashSet<>(ids).size()!=ids.size())throw new ApiError(400,"选项重复");
   int tastes=0,drinks=0,addons=0;BigDecimal price=decimal(product.get("price")).add(decimal(sku.get("extra_price")));List<String> labels=new ArrayList<>();labels.add((String)sku.get("name"));
   for(long id:ids){var option=options.stream().filter(o->((Number)o.get("id")).longValue()==id).findFirst().orElseThrow(()->new ApiError(400,"选项不存在或不属于当前商品"));
    switch((String)option.get("group_key")){case "taste"->tastes++;case "drink"->drinks++;case "addon"->addons++;default->throw new ApiError(400,"选项分组无效");}
    price=price.add(decimal(option.get("price")));labels.add((String)option.get("name"));
   }
   if(tastes!=1||drinks!=1||addons>2)throw new ApiError(400,"口味与饮料各选1项，加料最多2项");
   String key=item.productId()+":"+skuId+":"+ids;if(!combinations.add(key))throw new ApiError(400,"重复规格组合请合并数量");
   quantities.merge(skuId,item.quantity(),Integer::sum);normalized.add(List.of(item.productId(),skuId,ids,item.quantity()));
   BigDecimal amount=price.multiply(BigDecimal.valueOf(item.quantity()));subtotal=subtotal.add(amount);if(flag(product.get("discount_eligible")))eligible=eligible.add(amount);totalCount+=item.quantity();
   lines.add(new Line(item.productId(),skuId,(String)product.get("name"),String.join(" / ",labels),ids,price,item.quantity(),amount,(String)product.get("image_url"),flag(product.get("discount_eligible"))));
  }
  for(var entry:quantities.entrySet()){var sku=skuRows.get(entry.getKey());if(!flag(sku.get("enabled"))||((Number)sku.get("stock")).intValue()<entry.getValue())reasons.add(sku.get("name")+"库存不足或已售罄");if(entry.getValue()>((Number)sku.get("max_quantity")).intValue())reasons.add(sku.get("name")+"超过单次购买上限");}
  boolean minimum=subtotal.compareTo(decimal(shop.get("offer_price")))>=0;if(!minimum)reasons.add("商品金额未达到起送价");
  BigDecimal pack=decimal(shop.get("packaging_per_unit")).multiply(BigDecimal.valueOf(totalCount)),fee=decimal(shop.get("delivery_fee")),discount=BigDecimal.ZERO;
  if(flag(shop.get("discount_enabled"))&&eligible.compareTo(decimal(shop.get("discount_threshold")))>=0)discount=decimal(shop.get("discount_amount")).min(eligible);
  BigDecimal couponDiscount=BigDecimal.ZERO;
  if(request.couponId()!=null){
   var coupons=db.queryForList("SELECT * FROM user_coupons WHERE id=? AND user_id=? AND status='UNUSED'",request.couponId(),user);
   if(coupons.isEmpty())throw new ApiError(400,"优惠券不存在或已使用");
   var coupon=coupons.get(0);
   if(subtotal.compareTo(decimal(coupon.get("threshold")))<0)throw new ApiError(400,"未达到该券使用门槛（满"+decimal(coupon.get("threshold")).toPlainString()+"可用）");
   BigDecimal payable=subtotal.add(pack).add(fee).subtract(discount);
   couponDiscount=decimal(coupon.get("amount")).min(payable);
  }
  BigDecimal total=subtotal.add(pack).add(fee).subtract(discount).subtract(couponDiscount);if(total.signum()<0||total.compareTo(new BigDecimal("99999999.99"))>0)throw new ApiError(400,"订单金额超限");
  String input=hash(List.of(request.shopId(),request.addressId(),normalized,String.valueOf(request.reservationStart())));
  List<Object> prices=new ArrayList<>();for(Line line:lines)prices.add(List.of(line.productId,line.skuId,line.name,line.selection,line.price,line.quantity,line.amount));
  String signature=hash(List.of(prices,pack,fee,discount,total,address.get("contact_name"),address.get("region"),address.get("detail"),address.get("phone"),String.valueOf(address.get("latitude")),String.valueOf(address.get("longitude")),String.valueOf(slat),String.valueOf(slon),radius,shop.get("offer_price"),String.valueOf(shop.get("supports_reservation")),shop.get("reservation_days"),shop.get("reservation_lead_minutes"),shop.get("reservation_capacity"),shop.get("reservation_prep_minutes"),shop.get("reservation_cutoff_minutes")));
  return new Evaluation(lines,quantities,subtotal,pack,fee,discount,couponDiscount,total,minimum,reasons.isEmpty(),reasons,input,signature,distanceKm,radius);
 }
 @Transactional public Map<String,Object> preview(long user,Business.Preview request){
  Evaluation value=evaluate(user,request,false);String id=UUID.randomUUID().toString();Instant expires=Instant.now().plusSeconds(120);
  db.update("INSERT INTO checkout_quotes(id,user_id,input_hash,price_hash,expires_at) VALUES(?,?,?,?,?)",id,user,value.inputHash,value.priceHash,java.sql.Timestamp.from(expires));
  Map<String,Object> out=new LinkedHashMap<>();out.put("quoteId",id);out.put("expiresAt",expires.toString());out.put("subtotal",value.subtotal.toPlainString());out.put("packagingFee",value.packagingFee.toPlainString());out.put("deliveryFee",value.deliveryFee.toPlainString());out.put("discount",value.discount.toPlainString());out.put("couponDiscount",value.couponDiscount.toPlainString());out.put("couponId",request.couponId());out.put("total",value.total.toPlainString());out.put("meetsMinimum",value.meetsMinimum);out.put("allowed",value.allowed);out.put("reasons",value.reasons);out.put("items",value.lines);
  out.put("deliveryDistanceKm",value.deliveryDistanceKm);out.put("deliveryRadiusKm",value.deliveryRadiusKm.toPlainString());out.put("distanceRule","WGS84直线距离；演示按商家固定配送费，未接入道路耗时分档");
  out.put("discountRule","仅参加活动的商品金额（含规格与加料）满50减5；包装费、配送费不计门槛；优惠券在店铺满减后抵扣");out.put("coupons",coupons(user));return out;
 }
 public List<Map<String,Object>> coupons(long user){
  List<Map<String,Object>> out=new ArrayList<>();
  for(var row:db.queryForList("SELECT id,code,title,threshold,amount,status,used_at FROM user_coupons WHERE user_id=? ORDER BY status='UNUSED' DESC,id DESC",user)){
   Map<String,Object> c=new LinkedHashMap<>();c.put("id",row.get("id"));c.put("code",row.get("code"));c.put("title",row.get("title"));c.put("threshold",decimal(row.get("threshold")).toPlainString());c.put("amount",decimal(row.get("amount")).toPlainString());c.put("status",row.get("status"));c.put("usedAt",row.get("used_at"));out.add(c);
  }return out;
 }
 public Evaluation verify(long user,Business.Create request){
  var quotes=db.queryForList("SELECT * FROM checkout_quotes WHERE id=? AND user_id=?",request.quoteId(),user);if(quotes.isEmpty())throw new ApiError(409,"报价不存在，请重新预览确认");var quote=quotes.get(0);
  if(!((java.sql.Timestamp)quote.get("expires_at")).toInstant().isAfter(Instant.now()))throw new ApiError(409,"报价已过期，请重新预览确认");
  Evaluation current=evaluate(user,new Business.Preview(request.shopId(),request.addressId(),request.items(),request.reservationStart(),request.couponId()),true);
  if(!current.allowed)throw new ApiError(409,String.join("；",current.reasons));
  if(!current.inputHash.equals(quote.get("input_hash"))||!current.priceHash.equals(quote.get("price_hash")))throw new ApiError(409,"价格、商品或收货信息已变化，请重新预览并确认最新金额");
  return current;
 }
 public void reserve(long order,Evaluation value){
  for(var entry:value.quantities.entrySet()){
   int count=db.update("UPDATE product_skus SET stock=stock-? WHERE id=? AND enabled=TRUE AND stock>=?",entry.getValue(),entry.getKey(),entry.getValue());
   if(count!=1)throw new ApiError(409,"库存已变化，请重新选择商品");
   db.update("INSERT INTO inventory_reservations(order_id,sku_id,quantity,state) VALUES(?,?,?,'HELD')",order,entry.getKey(),entry.getValue());
  }
 }
 public void release(long order){
  for(var row:db.queryForList("SELECT * FROM inventory_reservations WHERE order_id=? ORDER BY sku_id",order)){
   if(db.update("UPDATE inventory_reservations SET state='RELEASED' WHERE order_id=? AND sku_id=? AND state='HELD'",order,row.get("sku_id"))==1)db.update("UPDATE product_skus SET stock=stock+? WHERE id=?",row.get("quantity"),row.get("sku_id"));
  }
 }
 public List<Map<String,Object>> skus(long product){List<Map<String,Object>> out=new ArrayList<>();for(var row:db.queryForList("SELECT * FROM product_skus WHERE product_id=? ORDER BY id",product))out.add(Map.of("id",row.get("id"),"name",row.get("name"),"extraPrice",row.get("extra_price"),"stock",row.get("stock"),"maxQuantity",row.get("max_quantity"),"enabled",flag(row.get("enabled"))));return out;}
 public List<Map<String,Object>> options(long product){List<Map<String,Object>> out=new ArrayList<>();for(var row:db.queryForList("SELECT * FROM product_options WHERE product_id=? AND enabled=TRUE ORDER BY id",product))out.add(Map.of("id",row.get("id"),"group",row.get("group_key"),"name",row.get("name"),"price",row.get("price")));return out;}
 public ArrayNode catalog(){
  try{
   ArrayNode shops=(ArrayNode)json.readTree(getClass().getResourceAsStream("/catalog.json"));
   for(var node:shops){ObjectNode shop=(ObjectNode)node;long id=shop.get("id").asLong();var found=db.queryForList("SELECT * FROM shops WHERE id=?",id);if(found.isEmpty())continue;var row=found.get(0);
    shop.put("shopName",(String)row.get("name"));shop.put("offerPrice",decimal(row.get("offer_price")));shop.put("distributionCost",decimal(row.get("delivery_fee")));shop.put("operatingStatus",status(row));shop.put("businessHours",row.get("open_time").equals(row.get("close_time"))?"全天":row.get("open_time")+"–"+row.get("close_time"));shop.put("supportsReservation",flag(row.get("supports_reservation")));
    for(String field:List.of("shopPic","bannerPic"))if(shop.has(field)&&!shop.get(field).asText().startsWith("http"))shop.put(field,"http://10.0.2.2:8080/order/"+shop.get(field).asText());
    shop.put("welfare","商品满50减5 · 包装费每份1元");
    ArrayNode foods=(ArrayNode)shop.get("foodList");for(var foodNode:foods){ObjectNode food=(ObjectNode)foodNode;long pid=food.get("foodId").asLong();var ps=db.queryForList("SELECT * FROM products WHERE id=?",pid);if(ps.isEmpty()){food.put("onSale",false);continue;}var product=ps.get(0);
     food.put("foodName",(String)product.get("name"));food.put("price",decimal(product.get("price")));food.put("foodPic",(String)product.get("image_url"));food.put("onSale",flag(product.get("on_sale")));food.put("category",product.get("category")==null?"招牌套餐":String.valueOf(product.get("category")));food.set("skus",json.valueToTree(skus(pid)));food.set("options",json.valueToTree(options(pid)));
    }
   }return shops;
  }catch(java.io.IOException e){throw new IllegalStateException(e);}
 }
 public ArrayNode banners(){ArrayNode result=json.createArrayNode();for(var shop:catalog()){ObjectNode banner=result.addObject();banner.put("shopId",shop.get("id").asLong());banner.put("imageUrl",shop.get("bannerPic").asText());}return result;}
}
