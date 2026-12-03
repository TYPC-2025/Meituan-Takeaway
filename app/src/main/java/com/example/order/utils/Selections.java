package com.example.order.utils;
import com.example.order.bean.FoodBean;
import java.util.*;
import java.math.BigDecimal;
public final class Selections {
 private Selections(){}
 public static FoodBean choose(FoodBean product,long skuId,List<Long> options){
  FoodBean result=new com.google.gson.Gson().fromJson(new com.google.gson.Gson().toJson(product),FoodBean.class);result.setCount(0);
  if(product.skus==null||product.skus.isEmpty())return result;
  FoodBean.Sku sku=null;for(FoodBean.Sku item:product.skus)if(item.id==skuId||(skuId==0&&sku==null))sku=item;
  if(sku==null||!sku.enabled||!product.onSale)return null;
  result.skuId=sku.id;result.optionIds=new ArrayList<>();List<String> labels=new ArrayList<>();labels.add(sku.name);BigDecimal price=product.getPrice().add(sku.extraPrice);
  List<Long> ids=options==null?new ArrayList<>():new ArrayList<>(options);
  if(options==null&&product.options!=null){for(String group:Arrays.asList("taste","drink"))for(FoodBean.Option option:product.options)if(group.equals(option.group)){ids.add(option.id);break;}}
  Collections.sort(ids);int taste=0,drink=0,addon=0;
  for(Long id:ids){FoodBean.Option found=null;for(FoodBean.Option option:product.options)if(option.id==id)found=option;if(found==null)return null;
   if(found.group.equals("taste"))taste++;if(found.group.equals("drink"))drink++;if(found.group.equals("addon"))addon++;
   price=price.add(found.price);labels.add(found.name);result.optionIds.add(id);
  }
  if(taste!=1||drink!=1||addon>2)return null;
  result.selectionText=android.text.TextUtils.join(" / ",labels);result.setPrice(price);return result;
 }
}
