"""Real HTTP/MySQL checks for phone registration and password lifecycle. Never sends SMS."""
from pathlib import Path
import argparse,concurrent.futures,importlib.util,json,urllib.request,urllib.error,uuid
from datetime import datetime
parser=argparse.ArgumentParser();parser.add_argument('--base',default='http://127.0.0.1:8081/api/v1/');options=parser.parse_args()
spec=importlib.util.spec_from_file_location('db',Path(__file__).with_name('verify-business-api.py'));db=importlib.util.module_from_spec(spec);spec.loader.exec_module(db)
BASE=options.base.rstrip('/')+'/'
checks=[]
def api(method,path,body=None,token=None,expected=200):
 headers={'Content-Type':'application/json'}
 if token:headers['Authorization']='Bearer '+token
 req=urllib.request.Request(BASE+path,data=None if body is None else json.dumps(body).encode(),headers=headers,method=method)
 try:
  with urllib.request.urlopen(req,timeout=30) as response:status=response.status;value=json.load(response)
 except urllib.error.HTTPError as e:status=e.code;value=json.load(e)
 if status!=expected:raise AssertionError(f'{method} {path}: expected {expected}, got {status}, message={value.get("message", "unexpected response")}')
 return value

def check(name,value=True):
 if not value:raise AssertionError(name)
 checks.append(name);print('PASS:',name,flush=True)
def number():return '139'+str(uuid.uuid4().int%100000000).zfill(8)
def send(phone,purpose='REGISTER',expected=200):return api('POST','auth/codes/send',{'phone':phone,'purpose':purpose},expected=expected)
def verify(phone,code,purpose='REGISTER',expected=200):return api('POST','auth/codes/verify',{'phone':phone,'purpose':purpose,'code':code},expected=expected)
def unlock(phone):db.sql("UPDATE auth_phone_guards SET last_sent=DATE_SUB(NOW(),INTERVAL 61 SECOND) WHERE phone='"+phone+"';")
def ticket(phone,purpose):return verify(phone,send(phone,purpose)['demoCode'],purpose)['ticket']
def finish(phone,proof,password,path='auth/register',expected=200):return api('POST',path,{'phone':phone,'ticket':proof,'password':password},expected=expected)
def login(phone,password,expected=200):return api('POST','auth/login',{'account':phone,'password':password},expected=expected)
def main():
 flags=api('GET','auth/capabilities');check('Local demo explicitly labels non-SMS verification',flags['demoCodes'] and flags['smsAvailable'])
 ph,p2,p3=number(),number(),number();initial='StartPass123';second='ResetPass456';third='ChangedPass789'
 # Test-only phones and test-only expiry edits; do not modify existing demonstration accounts.
 api('POST','auth/codes/send',{'phone':'12800138000','purpose':'REGISTER'},expected=400)
 api('POST','auth/codes/send',{'phone':ph,'purpose':'ADMIN'},expected=400)
 check('Phone format and verification purposes validated')
 code=send(ph);check('Six-digit random demo code has five-minute lifetime',code['mode']=='LOCAL_DEMO' and len(code['demoCode'])==6 and code['expiresIn']==300 and code['retryAfter']==60)
 send(ph,expected=429);send(ph,'RESET',429);check('Phone send cooldown applies across purposes')
 wrong='000000' if code['demoCode']!='000000' else '999999'
 for attempt in range(5):verify(ph,wrong,expected=429 if attempt==4 else 400)
 check('Failed guesses persist despite HTTP errors',db.sql("SELECT attempts FROM auth_phone_challenges WHERE phone='"+ph+"' AND purpose='REGISTER';")=='5')
 verify(ph,code['demoCode'],expected=429);check('Correct code rejected after five incorrect attempts')
 unlock(ph);fresh=send(ph);db.sql("UPDATE auth_phone_challenges SET expires_at=DATE_SUB(NOW(),INTERVAL 1 SECOND) WHERE phone='"+ph+"';")
 verify(ph,fresh['demoCode'],expected=400);check('Expired verification code is rejected')
 unlock(ph);proof=ticket(ph,'REGISTER');verify(ph,fresh['demoCode'],expected=409);check('Verified code cannot be used a second time')
 finish(ph,proof,'123456',expected=400);finish(ph,proof,'abcdefgh',expected=400);finish(ph,proof,'Valid 1234',expected=400);finish(ph,proof,'a1'+'密'*25,expected=400)
 check('Password strength and BCrypt byte limit enforced without consuming ticket')
 finish(p2,proof,initial,expected=400);finish(ph,proof,initial,'auth/password/reset',400)
 check('Verification ticket binds to phone and purpose')
 result=finish(ph,proof,initial);check('Registration creates phone account',result['account']==ph)
 finish(ph,proof,initial,expected=400);check('Registration ticket is one-use')
 send(ph,expected=429);unlock(ph);send(ph,expected=409);check('Duplicate registered phone cannot register again')
 session=login(ph,initial);another=login(ph,initial);token=session['token'];token2=another['token']
 check('Registered phone can log in from two devices',session['userId']==another['userId'] and token!=token2)
 check('Password is stored as BCrypt, never plaintext',db.sql("SELECT password_hash LIKE '$2%' AND password_hash <> '"+initial+"' FROM users WHERE account='"+ph+"';")=='1')
 check('Phone uniqueness is protected by a database index',db.sql("SELECT COUNT(*) FROM information_schema.STATISTICS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='users' AND INDEX_NAME='uq_user_phone' AND NON_UNIQUE=0;")=='1')
 api('GET','merchant/shops',token=token,expected=403);api('GET','rider/me',token=token,expected=403);api('GET','dispatch/dashboard',token=token,expected=403)
 check('Self-registration never grants merchant/rider/admin roles')
 send(p2,'RESET',404);check('Unregistered phone cannot reset password')
 reset=ticket(ph,'RESET');finish(ph,reset,initial,'auth/password/reset',400);check('Reset rejects reuse of current password')
 finish(ph,reset,second,'auth/password/reset');login(ph,initial,401)
 api('GET','auth/me',token=token,expected=401);api('GET','auth/me',token=token2,expected=401)
 check('Password reset invalidates old password and every existing session')
 finish(ph,reset,'OtherPass123','auth/password/reset',400);check('Reset ticket cannot be replayed')
 new=login(ph,second)['token'];other_new=login(ph,second)['token']
 api('POST','auth/password/change',{'oldPassword':second,'password':third},expected=401)
 api('POST','auth/password/change',{'oldPassword':'incorrect','password':third},new,400)
 api('POST','auth/password/change',{'oldPassword':second,'password':second},new,400)
 check('Authenticated password change validates current password and different new password')
 api('POST','auth/password/change',{'oldPassword':second,'password':third},new)
 login(ph,second,401);api('GET','auth/me',token=new,expected=401);api('GET','auth/me',token=other_new,expected=401)
 check('Password change invalidates old password and all sessions')
 check('New password works after change',login(ph,third)['userId']==session['userId'])
 proof2=ticket(p2,'REGISTER');db.sql("UPDATE auth_phone_challenges SET ticket_expires_at=DATE_SUB(NOW(),INTERVAL 1 SECOND) WHERE phone='"+p2+"';")
 finish(p2,proof2,initial,expected=400);check('Expired verified ticket cannot register')
 unlock(p2);proof2=ticket(p2,'REGISTER');unlock(p2);send(p2);finish(p2,proof2,initial,expected=400)
 check('Resending code revokes previously verified ticket')
 unlock(p2);proof2=ticket(p2,'REGISTER')
 def register_race(_):
  try:finish(p2,proof2,initial);return 'CREATED'
  except AssertionError as e:
   if 'got 400' in str(e) or 'got 409' in str(e):return 'REJECTED'
   raise
 with concurrent.futures.ThreadPoolExecutor(max_workers=3) as pool:r=list(pool.map(register_race,range(3)))
 check('Concurrent registration creates exactly one account',r.count('CREATED')==1 and db.sql("SELECT COUNT(*) FROM users WHERE phone='"+p2+"';")=='1')
 # Reset vs old-password login must serialize: no old-password session may survive reset.
 unlock(ph);db.sql("UPDATE auth_phone_guards SET send_count=0 WHERE phone='"+ph+"';");proof=ticket(ph,'RESET')
 def racing_login(_):
  try:return login(ph,third)['token']
  except AssertionError as e:
   if 'got 401' in str(e):return None
   raise
 with concurrent.futures.ThreadPoolExecutor(max_workers=4) as pool:
  futures=[pool.submit(racing_login,i) for i in range(3)];f=pool.submit(finish,ph,proof,initial,'auth/password/reset');f.result();old_tokens=[f.result() for f in futures]
 for t in old_tokens:
  if t:api('GET','auth/me',token=t,expected=401)
 login(ph,third,401);check('Concurrent login/reset cannot create a surviving old-password session')
 # Five sends per rolling hour; accelerate only this script's phone cooldown.
 for _ in range(5):
  unlock(p3)
  try:send(p3)
  except AssertionError as e:
   if 'got 429' in str(e):break
   raise
 unlock(p3);send(p3,expected=429);check('Per-phone hourly send limit enforced independently of cooldown')
 # Per-network limit; restore this shared localhost counter immediately afterwards.
 h=db.sql("SELECT client_hash FROM auth_send_limits ORDER BY window_started DESC LIMIT 1;")
 old=int(db.sql("SELECT send_count FROM auth_send_limits WHERE client_hash='"+h+"';"))
 try:
  db.sql("UPDATE auth_send_limits SET send_count=20 WHERE client_hash='"+h+"';");send(number(),expected=429);check('Network-wide send limit prevents phone rotation abuse')
 finally:db.sql("UPDATE auth_send_limits SET send_count="+str(old)+" WHERE client_hash='"+h+"';")
 demo=login('08192977','123456');check('Existing demonstration account remains compatible',bool(demo['token']))
 api('POST','auth/logout',{},demo['token'])
 result={'passed':len(checks),'checks':checks,'base':BASE,'testedAt':datetime.now().isoformat(timespec='seconds'),'testPhones':[ph,p2,p3]}
 (db.ROOT/'docs/accounts-results.json').write_text(json.dumps(result,ensure_ascii=False,indent=2),encoding='utf-8');print('ALL',len(checks),'ACCOUNT CHECKS PASSED',flush=True)
if __name__=='__main__':main()
