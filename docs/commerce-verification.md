# 第三阶段：报价、规格、库存和营业状态

## 启动
```powershell
Set-Location D:\Projects\Meituan-Takeaway
powershell -ExecutionPolicy Bypass -File .\start-demo.ps1 -Build
```
账号08192977/08192978，密码123456。

## 页面验证
1. 首页显示营业状态，店铺详情显示营业时间。在线店铺菜单来自业务数据库，不再以Tomcat商品价格作为权威数据。
2. 点击“选规格”，必须选择小份/大份、口味、饮料；可勾选加蛋和加肉，最多2项。
3. 同菜品同组合再次选购合并数量；小份/大份或不同口味、加料分成不同购物车行。
4. 查看购物车，规格名称及组合价格正确；返回重进仍恢复，价格按最新菜单计算。
5. 进入订单，填写地址，点击“获取报价并结算”。弹窗展示商品金额、包装费、配送费、满减和应付金额。
6. 点“返回修改”不会创建订单；只有“确认金额并下单”才创建。
7. 示例：宫保鸡丁大份+加蛋单价27元，买2份：商品54、包装2、配送2、满减5，应付53元。
8. 订单详情显示下单规格快照、包装费与优惠。取消后对应SKU库存恢复，重复取消不重复释放。

## 规则
- 报价2分钟有效。创建订单再次校验价格、地址、营业状态和库存，改变后返回409，须重新预览确认。
- 包装费每份1元；配送费按商家；参加活动的商品金额满50减5，含规格和加料；包装/配送不计门槛；不叠加；优惠不超过可优惠金额。
- SKU独立库存，单次上限10份。不同选项行的同SKU数量合并校验。
- 商家OPEN且处于营业时段才接受即时订单；REST/PAUSED或营业时段外不能下单。
- 营业开始等于结束表示全天；跨午夜时段也支持。
- supports_reservation标记已提供，当前没有预约下单入口；休息中不会借预约标记绕过即时单校验。
- 商品on_sale控制上下架，SKU enabled/stock控制售罄，库存仅服务端事务预占。
- 订单取消/15分钟超时关闭，HELD预占转RELEASED且仅恢复一次。
- 真实支付尚未接入，因此本阶段没有对外“已支付消耗”操作；已支付库存消耗将在支付阶段接入。

## 数据库字段
shops：operating_status/open_time/close_time/supports_reservation、包装与满减规则。
products：on_sale、discount_eligible。
product_skus：名称、加价、库存、单次上限、enabled。
product_options：taste/addon/drink分组，选项加价。
checkout_quotes：用户绑定、输入摘要、价格快照摘要、过期时间。
inventory_reservations：订单、SKU、数量、HELD/RELEASED状态。
orders/order_items增加包装、优惠和规格快照；旧订单数据保留。
Room从v1迁移到v2，购物车主键升级为店铺+商品+组合标识，保留旧记录并恢复默认规格。

## 自动业务验证
```powershell
& 'D:\Program Files\python\python.exe' scripts\verify-commerce.py
```
会验证真实MySQL事务：报价费用、组合快照、取消只释放一次、改价拒绝、报价过期、休息/暂停、下架/售罄、限购、两个用户抢最后1份、超时释放、必选校验、不同组合分行。
结果：docs/commerce-results.json。使用COMMERCE_TEST订单，临时修改商品/库存后会恢复，测试订单保留。

## Android回归
```powershell
$env:JAVA_HOME='D:\Software\Java\temurin-11'
.\gradlew.bat connectedDebugAndroidTest --console=plain
```
报告 app/build/reports/androidTests/connected/index.html。

## 手动异常验证
通过项目数据库临时修改SKU库存/商品价格/商家状态后刷新首页：
- stock=0：售罄规格不可选。
- enabled=FALSE：规格不可选。
- on_sale=FALSE：选购按钮禁用。
- operating_status='REST'或'PAUSED'：店铺可以浏览，但无法提交即时单。
- 打开报价后修改价格，再确认：拒绝旧报价，重新预览显示新金额。
- 在两台模拟器用不同账号选最后1份，同时确认：只有一个成功。
修改前记录原值，验证后恢复；自动脚本已覆盖这些情况。

查看示例与连接方法：backend/.local/database.json保存本机随机密码，不应复制到源码或截图。
