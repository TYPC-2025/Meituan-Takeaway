import runpy, time, subprocess, sys
g = runpy.run_path(r'D:\Projects\Meituan-Takeaway\scripts\submission-capture-1203.py')
run, tap, shot, dump, nodes, center = g['run'], g['tap'], g['shot'], g['dump'], g['nodes'], g['center']
OUT = g['OUT']

# --- 冷启动到登录页 ---
run('shell', 'am', 'force-stop', 'com.example.order')
run('shell', 'am', 'start', '-n', 'com.example.order/.activity.LoginActivity')
time.sleep(2.5)

rec = subprocess.Popen([g['ADB'], '-s', g['SERIAL'], 'shell', 'screenrecord',
                        '--bit-rate', '6000000', '--time-limit', '180',
                        '/sdcard/final-demo.mp4'])
time.sleep(2)
try:
    shot('01_登录页面')
    g['enter']('editText1', '08192977')
    g['enter']('editText2', '123456')
    tap('button1', pause=4.5)
    shot('02_外卖首页')

    tap('tv_shop_name', pause=3.0)
    shot('03_店铺菜单')

    # 清空历史购物车
    tap('iv_shop_car', pause=1.5)
    if g['find']('tv_clear') is not None:
        tap('tv_clear', pause=1.2)
        tap('清空', 'text', pause=1.5)

    # 商品一：宫保鸡丁 大份/微辣/无糖豆浆/加蛋
    tap('btn_add_car', pause=1.5)
    tap('大份', 'contains', pause=0.6)
    tap('微辣', 'text', pause=0.6)
    tap('无糖豆浆', 'text', pause=0.6)
    tap('加蛋', 'contains', pause=0.6)
    shot('04_规格选择')
    tap('android:id/button1', 'id', pause=2.0)

    # 商品二：番茄鸡蛋 小份/中辣/加肉/矿泉水
    adds = [n for n in nodes() if n.get('resource-id') == 'com.example.order:id/btn_add_car']
    x, y = center(adds[1])
    run('shell', 'input', 'tap', str(x), str(y))
    time.sleep(1.5)
    tap('小份', 'contains', pause=0.6)
    tap('中辣', 'text', pause=0.6)
    tap('加肉', 'contains', pause=0.6)
    tap('矿泉水', 'text', pause=0.6)
    tap('android:id/button1', 'id', pause=2.0)

    tap('iv_shop_car', pause=2.0)
    shot('05_购物车')

    tap('tv_settle_accounts', pause=3.5)
    shot('06_订单结算')

    tap('tv_payment', pause=3.0)
    shot('07_服务端报价')

    tap('android:id/button1', 'id', pause=5.0)   # 确认金额并下单 -> 订单详情
    shot('08_订单详情')

    tap('btn_pay', pause=2.0)
    tap('android:id/button1', 'id', pause=4.0)   # 确认模拟支付
    shot('09_模拟支付成功')

    run('shell', 'input', 'keyevent', '4')
    time.sleep(2.0)
    run('shell', 'input', 'keyevent', '4')
    time.sleep(2.5)
    tap('my_orders', pause=3.5)
    shot('10_我的订单')
    time.sleep(12.0)
finally:
    pid = run('shell', 'pidof', 'screenrecord').strip()
    if pid:
        run('shell', 'kill', '-2', pid)
    rec.wait(timeout=30)
    run('pull', '/sdcard/final-demo.mp4', str(OUT / '功能演示.mp4'))
    print('video saved')
