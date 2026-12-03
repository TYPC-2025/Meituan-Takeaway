"""Integration checks against the real project MySQL and HTTP service. No credentials printed."""
from pathlib import Path
import urllib.request,urllib.error,json,uuid,concurrent.futures,subprocess,os,time,socket
ROOT=Path(__file__).resolve().parents[1]
BASE='http://127.0.0.1:8081/api/v1/'
checks=[]
def check(name,value):
 if not value:raise AssertionError(name)
 checks.append(name);print('PASS:',name,flush=True)
def api(method,path,data=None,token=None,expected=200):
 if method=='POST' and path=='orders' and data is not None and 'quoteId' not in data and expected==200:
  preview=api('POST','checkout/preview',{k:data[k] for k in ['shopId','addressId','items']},token)
  data['quoteId']=preview['quoteId']
 raw=None if data is None else json.dumps(data,ensure_ascii=False).encode()
 headers={'Content-Type':'application/json'}
 if token:headers['Authorization']='Bearer '+token
 request=urllib.request.Request(BASE+path,data=raw,method=method,headers=headers)
 try:
  with urllib.request.urlopen(request,timeout=25) as response:code=response.status;body=json.load(response)
 except urllib.error.HTTPError as error:code=error.code;body=json.load(error)
 if code!=expected:raise AssertionError(f'{method} {path}: expected {expected}, got {code}: {body}')
 return body
def sql(command):
 config=json.loads((ROOT/'backend/.local/database.json').read_text())
 env=os.environ.copy();env['MYSQL_PWD']=config['password']
 result=subprocess.run([r'C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe','--no-defaults','-h127.0.0.1','-P3307','-utakeaway','--default-character-set=utf8mb4','-N','takeaway'],input=command,env=env,text=True,encoding='utf-8',capture_output=True,check=True)
 return result.stdout.strip()
def main():
 api('GET','orders',expected=401);api('POST','auth/login',{'account':'08192977','password':'incorrect'},expected=401)
 first=api('POST','auth/login',{'account':'08192977','password':'123456'});second=api('POST','auth/login',{'account':'08192978','password':'123456'});t1=first['token'];t2=second['token']
 check('Server authentication returns distinct user identities',first['userId']!=second['userId'])
 addr={'contactName':'API_TEST','phone':'13800138000','region':'上海市','detail':'集成测试路1号','label':'测试','isDefault':True}
 a=api('POST','addresses',addr,t1);aid=a['id']
 try:
  api('PUT',f'addresses/{aid}',addr,t2,404);api('DELETE',f'addresses/{aid}',token=t2,expected=404)
  check('User B cannot read or mutate user A addresses',all(x['id']!=aid for x in api('GET','addresses',token=t2)))
  body={'shopId':1,'addressId':aid,'items':[{'productId':11,'quantity':2}],'remark':'API_TEST','requestId':str(uuid.uuid4())}
  created=api('POST','orders',body,t1);oid=created['orderId']
  check('Order stored with server amount and PENDING_PAYMENT',created['status']=='PENDING_PAYMENT' and created['total']=='44.00')
  with concurrent.futures.ThreadPoolExecutor(max_workers=4) as pool:retries=list(pool.map(lambda _:api('POST','orders',body,t1),range(4)))
  check('Concurrent retries return same order',all(o['orderId']==oid for o in retries))
  check('MySQL contains exactly one idempotent order',sql("SELECT COUNT(*) FROM orders WHERE user_id="+str(first['userId'])+" AND request_id='"+body['requestId']+"';")=='1')
  changed=dict(body,remark='different payload');api('POST','orders',changed,t1,409)
  check('Same requestId with changed payload rejected',True)
  forged=dict(body,requestId=str(uuid.uuid4()),total='0.01');api('POST','orders',forged,t1,400)
  invalid=dict(body,requestId=str(uuid.uuid4()),items=[{'productId':21,'quantity':1}]);api('POST','orders',invalid,t1,400)
  check('Client price injection and cross-shop products rejected',True)
  api('GET',f'orders/{oid}',token=t2,expected=404);api('POST',f'orders/{oid}/cancel',{},t2,404);api('GET','orders/by-request/'+body['requestId'],token=t2,expected=404)
  check('User B cannot access or cancel user A orders',all(o['orderId']!=oid for o in api('GET','orders',token=t2)['items']))
  updated=dict(addr,detail='变更后的地址');api('PUT',f'addresses/{aid}',updated,t1)
  original=sql('SELECT price FROM products WHERE id=11;');sql('UPDATE products SET price=26.50 WHERE id=11;')
  try:
   historical=api('GET',f'orders/{oid}',token=t1)
   check('Historical product and address snapshots unchanged',historical['items'][0]['price']=='20.00' and '集成测试路1号' in historical['address'])
   freshBody=dict(body,requestId=str(uuid.uuid4()));freshBody.pop('quoteId',None)
   fresh=api('POST','orders',freshBody,t1)
   check('New order uses latest DB price',fresh['subtotal']=='53.00' and fresh['total']=='52.00')
  finally:sql('UPDATE products SET price='+original+' WHERE id=11;')
  api('POST',f'orders/{oid}/cancel',{},t1);again=api('POST',f'orders/{oid}/cancel',{},t1)
  check('Cancel is persisted and idempotent',again['status']=='CANCELLED' and len(again['logs'])==2)
  page=api('GET','orders?status=CANCELLED&page=0&size=1',token=t1)
  check('History filtering and pagination',len(page['items'])==1 and page['items'][0]['status']=='CANCELLED')
  # Send a full request and deliberately discard response: recover through requestId.
  lost=dict(body,requestId=str(uuid.uuid4()));lost['quoteId']=api('POST','checkout/preview',{k:lost[k] for k in ['shopId','addressId','items']},t1)['quoteId'];raw=json.dumps(lost).encode();conn=socket.create_connection(('127.0.0.1',8081),timeout=5)
  conn.sendall((f'POST /api/v1/orders HTTP/1.1\r\nHost: localhost\r\nAuthorization: Bearer {t1}\r\nContent-Type: application/json\r\nContent-Length: {len(raw)}\r\nConnection: close\r\n\r\n').encode()+raw);time.sleep(1);conn.close()
  recovered=api('GET','orders/by-request/'+lost['requestId'],token=t1)
  check('Lost HTTP response recovered without duplicate order',api('POST','orders',lost,t1)['orderId']==recovered['orderId'])
  # The server scheduler closes expired unpaid orders.
  sql('UPDATE orders SET expires_at=DATE_SUB(NOW(),INTERVAL 1 MINUTE) WHERE id='+str(recovered['orderId'])+';')
  for _ in range(35):
   state=api('GET','orders/'+recovered['orderId'],token=t1)
   if state['status']=='CLOSED':break
   time.sleep(1)
  check('Unpaid order expiry persisted with status log',state['status']=='CLOSED' and state['logs'][-1]['status']=='CLOSED')
  api('POST','orders/'+recovered['orderId']+'/cancel',{},t1,409)
  # Log out, then log in again: history comes from DB, not the old token.
  api('POST','auth/logout',{},t1);api('GET','orders',token=t1,expected=401)
  new=api('POST','auth/login',{'account':'08192977','password':'123456'})
  check('History survives logout/login',api('GET',f'orders/{oid}',token=new['token'])['status']=='CANCELLED')
  report={'passed':len(checks),'checks':checks,'persistentOrderId':oid,'testedAt':time.strftime('%Y-%m-%d %H:%M:%S')}
  (ROOT/'docs/business-api-results.json').write_text(json.dumps(report,ensure_ascii=False,indent=2),encoding='utf-8')
  print('ALL',len(checks),'BUSINESS API CHECKS PASSED',flush=True)
 finally:
  try:
   cleanup=api('POST','auth/login',{'account':'08192977','password':'123456'})['token']
   api('DELETE',f'addresses/{aid}',token=cleanup)
  except Exception:pass
if __name__=='__main__':main()
