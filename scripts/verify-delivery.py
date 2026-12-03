"""Delivery integration checks against live HTTP/MySQL. Keeps DELIVERY_TEST evidence."""
from pathlib import Path
import importlib.util,json,uuid,concurrent.futures,time
from datetime import datetime,timedelta,timezone
spec=importlib.util.spec_from_file_location('base',Path(__file__).with_name('verify-business-api.py'));base=importlib.util.module_from_spec(spec);spec.loader.exec_module(base)
api,sql=base.api,base.sql
checks=[]
def check(name,value=True):
 if not value:raise AssertionError(name)
 checks.append(name);print('PASS:',name,flush=True)
def login(account,role='auth'):return api('POST',role+'/login',{'account':account,'password':'123456'})['token']
def now(delta=0):return (datetime.now(timezone.utc)+timedelta(seconds=delta)).isoformat()
def main():
 u=login('08192977');other=login('08192978');m=login('merchant1','merchant/auth');admin=login('dispatcher','dispatch/auth');r1=login('rider1','rider/auth');r2=login('rider2','rider/auth')
 riders=[int(sql("SELECT id FROM users WHERE account='rider1';")),int(sql("SELECT id FROM users WHERE account='rider2';"))]
 # Do not replace live/manual deliveries when running repeat checks.
 if int(sql("SELECT COUNT(*) FROM delivery_tasks WHERE rider_id IN ("+','.join(map(str,riders))+") AND status IN ('OFFERED','TO_SHOP','AT_SHOP','PICKED_UP');")):
  raise AssertionError('Demo riders have active tasks; finish them before rerunning checks')
 api('GET','dispatch/dashboard',token=u,expected=403);api('GET','dispatch/dashboard',token=r1,expected=403);api('GET','rider/tasks',token=u,expected=403)
 api('POST','rider/auth/login',{'account':'08192977','password':'123456'},expected=403)
 api('GET','rider/tasks',expected=401)
 check('Dispatcher/rider roles and unauthenticated requests are isolated')
 api('POST','rider/availability',{'online':False},r1);api('POST','rider/availability',{'online':False},r2)
 config=api('GET','dispatch/dashboard',token=admin)['config'];original_pickup=sql('SELECT CONCAT_WS("|",pickup_address,IFNULL(pickup_latitude,"NULL"),IFNULL(pickup_longitude,"NULL")) FROM shops WHERE id=1;')
 api('PUT','dispatch/config',{'autoDispatch':False,'offerSeconds':60,'radiusKm':10},admin)
 a=api('POST','addresses',{'contactName':'DELIVERY_TEST','phone':'13800138000','region':'上海市','detail':'配送联调路1号','label':'测试','isDefault':False,'latitude':31.2354,'longitude':121.4837},u)
 created=[]
 def order():
  body={'shopId':1,'addressId':a['id'],'items':[{'productId':11,'quantity':1,'skuId':111,'optionIds':[1101,1106]}],'remark':'DELIVERY_TEST','requestId':str(uuid.uuid4())}
  value=api('POST','orders',body,u);oid=value['orderId'];created.append(oid)
  api('POST','orders/'+oid+'/simulate-pay',{},u);api('POST','merchant/orders/'+oid+'/accept',{},m)
  dashboard=api('GET','dispatch/dashboard?size=50',token=admin)
  task=next(t for t in dashboard['tasks'] if str(t['order_id'])==oid)
  return oid,str(task['id'])
 def action(t,act,token=r1,expected=200,data=None):return api('POST','rider/tasks/'+t+'/'+act,{} if data is None else data,token,expected)
 def assign(t,rider=0,replace=False,expected=200):return api('POST','dispatch/tasks/'+t+'/assign',{'riderId':riders[rider],'replace':replace},admin,expected)
 def position(token=r1,lat=31.2304,lon=121.4737,delta=0,source='SIMULATED',expected=200):return api('POST','rider/location',{'latitude':lat,'longitude':lon,'accuracy':10,'observedAt':now(delta),'source':source},token,expected)
 def ready(oid):api('POST','merchant/orders/'+oid+'/start-preparing',{},m);api('POST','merchant/orders/'+oid+'/ready',{},m)
 def demo(t):api('POST','dispatch/tasks/'+t+'/demo-route',{},admin)
 def finish(oid,t,token=r1):action(t,'accept',token);action(t,'arrive',token);ready(oid);action(t,'pickup',token);action(t,'complete',token)
 try:
  oid,t=order();check('Accepted merchant order creates one unique delivery task',sql('SELECT COUNT(*) FROM delivery_tasks WHERE order_id='+oid+';')=='1')
  api('POST','dispatch/tasks/'+t+'/assign',{'riderId':riders[0],'replace':False},u,403)
  assign(t,expected=409);check('Offline riders cannot receive assignments')
  api('POST','rider/availability',{'online':True},r1);api('POST','rider/availability',{'online':True},r2)
  demo(t);assign(t)
  action(t,'accept',r2,404);api('GET','rider/tasks/'+t,token=r2,expected=404)
  check('Assigned task detail/action hidden from other riders')
  assign(t,1,expected=409);api('POST','rider/availability',{'online':False},r1,409)
  check('Assignment cannot silently overwrite ownership; active rider cannot go offline')
  action(t,'complete',expected=409);action(t,'pickup',expected=409)
  check('Delivery state machine rejects skipped steps')
  with concurrent.futures.ThreadPoolExecutor(max_workers=3) as pool:responses=list(pool.map(lambda _:action(t,'accept'),range(3)))
  check('Concurrent accept creates one event and consistent result',all(v['status']=='TO_SHOP' for v in responses) and sql("SELECT COUNT(*) FROM delivery_logs WHERE task_id="+t+" AND status='TO_SHOP';")=='1')
  action(t,'arrive');action(t,'pickup',expected=409);check('Rider cannot pick up before merchant ready')
  position(delta=-121,expected=400);position(lat=91,expected=400);check('Location validates coordinate ranges and observation time')
  position();tracking=api('GET','orders/'+oid+'/delivery',token=u)
  check('Order owner sees current assignment location and source',tracking['position']['source']=='SIMULATED' and not tracking['stale'])
  api('GET','orders/'+oid+'/delivery',token=other,expected=404);api('GET','dispatch/tasks/'+t+'/trajectory',token=r1,expected=403)
  check('Other customers and unauthorized trajectory readers rejected')
  ignored=position(delta=-10);check('Out-of-order positions do not replace newer fix',ignored.get('ignored') is True)
  sql("UPDATE delivery_locations SET observed_at=DATE_SUB(NOW(),INTERVAL 90 SECOND) WHERE task_id="+t+";")
  # Keep observation after assignment, but make both old to represent a stalled device.
  sql("UPDATE delivery_tasks SET accepted_at=DATE_SUB(NOW(),INTERVAL 100 SECOND) WHERE id="+t+";")
  check('Stale location is explicitly marked',api('GET','orders/'+oid+'/delivery',token=u)['stale'])
  action(t,'exception',data={'reason':'测试：到店等待过久'});action(t,'pickup',expected=409)
  api('POST','dispatch/tasks/'+t+'/resolve',{'reason':'已联系商家，恢复配送'},admin);check('Exception pauses actions until dispatcher resolves')
  ready(oid);action(t,'pickup');check('Pickup moves customer order to DELIVERING',api('GET','orders/'+oid,token=u)['status']=='DELIVERING')
  assign(t,1,True,409);check('Picked-up task cannot be reassigned')
  action(t,'complete');action(t,'complete');completed=api('GET','orders/'+oid,token=u)
  check('Completion is persisted and idempotent',completed['status']=='COMPLETED' and completed['completedAt'] and sum(l['status']=='COMPLETED' for l in completed['logs'])==1)
  check('Completed order no longer exposes rider location','position' not in api('GET','orders/'+oid+'/delivery',token=u))
  check('Rider history contains completed task',any(str(v['id'])==t for v in api('GET','rider/tasks?history=true',token=r1)))
  oid2,t2=order();demo(t2)
  def race(r):
   try:return assign(t2,r)['rider_id']
   except AssertionError as e:
    if 'got 409' in str(e):return 'CONFLICT'
    raise
  with concurrent.futures.ThreadPoolExecutor(max_workers=2) as pool:race_results=list(pool.map(race,[0,1]))
  check('Concurrent dispatch leaves one valid rider assignment',race_results.count('CONFLICT')==1)
  winner=int(sql('SELECT rider_id FROM delivery_tasks WHERE id='+t2+';'));win=r1 if winner==riders[0] else r2
  losing=1 if winner==riders[0] else 0
  action(t2,'accept',win);position(win)
  assign(t2,losing,True)
  check('Reassignment hides previous rider location','position' not in api('GET','orders/'+oid2+'/delivery',token=u))
  action(t2,'arrive',win,404);new=r2 if losing==1 else r1
  action(t2,'accept',new);action(t2,'arrive',new);ready(oid2);action(t2,'pickup',new);action(t2,'complete',new)
  oid3,t3=order();demo(t3);assign(t3)
  oid4,t4=order();demo(t4);assign(t4,expected=409)
  check('Rider capacity prevents over-assignment')
  sql("UPDATE delivery_tasks SET offer_expires_at=DATE_SUB(NOW(),INTERVAL 1 SECOND) WHERE id="+t3+';')
  action(t3,'accept',expected=409);api('POST','dispatch/run',{},admin)
  check('Expired offer resets ownership and queues retry',sql('SELECT status FROM delivery_tasks WHERE id='+t3+';')=='UNASSIGNED')
  assign(t3,1);action(t3,'decline',r2,data={'reason':'车辆故障'+'测'*196})
  check('Rider decline returns task to queue',sql('SELECT status FROM delivery_tasks WHERE id='+t3+';')=='UNASSIGNED')
  assign(t3,1);api('POST','dispatch/tasks/'+t3+'/unassign',{'reason':'撤回测试'+'测'*196},admin)
  check('Dispatcher withdrawal cancels assignment and queues task',sql('SELECT status FROM delivery_tasks WHERE id='+t3+';')=='UNASSIGNED')
  # Auto dispatch requires fresh locations. Both task endpoints are explicit demo coordinates.
  sql('UPDATE riders SET location_at=DATE_SUB(NOW(),INTERVAL 2 MINUTE) WHERE user_id IN ('+','.join(map(str,riders))+');')
  api('PUT','dispatch/config',{'autoDispatch':True,'offerSeconds':60,'radiusKm':10},admin);api('POST','dispatch/run',{},admin)
  check('Automatic dispatch excludes stale rider locations',sql('SELECT status FROM delivery_tasks WHERE id='+t3+';')=='UNASSIGNED')
  position(r1,lat=40,lon=116);api('POST','dispatch/run',{},admin)
  check('Automatic dispatch excludes riders outside radius',sql('SELECT status FROM delivery_tasks WHERE id='+t3+';')=='UNASSIGNED')
  position(r1);position(r2,lat=31.25,lon=121.49);api('POST','dispatch/run',{},admin)
  check('Auto dispatch chooses nearest eligible rider and respects capacity',sql('SELECT rider_id FROM delivery_tasks WHERE id='+t3+';')==str(riders[0]) and sql('SELECT rider_id FROM delivery_tasks WHERE id='+t4+';')==str(riders[1]))
  api('PUT','dispatch/config',{'autoDispatch':False,'offerSeconds':60,'radiusKm':10},admin)
  finish(oid3,t3,r1);finish(oid4,t4,r2)
  check('Automatic assignments complete normal fulfillment',api('GET','orders/'+oid4,token=u)['status']=='COMPLETED')
  # Snapshot coordinates and take-away point configuration validation.
  api('PUT','dispatch/shops/1/pickup',{'address':'测试取餐点','latitude':31.2304,'longitude':121.4737},u,403)
  api('PUT','dispatch/shops/1/pickup',{'address':'测试取餐点','latitude':31.2304,'longitude':121.4737},admin)
  oid5,t5=order();task5=api('GET','dispatch/dashboard?size=50',token=admin)['tasks'];v=next(v for v in task5 if str(v['id'])==t5)
  check('Delivery task snapshots pickup and destination coordinates',v['pickup_address']=='测试取餐点' and v['destination_latitude']==31.2354)
  api('PUT','dispatch/shops/1/pickup',{'address':'修改后的取餐点','latitude':31.3,'longitude':121.5},admin)
  check('Existing task keeps its pickup snapshot when shop settings change',sql('SELECT pickup_address FROM delivery_tasks WHERE id='+t5+';')=='测试取餐点')
  changed={k:v for k,v in a.items() if k!='id'};changed.update(latitude=32,longitude=122)
  api('PUT','addresses/'+str(a['id']),changed,u)
  check('Later address edits do not alter delivery coordinate snapshot',float(sql('SELECT destination_latitude FROM delivery_tasks WHERE id='+t5+';'))==31.2354)
  demo(t5);assign(t5);finish(oid5,t5)
  api('GET','dispatch/dashboard?page=-1',token=admin,expected=400)
  api('POST','auth/logout',{},r2);api('GET','rider/tasks',token=r2,expected=401)
  check('Paging and rider logout are enforced')
  result={'passed':len(checks),'checks':checks,'completedOrderId':oid,'testedAt':datetime.now().isoformat(timespec='seconds')}
  (base.ROOT/'docs/delivery-results.json').write_text(json.dumps(result,ensure_ascii=False,indent=2),encoding='utf-8');print('ALL',len(checks),'DELIVERY CHECKS PASSED',flush=True)
 finally:
  api('PUT','dispatch/config',{'autoDispatch':False,'offerSeconds':config['offer_seconds'],'radiusKm':config['radius_km']},admin)
  api('DELETE','addresses/'+str(a['id']),token=u)
  # Only restore pickup setup, not valid order/inventory history.
  address,lat,lon=original_pickup.split('|')
  safe=address.replace("'","''")
  sql("UPDATE shops SET pickup_address='"+safe+"',pickup_latitude="+lat+",pickup_longitude="+lon+" WHERE id=1;")
if __name__=='__main__':main()
