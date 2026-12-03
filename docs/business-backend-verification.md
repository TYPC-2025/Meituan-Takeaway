# 第二阶段：Spring Boot + MySQL 订单业务

## 当前运行结构
- Android：Java，业务 API 根地址 `http://10.0.2.2:8081/api/v1/`。
- Spring Boot 3.3.5 / Java 17：8081 端口。
- 项目独立 MySQL 8：127.0.0.1:3307，数据库 takeaway；数据目录 backend/.local/mysql-data。
- 原 MySQL80 服务及其数据不变；Tomcat 8080 继续提供店铺展示和图片。
- 数据库密码随机生成，仅保存 backend/.local/database.json，已加入 .gitignore，不写入 Android。
- 登录凭证随机生成，数据库只保存其 SHA-256，24小时有效；密码 BCrypt 存储。

## 一键启动
```powershell
Set-Location D:\Projects\Meituan-Takeaway
powershell -ExecutionPolicy Bypass -File .\start-demo.ps1 -Build
```
先启动 Tomcat、独立 MySQL、Spring Boot，再启动模拟器、安装 APK。
测试用户：08192977 和 08192978，密码均为 123456。仅用于本机开发演示。

修改后端后重新打包并重启：
```powershell
powershell -ExecutionPolicy Bypass -File .\backend\stop-backend.ps1
powershell -ExecutionPolicy Bypass -File .\backend\start-backend.ps1 -Build
```
首次 Maven 下载较慢，后续使用缓存。MySQL 使用电脑已有二进制，不修改 Windows MySQL80 服务。

## 用户操作验证
1. 使用错误密码，登录必须失败；正确密码通过服务器登录。
2. 进入店铺，选购商品并结算；选择或新增收货地址，填写选填备注。
3. 点击“提交订单”：当前不再直接弹二维码，而是创建数据库订单并进入订单详情。
4. 详情显示订单编号、服务器状态、商品与地址快照、费用明细、创建/截止时间和状态记录。
5. 待支付订单可取消，重复取消不产生重复记录；15分钟未支付自动关闭（调度最多额外延迟约30秒）。
6. 首页“我的订单”可按全部、待支付、进行中、已完成/已取消筛选，支持分页和刷新。
7. 退出登录再登录，历史订单仍在。
8. 换第二个测试账号，不能看到第一个账号的订单或地址。本地购物车也按账号隔离。
9. 地址簿现在使用服务器保存的本人地址；旧版 Room 地址不自动归属或上传到任意账号，可重新添加。
10. 提交失败后到“我的订单”点击刷新查询。客户端会先尝试按 requestId 查询，网络重试沿用原提交内容与标识；不要把超时直接理解为订单未创建。

## 接口
无需登录：POST /api/v1/auth/login；GET /api/v1/health。
其余携带 Authorization: Bearer <token>：
- GET /auth/me；POST /auth/logout
- GET/POST /addresses
- PUT/DELETE /addresses/{id}；POST /addresses/{id}/default
- POST /orders
- GET /orders?status=ALL&page=0&size=20
- GET /orders/{id}
- GET /orders/by-request/{requestId}
- POST /orders/{id}/cancel

POST /orders 只接受 shopId、addressId、items(productId,quantity)、remark、requestId。
服务端查询商品价格及起送价，不接受客户端总价/userId。金额以十进制字符串返回，数据库 DECIMAL，Java BigDecimal。
同用户同 requestId 同内容返回原订单；同标识不同内容返回409。并发请求通过事务、用户行锁、唯一键保护。
所有订单与地址查询/修改均校验登录用户归属，越权返回404。

## 数据表
users、sessions、user_addresses、shops、products、orders、order_items、order_status_logs。
订单中复制店铺名、联系人/地址/电话、商品名/单价/数量及费用，后续修改不回写历史快照。
初次启动从 catalog.json 初始化商家和商品；重启不覆盖已有价格。
Tomcat JSON 是展示数据，业务价格由 products 表权威计算。同步修改展示价格与业务价格可避免预览差异；结算报价确认属于下一阶段。

## 自动接口验收
```powershell
& 'D:\Program Files\python\python.exe' scripts\verify-business-api.py
```
在真实 HTTP 服务与项目 MySQL 上检查：登录、地址隔离、创建落库、并发幂等、重复标识冲突、篡改金额、跨店商品、订单隔离、快照、最新价格、取消、分页、丢失响应恢复、超时关闭、退出再登录。
会生成标有 API_TEST 的测试订单；临时商品改价在 finally 中恢复，测试地址清理；订单及日志保留供查看。
结果：docs/business-api-results.json。

查看数据库实际记录（不打印密码）：
```powershell
& 'D:\Program Files\python\python.exe' scripts\inspect-business-db.py
```

## Android 回归
保持服务启动、模拟器亮屏解锁：
```powershell
$env:JAVA_HOME='D:\Software\Java\temurin-11'
.\gradlew.bat connectedDebugAndroidTest --console=plain
```
测试已适配服务端登录、云端地址簿与提交后订单详情，仍覆盖轮播、购物车、搜索排序、快照与图片网络。
报告 app/build/reports/androidTests/connected/index.html。

## 边界
本阶段支持 PENDING_PAYMENT、CANCELLED、CLOSED；进行中/已完成筛选暂可能为空。
尚未接真实支付、商家接单、库存预占、配送或退款。测试凭证与明文 HTTP 仅用于本地演示，不是生产部署配置。
服务日志 backend/.local/backend.out.log；数据和本机配置不要提交 Git。
