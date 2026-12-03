# 食刻 · 仿美团外卖订餐系统（Android + Spring Boot + MySQL）

一个可以完整跑通的本地外卖业务闭环：Android 顾客端下单，商家后台接单出餐，调度中心派单，骑手端取餐送达，售后端处理退款与评价。

项目早期是「Tomcat 静态 JSON + Android 展示」的练手工程，现已扩展为 **Android 客户端 + Spring Boot 业务服务 + MySQL 业务库 + Vue 3 网页后台 + Tomcat 展示服务** 的多端系统。支付与退款均为本地模拟，不产生真实资金流动。

---

## 一、功能总览

### 顾客端（Android，应用名「食刻」）

| 模块 | 能力 |
|---|---|
| 账号 | 账号登录；手机号注册、忘记密码、登录后修改密码；验证码本地演示；BCrypt 存储、会话令牌 24 小时有效 |
| 首页 | 在线/离线双模式、轮播广告、店铺列表、分类筛选、店铺搜索、销量/起送价排序、营业状态提示 |
| 店铺 | 菜品卡片、分类标签、下架/售罄状态、规格（小份/大份）、口味、饮料、加料弹窗、参考单价 |
| 购物车 | 按「店铺 + 商品 + 规格组合」分行、数量加减、清空确认、按账号隔离并本地持久化、按最新菜单重算金额 |
| 结算 | 地址簿（新增/编辑/删除/设默认）、演示地图选点、直线距离与配送范围校验、立即送达或预约时段、备注 |
| 报价 | 服务端权威报价（商品金额、包装费、配送费、满减、优惠券）、2 分钟有效、下单二次校验 |
| 订单 | 创建、待支付、取消、15 分钟超时关闭、订单列表分页筛选、详情快照、状态时间线、刷新查询 |
| 支付 | 模拟支付（仅 local-demo 且显式开关开启）|
| 配送 | 订单页每 5 秒查询骑手、位置、来源与更新时间，超 60 秒标记过期，送达后隐藏位置 |
| 售后 | 申请售后（最多 3 张凭证）、剩余可退金额、退款记录、拒绝后申诉、评价与查看店铺评价 |
| 骑手端 | 独立骑手登录、上线/下线、接单、到店、取餐、送达、前台定位服务与轨迹上报 |

### 商家后台（Vue 3，http://localhost:8081/merchant/index.html ，`merchant1 / 123456`）

商家登录与店铺授权、订单轮询（5 秒）、筛选分页、订单详情、接单、开始制作、确认出餐、填写原因拒单；商品名称/价格/上下架、SKU 库存/限购/启停、营业状态与营业时间、起送价、配送费、预约配送参数维护。

### 配送中心（http://localhost:8081/merchant/delivery.html ，`dispatcher / rider1 / rider2`）

调度员与骑手分身份登录；任务队列、人工派单、取餐前改派、骑手拒绝、超时回队列、自动派单（直线距离 + 容量 + 新鲜度筛选）、异常上报与处理、骑手上线下线、到店/取餐/送达、轨迹与最近 50 笔记录；商家取餐点坐标与配送半径设置。

### 售后中心（http://localhost:8081/merchant/support.html ，`supportadmin / 123456`）

用户/商家/售后管理员三入口；商家审核同意或拒绝、执行模拟退款、失败重试、店铺评价回复；管理员仲裁申诉。

---

## 二、技术栈

| 层 | 技术 |
|---|---|
| Android | Java 8、compileSdk 32 / minSdk 21、Room（本地地址与购物车）、ViewPager2、OkHttp 3.12、Gson、Glide |
| 业务服务 | Spring Boot 3.3.5、Java 17、Spring JDBC、Bean Validation、Spring Security Crypto（BCrypt）、MySQL Connector |
| 数据库 | MySQL 8，独立实例监听 `127.0.0.1:3307`，库名 `takeaway`，数据目录 `backend/.local/mysql-data` |
| 网页后台 | Vue 3 + Vite，构建产物由 Spring Boot 同源提供 |
| 展示服务 | Tomcat 9.0.124，`8080` 提供店铺/广告图片与静态站点（店铺与广告数据现由后端 `catalog` 接口从业务库生成）|
| 演示地图 | Leaflet + OpenStreetMap 在线瓦片，WGS84 坐标，仅 4 个预置地标 |
| 验收脚本 | Python 3，真实 HTTP + MySQL 断言，结果写入 `docs/*-results.json` |

端口与地址：

```text
Tomcat 展示服务   http://localhost:8080/order/（图片、静态 JSON、测试夹具）
业务 API + 网页   http://localhost:8081/api/v1/
业务健康检查      http://localhost:8081/api/v1/health
店铺/广告数据     http://localhost:8081/api/v1/catalog/shop_list_data.json
商家后台          http://localhost:8081/merchant/index.html
配送中心          http://localhost:8081/merchant/delivery.html
售后中心          http://localhost:8081/merchant/support.html
模拟器访问宿主机   10.0.2.2（Android 端 API 根地址；菜品图片仍指向 10.0.2.2:8080）
```

---

## 三、仓库结构

```text
Meituan-Takeaway/
├─ app/                  Android 客户端（activity / adapter / api / bean / data / service / utils / views）
├─ backend/              Spring Boot 业务服务
│  ├─ src/main/java      Account / Commerce / Delivery / Merchant / Reservation / Support 等控制器与迁移
│  ├─ src/main/resources catalog.json、schema.sql、static/merchant（Vue 构建产物）
│  └─ .local/            随机数据库密码、日志、PID（不提交 Git）
├─ merchant/             Vue 3 后台源码（index / delivery / support 三个页面）
├─ server/               Tomcat 9 + 待部署站点 site/order（JSON、图片、测试 fixtures）
├─ scripts/              验收与辅助脚本（接口、Android、截图、录像、初始化数据库）
├─ docs/                 分模块验收说明与结果 JSON
├─ screenshots/          开发过程截图
├─ 作业提交_20261203/    运行截图与功能演示视频
├─ start-demo.ps1        一键启动（Tomcat → MySQL → 后端 → 模拟器 → APK）
└─ gradlew.bat           Android 构建入口
```

---

## 四、快速开始

### 环境要求（Windows 本机）

| 依赖 | 说明 |
|---|---|
| JDK 11 | Android Gradle 构建（脚本中为 `D:\Software\Java\temurin-11`）|
| JDK 17 | 后端运行与打包（脚本中为 `C:\Users\<user>\.jdks\temurin-17`）|
| Android SDK | `D:\SDK`，含 platform-tools、emulator、AVD `Meituan_API_32` |
| Maven 3.9+ | 后端打包 |
| Node.js + npm | 首次构建 Vue 后台需要联网装依赖 |
| Python 3 | 运行验收脚本、启动项目 MySQL |
| MySQL 8 二进制 | 由脚本拉起独立实例，**不改动系统 MySQL80 服务与数据** |

首次构建需要网络下载依赖；运行时不依赖外网 CDN（演示地图瓦片除外）。

### 一键启动

```powershell
Set-Location D:\Projects\Meituan-Takeaway
powershell -ExecutionPolicy Bypass -File .\start-demo.ps1
```

流程：启动 Tomcat（8080）→ 拉起项目 MySQL（3307）→ 启动后端（8081）→ 启动模拟器 → 安装并打开 APK。已有 APK 时不会重新构建。

重新构建后端、网页与 APK：

```powershell
powershell -ExecutionPolicy Bypass -File .\start-demo.ps1 -Build
```

`-Build` 会停止并重建后端 JAR、构建 Vue 后台、重新打包 APK；MySQL 数据保留。

### 分模块启停

```powershell
# 仅 Tomcat（-Deploy 会把 server/site/order 覆盖到 webapps/order）
.\server\start-server.ps1 [-Deploy]
.\server\stop-server.ps1

# 仅后端（-Build 先打包，打包前须先 stop）
.\backend\start-backend.ps1 [-Build]
.\backend\stop-backend.ps1

# 仅 Android
$env:JAVA_HOME='D:\Software\Java\temurin-11'
.\gradlew.bat assembleDebug --console=plain
```

产物：`app/build/outputs/apk/debug/app-debug.apk`；release 包 `app/build/outputs/apk/release/app-release.apk`（开启混淆与资源压缩，未配置 `keystore.properties` 时回退 debug 签名，仅可演示）。

### 演示账号（密码均为 `123456`）

| 身份 | 账号 | 入口 |
|---|---|---|
| 顾客 | `08192977`、`08192978` | Android 用户登录 |
| 商家 | `merchant1`、`merchant2`、`merchant3` | 商家后台，分别对应店铺 1/2/3 |
| 调度员 | `dispatcher` | 配送中心（选「调度员」）|
| 骑手 | `rider1`、`rider2` | 配送中心（选「骑手」）或 Android 骑手入口 |
| 售后管理员 | `supportadmin` | 售后中心 |

账号与身份绑定由后端表校验（`merchant_members` 等），前端不可自行授权；账号仅在 `local-demo` 配置下建立。

---

## 五、核心业务规则

### 订单状态机

```text
PENDING_PAYMENT → PAID → ACCEPTED → PREPARING → READY → DELIVERING → COMPLETED
        ↘ CANCELLED        ↘ REJECTED（仅模拟支付订单，模拟退款）
        ↘ CLOSED（15 分钟未支付）
```

配送任务独立流转：`UNASSIGNED → OFFERED → TO_SHOP → AT_SHOP → PICKED_UP → COMPLETED`，只有取餐与送达会同步推进订单状态，派单不会覆盖商家备餐状态。

### 金额与优惠

- 包装费每份 1 元，配送费按商家固定值（未接入距离分档）。
- 参加活动的商品金额（含规格与加料）满 50 减 5，包装费与配送费不计门槛，优惠券在店铺满减后抵扣。
- 金额统一 `DECIMAL` + `BigDecimal`，接口返回十进制字符串，客户端不得提交总价或用户 ID。

### 库存与幂等

- SKU 独立库存，单次限购 10 份，服务端事务预占（`HELD → CONSUMED / RELEASED`）。
- 同一 `requestId` 同内容重复提交返回原订单，不同内容返回 409；取消与超时关闭只释放一次。
- 关键写操作使用事务 + 行锁；状态重试返回原结果，不产生重复副作用。

### 时间与预约

- 报价 2 分钟有效，价格/地址/营业状态/库存变化后旧报价失效。
- 预约表示预计送达的 30 分钟时段；创建时同时占用时段名额与库存，未支付超时、取消、拒单均释放名额。
- 计划备餐时间到达后约 30 秒进入商家「待接单」。

### 配送与位置

- 直线距离（WGS84）判定 3 公里默认半径，报价与下单各校验一次。
- 自动派单要求取送坐标齐全、骑手在线、容量未满、位置 60 秒内、精度优于 200 米；测试坐标标记 `SIMULATED` 不作为真实派单依据。
- 骑手位置超过 60 秒标记过期，送达后不再向用户公开。

---

## 六、测试与验收

### 单元测试（JVM，无需设备）

```powershell
$env:JAVA_HOME='D:\Software\Java\temurin-11'
.\gradlew.bat testDebugUnitTest
```

覆盖 `MoneyTest`（金额格式化与 HALF_UP 取舍）、`CheckoutQuoteTest`（报价解析与明细拼接）、`FoodBeanTest`（购物车键归一化）。报告：`app/build/reports/tests/testDebugUnitTest/index.html`。

### 仪器化测试（需模拟器）

```powershell
.\gradlew.bat connectedDebugAndroidTest --console=plain
```

十余个测试类覆盖网络与离线、轮播、搜索排序、购物车、规格点餐、订单输入、本地功能、预约时段、演示地图、配送 UI 与前台定位、商家流程、售后页面、账号注册改密。报告：`app/build/reports/androidTests/connected/index.html`。

定位相关回归需注入模拟 GPS：

```powershell
& 'D:\Program Files\python\python.exe' scripts\run-android-delivery-tests.py [--delivery-only]
& 'D:\Program Files\python\python.exe' scripts\run-support-android-tests.py
```

### 接口与业务验收（真实 HTTP + MySQL）

保持后端与 MySQL 运行，按顺序执行，避免并行修改价格与库存：

```powershell
& 'D:\Program Files\python\python.exe' scripts\verify-business-api.py   # 登录、地址、下单、幂等、快照、超时
& 'D:\Program Files\python\python.exe' scripts\verify-commerce.py       # 报价、规格、库存、营业状态、并发抢库存
& 'D:\Program Files\python\python.exe' scripts\verify-merchant.py       # 接单/制作/出餐/拒单与权限
& 'D:\Program Files\python\python.exe' scripts\verify-delivery.py       # 派单、骑手流转、轨迹、自动派单
& 'D:\Program Files\python\python.exe' scripts\verify-support.py        # 售后、退款、申诉、评价
& 'D:\Program Files\python\python.exe' scripts\verify-reservation.py    # 预约时段、名额、激活、释放
& 'D:\Program Files\python\python.exe' scripts\verify-accounts.py       # 注册、找回、改密、频控
& 'D:\Program Files\python\python.exe' scripts\verify-map-range.py      # 配送范围与旧报价失效
```

脚本会创建带 `API_TEST`、`COMMERCE_TEST`、`MERCHANT_TEST`、`DELIVERY_TEST`、`SUPPORT_TEST` 等标识的订单并保留，临时修改的价格、库存、坐标、配置会在 `finally` 中恢复。结果写入 `docs/*-results.json`。

### 截图与演示视频

`scripts/submission-flow-1203.py` 会驱动模拟器走完「登录 → 首页 → 店铺 → 规格 → 购物车 → 结算 → 报价 → 订单 → 支付 → 订单列表」，同时录制 `功能演示.mp4` 并输出 10 张运行截图（当前产物在 `作业提交_20261203/`）。

---

## 七、文档索引

| 文档 | 内容 |
|---|---|
| [business-backend-verification.md](docs/business-backend-verification.md) | 第二阶段：Spring Boot + MySQL 订单业务、接口与数据表 |
| [commerce-verification.md](docs/commerce-verification.md) | 报价、规格、SKU 库存、营业状态与事务规则 |
| [cart-verification.md](docs/cart-verification.md) | 购物车按店隔离、持久化与价格刷新 |
| [local-features-verification.md](docs/local-features-verification.md) | 地址簿、搜索排序、购物车保存 |
| [network-verification.md](docs/network-verification.md) | Tomcat 直连数据源、失败重试与离线模式（早期阶段记录，现店铺数据改由后端 catalog 提供）|
| [banner-verification.md](docs/banner-verification.md) | 轮播广告接口与点击跳转 |
| [ui-stage1-verification.md](docs/ui-stage1-verification.md) · [ui-stages-2-4-progress.md](docs/ui-stages-2-4-progress.md) | 界面改造与进度 |
| [map-verification.md](docs/map-verification.md) | 演示地图选点、坐标与配送范围 |
| [merchant-verification.md](docs/merchant-verification.md) | 商家后台、接单出餐、拒单与权限 |
| [delivery-verification.md](docs/delivery-verification.md) | 配送调度、骑手端、定位与自动派单 |
| [reservation-verification.md](docs/reservation-verification.md) | 预约配送时段、名额与取消 |
| [accounts-verification.md](docs/accounts-verification.md) | 注册、找回密码、修改密码与频控 |
| [support-verification.md](docs/support-verification.md) | 售后、退款、申诉仲裁与评价 |
| [testing-release.md](docs/testing-release.md) | 单元/仪器化测试、release 混淆签名、演示账号隔离 |
| [image-sources.md](docs/image-sources.md) · [photo-replacement.md](docs/photo-replacement.md) | 图片来源与授权、菜品照片替换 |
| [order-images-verification.md](docs/order-images-verification.md) | 订单卡片缩略图与图片链路 |

---

## 八、已知边界

1. **支付与退款全部为本地模拟**，未接入微信/支付宝，页面的「模拟成功」不构成到账凭证。
2. **配送**：无真实地图底图与道路路线、无骑行导航与预计到达时间、无收货码核销；自动派单按直线距离而非道路耗时。
3. **营销**：无优惠券发放与过期规则、无满减门槛的可视化配置、配送费不按距离/时段分档。
4. **账号**：无第三方登录、头像上传与真实短信网关；验证码为本地演示码。
5. **商家后台**：无新建商品、加料选项编辑、新订单声音提醒与经营统计页面消费。
6. **评价与售后**：无分菜品/骑手评分、匿名评价、评价修改删除与内容审核后台。
7. **部署与安全**：明文 HTTP、演示账户与随机本地数据库密码仅用于本机演示；`local-demo` 之外的配置默认关闭模拟支付与演示验证码。
8. **性能与并发**：本地单调度锁串行化配送写入，适合单机演示；大量骑手并发需改为队列与按任务/骑手细化锁。图片、轨迹与凭证尚无保留周期与自动清理。
9. **设备覆盖**：真机后台定位与厂商省电策略、无障碍（TalkBack）与多屏适配尚未实机验收。

---

## 九、配置与版本控制说明

- `backend/.local/`（数据库密码、日志、PID）、`backend/target/`、`merchant/node_modules/`、`server/apache-tomcat-*/` 与压缩包、`*.keystore`、`keystore.properties` 均已加入 `.gitignore`，不应提交。
- 修改 Android 访问地址：`utils/Constant.java` 中的服务根地址（模拟器 `10.0.2.2`，真机改为电脑局域网 IP，注意末尾斜线）。
- 修改展示数据：店铺名称、价格、图片等以数据库 `shops`/`products` 表为准（`backend/src/main/resources/catalog.json` 提供店铺与菜品的静态骨架）；替换图片仍放 `server/site/order/img/`，用 `start-server.ps1 -Deploy` 部署即可，无需重编译 APK；`server/site/order/*.json` 与 `fixtures/` 用于静态站点与网络异常测试。
- 服务日志：`backend/.local/backend.out.log`、`backend/.local/backend.err.log`、`server/tomcat.out.log`。
