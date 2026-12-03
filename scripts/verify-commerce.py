from pathlib import Path
import importlib.util,json,uuid,concurrent.futures,time
spec=importlib.util.spec_from_file_location('base',Path(__file__).with_name('verify-business-api.py'));base=importlib.util.module_from_spec(spec);spec.loader.exec_module(base)
api,sql=base.api,base.sql
checks=[]
def check(name,condition):
 if not condition:raise AssertionError(name)
 checks.append(name);print('PASS:',name,flush=True)
def login(account):return api('POST','auth/login',{'account':account,'password':'123456'})['token']
def main():
 t1,t2=login('08192977'),login('08192978');addresses=[];orders=[]
 original_stock=sql('SELECT stock FROM product_skus WHERE id=111;'); original_price=sql('SELECT price FROM products WHERE id=11;')
 addr={'contactName':'COMMERCE_TEST','phone':'13800138000','region':'上海','detail':'测试路','label':'测试','isDefault':False}
 def preview(token,address,quantity=1,sku=111,options=None):
  item={'productId':11,'quantity':quantity,'skuId':sku,'optionIds':[1101,1106] if options is None else options};body={'shopId':1,'addressId':address,'items':[item]};return body,api('POST','checkout/preview',body,token)
 def create(token,body,quote,expected=200):
  result=api('POST','orders',dict(body,remark='COMMERCE_TEST',requestId=str(uuid.uuid4()),quoteId=quote['quoteId']),token,expected)
  if expected==200:orders.append((token,result['orderId']))
  return result
 try:
  a=api('POST','addresses',addr,t1)['id'];b=api('POST','addresses',addr,t2)['id'];addresses=[(t1,a),(t2,b)]
  body,q=preview(t1,a,2,112,[1102,1104,1106]);check('SKU and addon quote totals',q['subtotal']=='54.00' and q['packagingFee']=='2.00' and q['discount']=='5.00' and q['total']=='53.00')
  order=create(t1,body,q);check('Order snapshots preserve specification and fees',order['total']=='53.00' and '大份' in order['items'][0]['selectionText'] and '加蛋' in order['items'][0]['selectionText'])
  stock_before=int(sql('SELECT stock FROM product_skus WHERE id=112;'));api('POST','orders/'+order['orderId']+'/cancel',{},t1);api('POST','orders/'+order['orderId']+'/cancel',{},t1)
  check('Cancel releases reservation only once',int(sql('SELECT stock FROM product_skus WHERE id=112;'))==stock_before+2)
  body,q=preview(t1,a);sql('UPDATE products SET price=21.00 WHERE id=11;');create(t1,body,q,409);check('Changed price requires fresh confirmation',True);sql('UPDATE products SET price='+original_price+' WHERE id=11;')
  body,q=preview(t1,a);sql("UPDATE checkout_quotes SET expires_at=DATE_SUB(NOW(),INTERVAL 1 MINUTE) WHERE id='"+q['quoteId']+"';");create(t1,body,q,409);check('Expired quote rejected',True)
  for state in ['REST','PAUSED']:
   sql("UPDATE shops SET operating_status='"+state+"' WHERE id=1;");body,q=preview(t1,a);check('Shop '+state+' rejects immediate ordering',not q['allowed']);create(t1,body,q,409)
  sql("UPDATE shops SET operating_status='OPEN',open_time='00:00',close_time='00:00' WHERE id=1;")
  sql('UPDATE products SET on_sale=FALSE WHERE id=11;');body,q=preview(t1,a);check('Off-shelf product blocked',not q['allowed']);sql('UPDATE products SET on_sale=TRUE WHERE id=11;')
  # Business hours and discount eligibility boundaries.
  from datetime import datetime,timedelta,timezone
  local=datetime.now(timezone(timedelta(hours=8)));start=(local+timedelta(hours=2)).strftime('%H:%M');end=(local+timedelta(hours=3)).strftime('%H:%M')
  sql("UPDATE shops SET open_time='"+start+"',close_time='"+end+"' WHERE id=1;");body,q=preview(t1,a);check('Outside opening hours blocked',not q['allowed']);sql("UPDATE shops SET open_time='00:00',close_time='00:00' WHERE id=1;")
  body,q=preview(t1,a,2);check('Packaging and delivery excluded from discount threshold',q['subtotal']=='40.00' and float(q['discount'])==0)
  sql('UPDATE products SET discount_eligible=FALSE WHERE id=11;');body,q=preview(t1,a,3);check('Nonparticipating products excluded from discount',q['subtotal']=='60.00' and float(q['discount'])==0);sql('UPDATE products SET discount_eligible=TRUE WHERE id=11;')
  body,q=preview(t1,a,2,112);check('Exactly 50 gets one nonstacking five-unit discount',q['subtotal']=='50.00' and q['discount']=='5.00' and q['total']=='49.00')
  body,q=preview(t1,a,11);check('Per-SKU purchase cap enforced',not q['allowed'])
  sql('UPDATE product_skus SET stock=0 WHERE id=111;');body,q=preview(t1,a);check('Sold-out SKU blocked',not q['allowed']);create(t1,body,q,409)
  sql('UPDATE product_skus SET stock=1 WHERE id=111;');body1,q1=preview(t1,a);body2,q2=preview(t2,b)
  def race(token,body,quote):
   try:return token,api('POST','orders',dict(body,remark='COMMERCE_RACE',requestId=str(uuid.uuid4()),quoteId=quote['quoteId']),token)
   except AssertionError as e:
    if 'got 409' in str(e):return token,None
    raise
  with concurrent.futures.ThreadPoolExecutor(max_workers=2) as pool:results=list(pool.map(lambda x:race(*x),[(t1,body1,q1),(t2,body2,q2)]))
  winners=[(token,result) for token,result in results if result is not None]
  check('Two users race for last unit: exactly one winner',len(winners)==1 and sql('SELECT stock FROM product_skus WHERE id=111;')=='0')
  token,winner=winners[0];orders.append((token,winner['orderId']));api('POST','orders/'+winner['orderId']+'/cancel',{},token);check('Race winner cancellation restores one unit',sql('SELECT stock FROM product_skus WHERE id=111;')=='1')
  sql('UPDATE product_skus SET stock=100 WHERE id=111;');body,q=preview(t1,a);order=create(t1,body,q);sql('UPDATE orders SET expires_at=DATE_SUB(NOW(),INTERVAL 1 MINUTE) WHERE id='+order['orderId']+';')
  for _ in range(35):
   expired=api('GET','orders/'+order['orderId'],token=t1)
   if expired['status']=='CLOSED':break
   time.sleep(1)
  check('Expiry releases held stock',expired['status']=='CLOSED' and sql('SELECT stock FROM product_skus WHERE id=111;')=='100')
  api('POST','checkout/preview',{'shopId':1,'addressId':a,'items':[{'productId':11,'quantity':1,'skuId':111,'optionIds':[]}]},t1,400);check('Required option groups enforced',True)
  # Different specs are separate lines but stock demand aggregates per SKU.
  body={'shopId':1,'addressId':a,'items':[{'productId':11,'quantity':1,'skuId':111,'optionIds':[1101,1106]},{'productId':11,'quantity':1,'skuId':112,'optionIds':[1102,1104,1107]}]}
  q=api('POST','checkout/preview',body,t1);order=create(t1,body,q);check('Same product distinct variants remain two order lines',len(order['items'])==2)
  result={'passed':len(checks),'checks':checks};(base.ROOT/'docs/commerce-results.json').write_text(json.dumps(result,ensure_ascii=False,indent=2),encoding='utf-8');print('ALL',len(checks),'COMMERCE CHECKS PASSED',flush=True)
 finally:
  for token,oid in orders:
   try:api('POST','orders/'+oid+'/cancel',{},token)
   except Exception:pass
  sql('UPDATE products SET price='+original_price+',on_sale=TRUE,discount_eligible=TRUE WHERE id=11;');sql('UPDATE product_skus SET stock='+original_stock+' WHERE id=111;');sql("UPDATE shops SET operating_status='OPEN',open_time='00:00',close_time='00:00' WHERE id=1;")
  for token,aid in addresses:
   try:api('DELETE','addresses/'+str(aid),token=token)
   except Exception:pass
if __name__=='__main__':main()
