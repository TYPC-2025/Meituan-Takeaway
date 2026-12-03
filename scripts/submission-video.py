import runpy,time,subprocess
g=runpy.run_path('scripts/submission-capture.py')
run,tap,shot=g['run'],g['tap'],g['shot']
def click(x,y,pause=1.5):run('shell','input','tap',str(x),str(y));time.sleep(pause)
rec=subprocess.Popen([g['ADB'],'-s','emulator-5554','shell','screenrecord','--bit-rate','4000000','--time-limit','150','/sdcard/final-demo.mp4'])
try:
 time.sleep(3)
 tap('tv_shop_name');time.sleep(2)
 tap('btn_add_car');time.sleep(2)
 # Coordinates from the captured specification dialog on this emulator.
 click(380,645);click(180,960);click(180,1190)
 shot('04_规格选择');click(840,1645)
 tap('iv_shop_car');shot('05_购物车');time.sleep(2)
 tap('tv_settle_accounts');shot('06_订单结算');time.sleep(2)
 tap('tv_payment');time.sleep(2);shot('07_服务端报价')
 tap('确认金额并下单');time.sleep(3);shot('08_订单详情')
 tap('模拟支付（本地演示，不扣款）');tap('确认模拟支付');time.sleep(2);shot('09_模拟支付成功')
 run('shell','input','keyevent','4');time.sleep(1)
 run('shell','input','keyevent','4');time.sleep(1)
 tap('my_orders');time.sleep(2);shot('10_我的订单');time.sleep(3)
finally:
 pid=run('shell','pidof','screenrecord').strip()
 if pid:run('shell','kill','-2',pid)
 rec.wait(timeout=20)
 run('pull','/sdcard/final-demo.mp4',str(g['OUT']/'功能演示.mp4'))
