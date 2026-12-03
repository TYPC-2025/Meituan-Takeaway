"""Real HTTP/MySQL merchant integration checks. Keeps MERCHANT_TEST orders as evidence."""
from pathlib import Path
import concurrent.futures
import importlib.util
import json
import uuid
from datetime import datetime

spec=importlib.util.spec_from_file_location('base',Path(__file__).with_name('verify-business-api.py'))
base=importlib.util.module_from_spec(spec);spec.loader.exec_module(base)
api,sql=base.api,base.sql
checks=[]

def check(name,value=True):
    if not value:raise AssertionError(name)
    checks.append(name);print('PASS:',name,flush=True)

def login(account,merchant=False):
    return api('POST','merchant/auth/login' if merchant else 'auth/login',{'account':account,'password':'123456'})['token']

def main():
    user=login('08192977');other=login('08192978');m1=login('merchant1',True);m2=login('merchant2',True)
    api('GET','merchant/shops',expected=401)
    api('POST','merchant/auth/login',{'account':'08192977','password':'123456'},expected=403)
    api('POST','merchant/auth/login',{'account':'merchant1','password':'wrong'},expected=401)
    api('GET','merchant/shops',token=user,expected=403)
    check('Merchant login checks credentials and role')
    check('Merchant memberships expose only owned shop',[s['id'] for s in api('GET','merchant/shops',token=m1)]==[1])
    api('GET','merchant/orders?shopId=1',token=m2,expected=404)
    api('GET','merchant/products?shopId=1',token=m2,expected=404)
    check('Other merchants cannot list orders or products')
    check('Local demo explicitly enables simulated payment',api('GET','features')['demoPayment'])
    address=api('POST','addresses',{'contactName':'MERCHANT_TEST','phone':'13800138000','region':'上海市','detail':'商家联调路1号','label':'测试','isDefault':False},user)
    created=[]
    def order():
        body={'shopId':1,'addressId':address['id'],'items':[{'productId':11,'quantity':1,'skuId':111,'optionIds':[1101,1106]}],'remark':'MERCHANT_TEST 请保留规格与备注','requestId':str(uuid.uuid4())}
        value=api('POST','orders',body,user);created.append(value['orderId']);return value['orderId']
    try:
        oid=order()
        api('POST',f'merchant/orders/{oid}/accept',{},m1,409)
        api('POST',f'orders/{oid}/simulate-pay',{},other,404)
        check('Unpaid orders cannot be accepted; others cannot pay')
        with concurrent.futures.ThreadPoolExecutor(max_workers=2) as pool:
            payments=list(pool.map(lambda _:api('POST',f'orders/{oid}/simulate-pay',{},user),range(2)))
        paid=api('GET',f'orders/{oid}',token=user)
        check('Concurrent simulated payment records one payment',all(o['status']=='PAID' for o in payments) and sum(l['status']=='PAID' for l in paid['logs'])==1)
        check('Payment consumes held inventory',sql(f"SELECT state FROM inventory_reservations WHERE order_id={oid};")=='CONSUMED')
        api('POST',f'orders/{oid}/cancel',{},user,409)
        api('GET',f'merchant/orders/{oid}',token=m2,expected=404)
        for action in ['accept','reject','start-preparing','ready']:
            api('POST',f'merchant/orders/{oid}/{action}',{'reason':'越权测试'} if action=='reject' else {},m2,404)
        check('Merchant detail/actions enforce ownership; paid customer cancellation blocked')
        api('POST',f'merchant/orders/{oid}/ready',{},m1,409)
        api('POST',f'merchant/orders/{oid}/start-preparing',{},m1,409)
        check('State machine rejects skipped preparation and readiness')
        with concurrent.futures.ThreadPoolExecutor(max_workers=3) as pool:
            accepted=list(pool.map(lambda _:api('POST',f'merchant/orders/{oid}/accept',{},m1),range(3)))
        check('Concurrent accept has one transition and one audit event',all(o['status']=='ACCEPTED' for o in accepted) and sql(f"SELECT COUNT(*) FROM order_status_logs WHERE order_id={oid} AND status='ACCEPTED';")=='1')
        api('POST',f'merchant/orders/{oid}/reject',{'reason':'接单后不能拒单'},m1,409)
        preparing=api('POST',f'merchant/orders/{oid}/start-preparing',{},m1)
        ready=api('POST',f'merchant/orders/{oid}/ready',{},m1)
        api('POST',f'merchant/orders/{oid}/ready',{},m1)
        check('Prepare and ready persist timestamps and are idempotent',preparing['preparingAt'] and ready['acceptedAt'] and ready['readyAt'] and sum(l['status']=='READY' for l in ready['logs'])==1)
        check('Merchant audit actor recorded',all(l['actorRole']=='MERCHANT' and l['actorId']!='null' for l in ready['logs'] if l['status'] in ['ACCEPTED','PREPARING','READY']))
        check('Order preserves address/specification/fees/remark',ready['contactName']=='MERCHANT_TEST' and ready['items'][0]['selectionText'] and ready['total']=='23.00' and '备注' in ready['remark'])
        active=api('GET','orders?status=ACTIVE',token=user)
        check('Customer active/history filters include merchant states',any(o['orderId']==oid for o in active['items']))
        rejected_id=order();api('POST',f'orders/{rejected_id}/simulate-pay',{},user)
        before=int(sql('SELECT stock FROM product_skus WHERE id=111;'))
        api('POST',f'merchant/orders/{rejected_id}/reject',{'reason':'   '},m1,400)
        reason='原料不足，演示拒单。'+'测'*120
        rejected=api('POST',f'merchant/orders/{rejected_id}/reject',{'reason':reason},m1)
        api('POST',f'merchant/orders/{rejected_id}/reject',{'reason':reason},m1)
        check('Reject records long reason and explicit simulated refund',rejected['status']=='REJECTED' and rejected['rejectReason']==reason and rejected['refundStatus']=='SIMULATED_REFUNDED')
        check('Reject restores consumed stock once',int(sql('SELECT stock FROM product_skus WHERE id=111;'))==before+1 and sql(f"SELECT COUNT(*) FROM order_status_logs WHERE order_id={rejected_id} AND status='REJECTED';")=='1')
        check('Rejected order appears in customer finished filter',any(o['orderId']==rejected_id for o in api('GET','orders?status=FINISHED',token=user)['items']))
        race_id=order();api('POST',f'orders/{race_id}/simulate-pay',{},user)
        def race(action):
            try:return api('POST',f'merchant/orders/{race_id}/{action}',{'reason':'并发拒单'} if action=='reject' else {},m1)['status']
            except AssertionError as e:
                if 'got 409' in str(e):return 'CONFLICT'
                raise
        with concurrent.futures.ThreadPoolExecutor(max_workers=2) as pool:results=list(pool.map(race,['accept','reject']))
        check('Accept/reject race has exactly one valid winner',results.count('CONFLICT')==1)
        cancelled_id=order();api('POST',f'orders/{cancelled_id}/cancel',{},user)
        api('POST',f'orders/{cancelled_id}/simulate-pay',{},user,409)
        check('Cancelled order cannot be simulated-paid')
        expired_id=order();sql(f"UPDATE orders SET expires_at=DATE_SUB(NOW(),INTERVAL 1 MINUTE) WHERE id={expired_id};")
        api('POST',f'orders/{expired_id}/simulate-pay',{},user,409)
        check('Expired unpaid order cannot be paid before scheduler runs')
        listed=api('GET','merchant/orders?shopId=1&status=ALL&page=0&size=1',token=m1)
        check('Merchant paging/filter validation',len(listed['items'])==1 and listed['total']>=len(created))
        api('GET','merchant/orders?shopId=1&status=BOGUS',token=m1,expected=400)
        api('GET','merchant/orders?shopId=1&page=-1',token=m1,expected=400)
        p=api('GET','merchant/products?shopId=1',token=m1)[0]
        product={'name':p['name'],'price':str(p['price']),'onSale':bool(p['on_sale'])}
        api('PUT',f"merchant/products/{p['id']}",dict(product,price='-1'),m1,400)
        api('PUT',f"merchant/products/{p['id']}",product,m2,404)
        try:
            api('PUT',f"merchant/products/{p['id']}",dict(product,price='21.50',onSale=False),m1)
            catalog=api('GET','catalog/shop_list_data.json')
            food=next(f for s in catalog if s['id']==1 for f in s['foodList'] if f['foodId']==p['id'])
            check('Merchant price and on-sale changes reach customer catalog',str(food['price'])=='21.5' or float(food['price'])==21.5)
            check('Off-sale flag reaches customer catalog',food['onSale'] is False)
        finally:api('PUT',f"merchant/products/{p['id']}",product,m1)
        sku=p['skus'][0];stock={'stock':sku['stock'],'expectedStock':sku['stock'],'maxQuantity':sku['max_quantity'],'enabled':bool(sku['enabled'])}
        api('PUT',f"merchant/skus/{sku['id']}",stock,m2,404)
        api('PUT',f"merchant/skus/{sku['id']}",dict(stock,expectedStock=sku['stock']+1),m1,409)
        api('PUT',f"merchant/skus/{sku['id']}",stock,m1)
        check('SKU writes enforce ownership and stale-stock conflict')
        shop=api('GET','merchant/shops',token=m1)[0]
        setting={'operatingStatus':shop['operating_status'],'openTime':shop['open_time'],'closeTime':shop['close_time'],'offerPrice':str(shop['offer_price']),'deliveryFee':str(shop['delivery_fee'])}
        api('PUT','merchant/shops/1/settings',setting,m2,404)
        api('PUT','merchant/shops/1/settings',dict(setting,openTime='25:00'),m1,400)
        try:
            api('PUT','merchant/shops/1/settings',dict(setting,operatingStatus='PAUSED'),m1)
            q=api('POST','checkout/preview',{'shopId':1,'addressId':address['id'],'items':[{'productId':11,'quantity':1}]},user)
            check('Merchant pause prevents customer checkout',not q['allowed'])
        finally:api('PUT','merchant/shops/1/settings',setting,m1)
        # Keep one paid order for immediate manual workbench verification.
        demo_id=order();api('POST',f'orders/{demo_id}/simulate-pay',{},user)
        api('POST','auth/logout',{},m2);api('GET','merchant/shops',token=m2,expected=401)
        check('Merchant logout revokes session')
        result={'passed':len(checks),'checks':checks,'readyOrderId':oid,'paidDemoOrderId':demo_id,'testedAt':datetime.now().isoformat(timespec='seconds')}
        (base.ROOT/'docs/merchant-results.json').write_text(json.dumps(result,ensure_ascii=False,indent=2),encoding='utf-8')
        print('ALL',len(checks),'MERCHANT CHECKS PASSED; demo paid order:',demo_id,flush=True)
    finally:
        for oid in created:
            try:
                value=api('GET',f'orders/{oid}',token=user)
                if value['status']=='PENDING_PAYMENT':api('POST',f'orders/{oid}/cancel',{},user)
            except Exception:pass
        api('DELETE','addresses/'+str(address['id']),token=user)

if __name__=='__main__':main()
