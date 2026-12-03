"""Range checks on real backend. Temporarily changes shop 1 coordinates; restores them."""
from pathlib import Path
import importlib.util,uuid
spec=importlib.util.spec_from_file_location('base',Path(__file__).with_name('verify-business-api.py'));base=importlib.util.module_from_spec(spec);spec.loader.exec_module(base)
api,sql=base.api,base.sql
u=api('POST','auth/login',{'account':'08192977','password':'123456'})['token']
original=sql("SELECT CONCAT(IFNULL(pickup_latitude,'NULL'),'|',IFNULL(pickup_longitude,'NULL'),'|',delivery_radius_km) FROM shops WHERE id=1;").split('|')
a={'contactName':'MAP_RANGE_TEST','phone':'13800138000','region':'上海市','detail':'范围测试1号','label':'测试','isDefault':False,'latitude':31.231,'longitude':121.474}
id=api('POST','addresses',a,u)['id'];body={'shopId':1,'addressId':id,'items':[{'productId':11,'quantity':1}]}
def quote():return api('POST','checkout/preview',body,u)
def create(q,expected):return api('POST','orders',dict(body,quoteId=q['quoteId'],requestId=str(uuid.uuid4()),remark='MAP_RANGE_TEST'),u,expected)
try:
 sql('UPDATE shops SET pickup_latitude=31.2304,pickup_longitude=121.4737,delivery_radius_km=3 WHERE id=1;')
 q=quote();assert q['allowed'] and q['deliveryDistanceKm']<3 and q['deliveryFee']=='2.00';print('PASS within range and fixed delivery fee')
 api('PUT','addresses/'+str(id),dict(a,latitude=32.0),u);q=quote();assert not q['allowed'] and any('超出' in r for r in q['reasons']);create(q,409);print('PASS outside rejected at quote and order')
 api('PUT','addresses/'+str(id),a,u);q=quote();api('PUT','addresses/'+str(id),dict(a,latitude=31.2311),u);create(q,409);print('PASS changed address requires new quote')
 q=quote();sql('UPDATE shops SET delivery_radius_km=2 WHERE id=1;');create(q,409);print('PASS changed radius requires new quote')
 api('PUT','addresses/'+str(id),dict(a,latitude=None,longitude=None),u);q=quote();assert not q['allowed'] and any('缺少坐标' in r for r in q['reasons']);print('PASS missing coordinates rejected')
 sql('UPDATE shops SET pickup_latitude=NULL,pickup_longitude=NULL WHERE id=1;');q=quote();assert not q['allowed'] and any('商家尚未配置' in r for r in q['reasons']);print('PASS missing shop coordinates rejected')
finally:
 sql('UPDATE shops SET pickup_latitude='+original[0]+',pickup_longitude='+original[1]+',delivery_radius_km='+original[2]+' WHERE id=1;')
 api('DELETE','addresses/'+str(id),token=u)
