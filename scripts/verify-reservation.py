from pathlib import Path
import importlib.util,uuid,concurrent.futures,json
from datetime import datetime,timezone,timedelta
spec=importlib.util.spec_from_file_location('base',Path(__file__).with_name('verify-business-api.py'));base=importlib.util.module_from_spec(spec);spec.loader.exec_module(base)
api,sql=base.api,base.sql
checks=[]
def check(label,value):
 if not value:raise AssertionError(label)
 checks.append(label);print('PASS:',label,flush=True)
def login(account):return api('POST','auth/login',{'account':account,'password':'123456'})['token']
def main():
 u,v,m=login('08192977'),login('08192978'),login('merchant1');original=sql("SELECT CONCAT_WS('|',supports_reservation,reservation_days,reservation_lead_minutes,reservation_capacity,reservation_prep_minutes,reservation_cutoff_minutes,IFNULL(pickup_latitude,'NULL'),IFNULL(pickup_longitude,'NULL'),delivery_radius_km,operating_status,open_time,close_time) FROM shops WHERE id=1;").split('|');addresses=[];orders=[]
 addr={'contactName':'RESERVATION_TEST','phone':'13800138000','region':'上海','detail':'预约测试路1号','label':'测试','isDefault':False,'latitude':31.2305,'longitude':121.4738}
 def quote(token,aid,slot=None,expected=200):
  body={'shopId':1,'addressId':aid,'items':[{'productId':11,'quantity':1}]}
  if slot:body['reservationStart']=slot
  return body,api('POST','checkout/preview',body,token,expected)
 def create(token,body,q,expected=200):
  result=api('POST','orders',dict(body,quoteId=q['quoteId'],remark='RESERVATION_TEST',requestId=str(uuid.uuid4())),token,expected)
  if expected==200:orders.append((token,result['orderId']))
  return result
 try:
  sql("UPDATE shops SET pickup_latitude=31.2304,pickup_longitude=121.4737,delivery_radius_km=3,operating_status='OPEN',open_time='00:00',close_time='00:00',supports_reservation=FALSE WHERE id=1;")
  a=api('POST','addresses',addr,u)['id'];b=api('POST','addresses',addr,v)['id'];addresses=[(u,a),(v,b)]
  candidate=(datetime.now(timezone.utc)+timedelta(hours=3)).replace(minute=0,second=0,microsecond=0).isoformat().replace('+00:00','Z')
  quote(u,a,candidate,409);check('Unsupported reservation rejected',True)
  config={'enabled':True,'days':3,'leadMinutes':90,'capacity':1,'prepMinutes':45,'cancelCutoffMinutes':90}
  api('PUT','merchant/shops/1/reservation',config,v,404);api('PUT','merchant/shops/1/reservation',config,m)
  slots=api('GET','shops/1/reservation-slots');check('Slot list includes future slots and capacity',slots['enabled'] and any(s['remaining']==1 for s in slots['slots']))
  slot=next(s['start'] for s in slots['slots'] if s['remaining']>0);past=(datetime.now(timezone.utc)-timedelta(days=1)).replace(minute=0,second=0,microsecond=0).isoformat().replace('+00:00','Z');quote(u,a,past,409);check('Past slot rejected',True)
  body1,q1=quote(u,a,slot);body2,q2=quote(v,b,slot)
  def race(pair):
   try:return create(*pair)
   except AssertionError as e:
    if 'got 409' in str(e):return None
    raise
  with concurrent.futures.ThreadPoolExecutor(max_workers=2) as pool:results=list(pool.map(race,[(u,body1,q1),(v,body2,q2)]))
  winners=[(token,order) for token,order in zip([u,v],results) if order]
  check('Last slot has exactly one winner',len(winners)==1)
  token,win=winners[0];oid=win['orderId'];check('Reservation snapshots and inventory held',bool(win['reservationStart']) and sql("SELECT reservation_slot_state FROM orders WHERE id="+oid+";")=='HELD')
  other=v if token==u else u;aid=b if token==u else a
  _,fullq=quote(other,aid,slot);check('Full slot flagged in preview',not fullq['allowed'] and any('已满' in x for x in fullq['reasons']));create(other,dict(body2 if token==u else body1),fullq,409)
  check('Full slot cannot create second order',True)
  paid=api('POST',f'orders/{oid}/simulate-pay',{},token);check('Payment waits for preparation time',paid['status']=='RESERVED')
  api('POST',f'merchant/orders/{oid}/accept',{},m,409)
  check('Merchant cannot prepare early',True)
  cancelled=api('POST',f'orders/{oid}/cancel',{},token);api('POST',f'orders/{oid}/cancel',{},token)
  check('Paid reservation cancellation releases slot once and simulates refund',cancelled['status']=='CANCELLED' and cancelled['refundStatus']=='SIMULATED_REFUNDED' and sql('SELECT used FROM reservation_slots WHERE shop_id=1 AND slot_start=(SELECT reservation_start FROM orders WHERE id='+oid+');')=='0')
  nextbody,nextq=quote(other,aid,slot);nextorder=create(other,nextbody,nextq);check('Released slot can be reserved again',nextorder['status']=='PENDING_PAYMENT')
  api('POST',f"orders/{nextorder['orderId']}/cancel",{},other);check('Unpaid cancellation releases slot',sql('SELECT used FROM reservation_slots WHERE shop_id=1 AND slot_start=(SELECT reservation_start FROM orders WHERE id='+oid+');')=='0')
  body,q=quote(u,a,slot);o=create(u,body,q);sql("UPDATE orders SET expires_at=DATE_SUB(NOW(),INTERVAL 1 SECOND) WHERE id="+o['orderId']+';')
  import time
  for _ in range(36):
   expired=api('GET','orders/'+o['orderId'],token=u)['status']
   if expired=='CLOSED':break
   time.sleep(1)
  check('Unpaid timeout releases slot',expired=='CLOSED' and sql('SELECT used FROM reservation_slots WHERE shop_id=1 AND slot_start=(SELECT reservation_start FROM orders WHERE id='+o['orderId']+');')=='0')
  body,q=quote(u,a,slot);o=create(u,body,q);paid=api('POST',f"orders/{o['orderId']}/simulate-pay",{},u)
  sql("UPDATE orders SET reservation_cancel_until=DATE_SUB(NOW(),INTERVAL 1 SECOND) WHERE id="+o['orderId']+';')
  api('POST',f"orders/{o['orderId']}/cancel",{},u,409);check('Cancellation rejected after cutoff',True)
  sql("UPDATE orders SET reservation_prep_at=DATE_SUB(NOW(),INTERVAL 1 SECOND) WHERE id="+o['orderId']+';')
  import time
  for _ in range(36):
   state=api('GET','orders/'+o['orderId'],token=u)['status']
   if state=='PAID':break
   time.sleep(1)
  check('Scheduled activation enters merchant queue',state=='PAID')
  api('POST',f"merchant/orders/{o['orderId']}/accept",{},m);check('After activation merchant can accept',True)
  result={'passed':len(checks),'checks':checks};(base.ROOT/'docs/reservation-results.json').write_text(json.dumps(result,ensure_ascii=False,indent=2),encoding='utf-8')
 finally:
  for token,oid in orders:
   try:
    state=api('GET','orders/'+oid,token=token)['status']
    if state in ['PENDING_PAYMENT','RESERVED']:api('POST','orders/'+oid+'/cancel',{},token)
   except Exception:pass
  for token,aid in addresses:api('DELETE','addresses/'+str(aid),token=token)
  sql("UPDATE shops SET supports_reservation="+original[0]+",reservation_days="+original[1]+",reservation_lead_minutes="+original[2]+",reservation_capacity="+original[3]+",reservation_prep_minutes="+original[4]+",reservation_cutoff_minutes="+original[5]+",pickup_latitude="+original[6]+",pickup_longitude="+original[7]+",delivery_radius_km="+original[8]+",operating_status='"+original[9]+"',open_time='"+original[10]+"',close_time='"+original[11]+"' WHERE id=1;")
if __name__=='__main__':main()
