"""Real support/refund/review integration. Keeps SUPPORT_TEST orders and logs."""
from pathlib import Path
import importlib.util,json,uuid,time,concurrent.futures,base64,io,urllib.request,urllib.error
from datetime import datetime
spec=importlib.util.spec_from_file_location('base',Path(__file__).with_name('verify-business-api.py'));base=importlib.util.module_from_spec(spec);spec.loader.exec_module(base)
api,sql=base.api,base.sql
checks=[]
def check(name,value=True):
 if not value:raise AssertionError(name)
 checks.append(name);print('PASS:',name,flush=True)
def login(account,role='customer'):return api('POST','support/'+role+'/login',{'account':account,'password':'123456'})['token']
def binary(id,token,expected=200):
 req=urllib.request.Request(base.BASE+'support/images/'+id,headers={'Authorization':'Bearer '+token})
 try:
  with urllib.request.urlopen(req) as r:code=r.status;data=r.read()
 except urllib.error.HTTPError as e:code=e.code;data=e.read()
 assert code==expected,(code,expected)
 return data
def wait_case(token,oid,cid,status):
 for _ in range(30):
  c=next(c for c in api('GET','support/orders/'+oid,token=token)['cases'] if str(c['id'])==str(cid))
  if c['status']==status:return c
  time.sleep(.3)
 raise AssertionError('Expected '+status+', got '+c['status'])
def main():
 u=login('08192977');v=login('08192978');m=login('merchant1','merchant');m2=login('merchant2','merchant');admin=login('supportadmin','admin')
 api('GET','support/admin/cases',token=u,expected=403);api('GET','support/merchant/cases',token=u,expected=403);api('GET','support/orders',expected=401)
 api('POST','support/admin/login',{'account':'dispatcher','password':'123456'},expected=403)
 check('Support admin and merchant roles cannot be forged')
 a=api('POST','addresses',{'contactName':'SUPPORT_TEST','phone':'13800138000','region':'上海','detail':'售后验收路','label':'测试','isDefault':False},u)
 rider=api('POST','rider/auth/login',{'account':'rider1','password':'123456'})['token'];dispatch=api('POST','dispatch/auth/login',{'account':'dispatcher','password':'123456'})['token']
 rid=api('GET','rider/me',token=rider)['user_id'];api('PUT','dispatch/config',{'autoDispatch':False,'offerSeconds':60,'radiusKm':10},dispatch)
 if api('GET','rider/tasks',token=rider):raise AssertionError('Finish rider1 active tasks before test')
 api('POST','rider/availability',{'online':True},rider)
 def order(complete=True):
  b={'shopId':1,'addressId':a['id'],'items':[{'productId':11,'quantity':1}],'remark':'SUPPORT_TEST','requestId':str(uuid.uuid4())};o=api('POST','orders',b,u);oid=o['orderId']
  if complete:
   api('POST','orders/'+oid+'/simulate-pay',{},u)
   for act in ['accept','start-preparing','ready']:api('POST','merchant/orders/'+oid+'/'+act,{},m)
   tasks=api('GET','dispatch/dashboard?size=50',token=dispatch)['tasks'];t=next(t for t in tasks if str(t['order_id'])==oid)
   api('POST',f"dispatch/tasks/{t['id']}/assign",{'riderId':rid,'replace':False},dispatch)
   for act in ['accept','arrive','pickup','complete']:api('POST',f"rider/tasks/{t['id']}/{act}",{},rider)
  return oid
 def apply(oid,amount='5.00',**kw):
  body={'type':'QUALITY','amount':amount,'reason':'SUPPORT_TEST 餐品质量，申请部分退款','images':[],'requestId':str(uuid.uuid4())};body.update(kw);return body,api('POST','support/orders/'+oid+'/cases',body,u)
 def decide(cid,approve=True,token=None):return api('POST',f"support/{'admin' if token==admin else 'merchant'}/cases/{cid}/decision",{'approve':approve,'reason':'SUPPORT_TEST 审核说明'},token or m)
 def refund(cid,fail=False,token=None):return api('POST',f"support/{'admin' if token==admin else 'merchant'}/cases/{cid}/refund",{'simulateFailure':fail},token or m)
 try:
  unpaid=order(False)
  api('POST','support/orders/'+unpaid+'/cases',{'type':'OTHER','amount':'1.00','reason':'测试','images':[],'requestId':str(uuid.uuid4())},u,409)
  api('POST','support/orders/'+unpaid+'/review',{'rating':5,'content':'测试','images':[],'requestId':str(uuid.uuid4())},u,409)
  api('POST','orders/'+unpaid+'/cancel',{},u);check('Uncompleted orders cannot open aftersales or reviews')
  oid=order();api('GET','support/orders/'+oid,token=v,expected=404)
  check('Order support details are owner-only')
  from PIL import Image
  buffer=io.BytesIO();Image.new('RGB',(16,16),(72,110,65)).save(buffer,format='PNG');picture=base64.b64encode(buffer.getvalue()).decode()
  image=api('POST','support/images',{'data':picture},u)['id'];api('POST','support/images',{'data':base64.b64encode(b'not-image').decode()},u,400)
  big=io.BytesIO();Image.new('RGB',(2049,1)).save(big,format='PNG');api('POST','support/images',{'data':base64.b64encode(big.getvalue()).decode()},u,400)
  check('Image uploads normalize valid PNG and reject invalid/oversized dimensions',binary(image,u).startswith(b'\x89PNG'))
  binary(image,v,404);binary(image,m,404);check('Unattached evidence image is private')
  body,c=apply(oid,images=[image]);cid=c['id']
  binary(image,m);binary(image,admin);binary(image,m2,404);binary(image,v,404)
  check('Attached evidence accessible only to owner, owned merchant and support admin')
  with concurrent.futures.ThreadPoolExecutor(max_workers=3) as pool:retries=list(pool.map(lambda _:api('POST','support/orders/'+oid+'/cases',body,u),range(3)))
  check('Concurrent identical aftersales requests are idempotent',all(x['id']==cid for x in retries))
  api('POST','support/orders/'+oid+'/cases',dict(body,reason='different'),u,409)
  api('POST','support/orders/'+oid+'/cases',dict(body,requestId=str(uuid.uuid4())),u,409)
  check('Request conflict and simultaneous open applications rejected')
  api('POST',f'support/merchant/cases/{cid}/decision',{'approve':True,'reason':'越权'},m2,404)
  api('POST',f'support/admin/cases/{cid}/decision',{'approve':True,'reason':'伪造权限'},u,403)
  check('Review decisions enforce shop ownership and admin identity')
  decide(cid);before=sql('SELECT stock FROM product_skus WHERE id=111;')
  result=refund(cid,True);check('Approval and refund processing are separate',result['status']=='PROCESSING')
  failed=wait_case(u,oid,cid,'FAILED');check('Simulated channel failure is persisted',failed['refunds'][0]['status']=='FAILED')
  with concurrent.futures.ThreadPoolExecutor(max_workers=3) as pool:list(pool.map(lambda _:refund(cid),range(3)))
  success=wait_case(u,oid,cid,'SUCCEEDED');refund(cid)
  check('Retry reuses refund record; duplicate requests do not double refund',len(success['refunds'])==1 and success['refunds'][0]['attempt']==2 and sql(f'SELECT COUNT(*) FROM refund_records WHERE case_id={cid};')=='1')
  check('Completed-food refund never restores inventory',sql('SELECT stock FROM product_skus WHERE id=111;')==before)
  summary=api('GET','support/orders/'+oid,token=u);check('Partial refund updates remaining balance',summary['refunded']=='5.00' and summary['available']=='18.00')
  _,c2=apply(oid,'18.00');decide(c2['id']);refund(c2['id']);wait_case(u,oid,c2['id'],'SUCCEEDED')
  summary=api('GET','support/orders/'+oid,token=u);check('Multiple partial refunds cap at amount paid',summary['refunded']=='23.00' and summary['available']=='0.00')
  api('POST','support/orders/'+oid+'/cases',dict(body,requestId=str(uuid.uuid4()),amount='0.01'),u,409)
  check('Additional refund beyond paid amount rejected')
  disputed=order();_,c3=apply(disputed);decide(c3['id'],False)
  api('POST',f"support/cases/{c3['id']}/appeal",{'reason':'补充说明，请仲裁'},v,404)
  api('POST',f"support/cases/{c3['id']}/appeal",{'reason':'补充说明，请仲裁'},u)
  api('POST',f"support/merchant/cases/{c3['id']}/decision",{'approve':True,'reason':'商家不能仲裁'},m,409)
  decide(c3['id'],True,admin);refund(c3['id'],token=admin);wait_case(u,disputed,c3['id'],'SUCCEEDED')
  check('Rejected case can be appealed only by owner and arbitrated by admin')
  review_image=api('POST','support/images',{'data':picture},u)['id'];review_body={'rating':4,'content':'SUPPORT_TEST 味道不错，包装需要改进','images':[review_image],'requestId':str(uuid.uuid4())}
  api('POST','support/orders/'+disputed+'/review',review_body,v,404)
  with concurrent.futures.ThreadPoolExecutor(max_workers=3) as pool:rs=list(pool.map(lambda _:api('POST','support/orders/'+disputed+'/review',review_body,u),range(3)))
  review_id=rs[0]['id'];check('Completed review is owner-only and idempotent',all(r['id']==review_id for r in rs))
  api('POST','support/orders/'+disputed+'/review',dict(review_body,requestId=str(uuid.uuid4())),u,409)
  api('POST','support/orders/'+disputed+'/review',dict(review_body,content='different'),u,409)
  check('One review per order and request-content conflict enforced')
  api('POST',f'support/reviews/{review_id}/reply',{'reason':'越权回复'},m2,404)
  reply=api('POST',f'support/reviews/{review_id}/reply',{'reason':'谢谢反馈，我们会改进'},m)
  api('POST',f'support/reviews/{review_id}/reply',{'reason':'谢谢反馈，我们会改进'},m)
  api('POST',f'support/reviews/{review_id}/reply',{'reason':'再次修改'},m,409)
  check('Merchant reply belongs to shop and is written once',reply['reply']=='谢谢反馈，我们会改进')
  public=api('GET','support/customer/reviews?shopId=1',token=v)['items'];entry=next(r for r in public if r['id']==review_id)
  check('Shop review view includes stars/images/reply but no order or user IDs',entry['rating']==4 and entry['reply'] and 'order_id' not in entry and 'user_id' not in entry)
  binary(review_image,v);check('Published review images are visible to logged-in readers')
  expired=order();sql('UPDATE orders SET completed_at=DATE_SUB(NOW(),INTERVAL 16 DAY) WHERE id='+expired+';')
  api('POST','support/orders/'+expired+'/cases',dict(body,requestId=str(uuid.uuid4())),u,409)
  api('POST','support/orders/'+expired+'/review',dict(review_body,requestId=str(uuid.uuid4())),u,409)
  check('Aftersales and review deadlines enforced')
  valid=order();api('POST','support/orders/'+valid+'/cases',dict(body,requestId=str(uuid.uuid4()),amount='24.00'),u,409)
  api('POST','support/orders/'+valid+'/cases',dict(body,requestId=str(uuid.uuid4()),amount='0.00'),u,400)
  api('POST','support/orders/'+valid+'/review',dict(review_body,requestId=str(uuid.uuid4()),rating=6),u,400)
  foreign_image=api('POST','support/images',{'data':picture},v)['id'];api('POST','support/orders/'+valid+'/cases',dict(body,requestId=str(uuid.uuid4()),images=[foreign_image]),u,404)
  check('Amount, rating and image ownership validation enforced')
  concurrent_order=order()
  def race_apply(_):
   try:return apply(concurrent_order,'15.00')[1]['status']
   except AssertionError as e:
    if 'got 409' in str(e):return 'CONFLICT'
    raise
  with concurrent.futures.ThreadPoolExecutor(max_workers=2) as pool:outcomes=list(pool.map(race_apply,range(2)))
  check('Concurrent distinct applications cannot reserve excess balance',outcomes.count('CONFLICT')==1)
  concurrent_case=api('GET','support/orders/'+concurrent_order,token=u)['cases'][0]
  decide(concurrent_case['id'],False)
  api('POST',f"support/cases/{concurrent_case['id']}/appeal",{'reason':'一次申诉'},u)
  decide(concurrent_case['id'],False,admin)
  api('POST',f"support/cases/{concurrent_case['id']}/appeal",{'reason':'重复申诉'},u,409)
  check('An arbitrated case cannot repeatedly reopen a dispute')
  # A real-channel marker must never be processed by the simulator.
  _,real_case=apply(concurrent_order,'1.00');decide(real_case['id'])
  sql("UPDATE orders SET payment_mode='REAL' WHERE id="+concurrent_order+';')
  try:api('POST',f"support/merchant/cases/{real_case['id']}/refund",{'simulateFailure':False},m,409)
  finally:sql("UPDATE orders SET payment_mode='SIMULATED' WHERE id="+concurrent_order+';')
  check('Simulator rejects non-simulated payment channels')
  refund(real_case['id']);wait_case(u,concurrent_order,real_case['id'],'SUCCEEDED')
  check('Original order fulfillment state survives partial refund',api('GET','orders/'+concurrent_order,token=u)['status']=='COMPLETED')
  api('GET','support/customer/cases?page=-1',token=u,expected=400)
  api('POST','auth/logout',{},admin);api('GET','support/admin/cases',token=admin,expected=401)
  check('Paging validation and support session logout enforced')
  result={'passed':len(checks),'checks':checks,'refundedOrderId':oid,'reviewOrderId':disputed,'manualReadyOrderId':valid,'testedAt':datetime.now().isoformat(timespec='seconds')};(base.ROOT/'docs/support-results.json').write_text(json.dumps(result,ensure_ascii=False,indent=2),encoding='utf-8');print('ALL',len(checks),'SUPPORT CHECKS PASSED; manual completed order:',valid,flush=True)
 finally:api('DELETE','addresses/'+str(a['id']),token=u)
if __name__=='__main__':main()
