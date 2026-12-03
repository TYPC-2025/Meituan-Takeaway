# 第二批：购物车与结算验证

## 修改内容
- CarAdapter 仅通过 foodId 回调 onAdd/onMinus，不传 TextView。
- 每次修改集合后调用 refreshCart，重新统计总数量、商品金额并刷新列表和底栏。
- 数量归零移除菜品；清空或删光商品时固定隐藏购物车面板、角标、配送费和结算入口。
- 点击结算时再次计算并检查空购物车、商品金额与起送价，配送费不计入起送价。
- Money.format 使用 BigDecimal + HALF_UP，统一以两位小数显示购物车、菜单、菜品详情和订单金额。

## 启动
```powershell
Set-Location D:\Projects\Meituan-Takeaway
powershell -ExecutionPolicy Bypass -File .\start-demo.ps1 -Build
```
登录：08192977 / 123456。

## 使用现有演示数据手动验证
1. 打开第一家店铺，初始应显示“未选购商品”和“￥15.00起送”，没有数量角标。
2. 宫保鸡丁套餐单价 ￥20.00，连续选购两次。底部数量为 2、金额 ￥40.00。
3. 打开购物车，该菜只有一行、数量 2、行金额 ￥40.00。
4. 点加号：数量 3、行金额及底部金额 ￥60.00。
5. 连续点减号：￥40.00、￥20.00，然后移除最后一件；面板关闭，角标和配送费消失，恢复未选购状态。
6. 选购宫保鸡丁和番茄鸡蛋，合计 ￥42.00。打开购物车点清空，先取消，内容保持；再次清空并确认，全部归零。
7. 重新选一份宫保鸡丁，点去结算：商品小计 ￥20.00，配送费 ￥2.00，总价 ￥22.00。

## 起送价边界与小数精度
当前演示商品最低 20 元而起送价 15 元，因此金额不足/刚好达标的情况由自动化测试使用内存测试数据覆盖，不修改演示 JSON。
- 起送 40，商品 20：加一份不足；加两份刚好达标。
- 强制调用隐藏的结算按钮处理逻辑：不足金额时也不能打开订单。
- 起送 0.31，商品 0.10 + 0.20，配送费 2.00：商品额准确显示 0.30，仍差 0.01，不能把配送费计入起送金额。

## 自动复测
保持模拟器启动，在项目目录执行：
```powershell
$env:JAVA_HOME='D:\Software\Java\temurin-11'
.\gradlew.bat connectedDebugAndroidTest --console=plain '-Pandroid.testInstrumentationRunnerArguments.class=com.example.order.CartTest'
```
查看 app/build/reports/androidTests/connected/index.html，CartTest 两个测试应均通过。
运行不带 class 参数的 connectedDebugAndroidTest 可同时回归第一批 BannerTest。

本次不包含购物车跨重启保存、地址校验或真实支付。
