# 第三批验证：订单输入、订单快照及图片

## 启动
```powershell
Set-Location D:\Projects\Meituan-Takeaway
powershell -ExecutionPolicy Bypass -File .\start-demo.ps1 -Build
```
登录 08192977 / 123456，进入店铺，选购商品后去结算。

## 手动检查
1. 地址留空或输入空格，点击去支付：提示“请填写收货地址”，不显示二维码。
2. 输入地址“演示路1号”，电话留空或输入 123、12800138000、1380013800、13800abc000：提示“请输入正确的11位手机号”。
3. 输入演示号码 13800138000，点击去支付：允许显示原有二维码弹窗。这里只验证界面，不表示真实支付。
4. 地址、电话首尾空格会 trim；号码中间空格不接受。
5. 浏览三家店铺：封面不同；三种菜品各有对应示意图。同一种菜品在不同店铺复用同一图片。
6. 首页三张广告各有独立图片；图片 centerCrop 等比裁切，无拉伸。
7. 点击菜品查看大图，结算页图片应与该菜品一致。

## 自动化验证
保持模拟器亮屏、解锁：
```powershell
$env:JAVA_HOME='D:\Software\Java\temurin-11'
.\gradlew.bat connectedDebugAndroidTest --console=plain '-Pandroid.testInstrumentationRunnerArguments.class=com.example.order.OrderInputTest'
```
覆盖：空白地址、多种无效手机号、有效信息打开二维码、trim、shopId 与金额、输入集合及 getter 返回集合被修改后订单快照不变、9 张本地图片通过 Glide 加载、无效图片地址显示失败占位。

全部回归（含轮播、购物车）：
```powershell
.\gradlew.bat connectedDebugAndroidTest --console=plain
```
报告：app/build/reports/androidTests/connected/index.html。

## 图片来源与范围
本轮图片来自仓库已有 demo.png、banner.png、banner1.png 的裁切/缩放，为示意插画，不代表菜品实拍；未新增外部素材授权声明。
foods 和 shops 为 400x400，banners 为 900x300，路径保存在 shop_list_data.json。
加载占位为暖色背景，失败占位为灰色背景。错误路径测试使用临时数据，不修改演示 JSON。

订单信息仅保存在内存，无历史订单、跨启动存储和上传；手机规则仅支持中国大陆11位手机号。
