# 退款、售后与评价：操作和验收

## 当前实现范围

- 售后申请：问题类型、全额或部分金额、涉及餐品说明、最多3张图片凭证。
- 商家审核：同意/拒绝并填写原因；用户可以对拒绝申请提出一次申诉，售后管理员仲裁。
- 退款单独记录：已同意→处理中→模拟成功/失败，失败重试复用退款记录并增加尝试次数；不会在审核同意时直接显示成功。
- 已成功退款总额、剩余可退金额、申请历史与处理日志。重复请求、并发申请和重复执行不会多退。
- 已完成订单评价：1–5星、文字、最多3张图片；一单一评、商家一次回复、我的评价和店铺评价。
- Android订单详情提供“售后申请 / 退款记录 / 评价”；自动使用当前用户登录状态，无需再次登录。店铺详情公告下方文字可点击进入店铺评价。
- 网页同时提供用户、商家和售后管理员入口，商家原工作台侧栏有“售后审核 / 店铺评价”链接。

本期售后对象是**完成后7天内的订单**，评价期限为完成后15天。配送中取消、退货物流、到账短信和真实支付平台退款不在本期流程内。未支付取消及商家拒单沿用原有操作。

**所有退款为本地模拟，不发生真实扣款或资金退回。** 非local-demo配置或非SIMULATED支付订单不能执行模拟退款。真实渠道尚未接入，不能把页面上的模拟结果作为到账证明。

## 启动与入口

```powershell
Set-Location D:\Projects\Meituan-Takeaway
powershell -ExecutionPolicy Bypass -File .\start-demo.ps1 -Build
```

仅更新后端与网页时：

```powershell
.\backend\stop-backend.ps1
.\backend\start-backend.ps1 -Build
```

售后网页： http://localhost:8081/merchant/support.html

| 身份 | 演示账号 | 密码 | 权限 |
|---|---|---|---|
| 用户 | 08192977 / 08192978 | 123456 | 本人订单、申请、申诉、评价 |
| 商家 | merchant1 / merchant2 / merchant3 | 123456 | 所属店铺申请审核、模拟退款、评价回复 |
| 售后管理员 | supportadmin | 123456 | 全部售后审核和争议仲裁 |

售后管理员与dispatcher调度员是不同权限。账号仅本地演示使用。网页登录保存在当前页面内存，刷新网页需要重新登录；不同标签页可分别使用用户/商家/管理员身份。Android以本机用户会话打开页面，不把token放在URL里。

## 快速验证部分退款

先使用08192977完成一笔订单的模拟支付、商家接单出餐、骑手送达，使订单状态为“已完成”。也可使用自动验收留下的SUPPORT_TEST已完成订单，最新可手动验证订单号见 `docs/support-results.json` 的 `manualReadyOrderId`。

1. Android首页“我的订单”找到已完成订单，进入详情，点击“售后申请 / 退款记录 / 评价”。
2. 页面显示原实付、已模拟退款、剩余可退金额与商品规格。点击“申请售后 / 退款”。
3. 选择餐品质量/缺少餐品/送错餐品/其他问题。填写金额，例如3.00；原因中写明涉及哪道菜、问题是什么。
4. 可选择JPEG或PNG图片，最多3张。每张原文件最大2MB、宽高各不超过2048像素；过大的手机原图需先压缩。项目提供 `docs/support-test-image.png` 作为无个人信息的测试凭证。
5. 点击“确认提交”，出现“待审核”，可展开处理记录。
6. 浏览器打开售后网页，身份选“商家”，使用merchant1登录。找到同一订单的申请，核对原因与图片，点击“同意退款”，填写审核说明。
7. 此时状态是“已同意，待退款”。点击“执行模拟退款”，先出现“模拟退款处理中”，约3–5秒后变成“模拟退款成功”（页面每5秒刷新，也可手动刷新）。
8. Android页面自动刷新或手动点击刷新：已模拟退款增加3元，剩余可退减少3元。退款记录明确显示“不代表真实到账”。
9. 同一订单可继续申请剩余额度内的部分退款；一次只能有一笔进行中的申请。成功退款累计不能超过实付。

已完成餐品的质量售后**不恢复库存、不取消配送记录**，订单仍保留已完成状态。包装费、配送费包含在整单最高可退金额中，第一版不做按单个商品自动分摊；申请人填写金额及涉及餐品，由商家审核。

## 验证退款失败与重试

1. 新建申请，商家同意后，点击“测试模拟渠道失败”。
2. 先进入处理中，再进入“模拟退款失败”，剩余额度不会减少。
3. 点击“重试模拟退款”，等待成功。
4. 退款单ID保持相同，尝试次数增加；重复点击或网络重试不会生成多笔成功退款。
5. 失败申请仍视为进行中，须完成重试后才能发起另一笔售后，避免重复占用退款额度。

## 验证拒绝与管理员仲裁

1. 新建申请，商家点击“拒绝申请”并写原因。
2. 用户在自己的申请上点击“申诉至管理员”，补充说明。
3. 申请进入“申诉待仲裁”，商家不能再对争议自行改判。
4. 另开标签页，身份选“售后管理员”，使用supportadmin登录。
5. 查看原因、图片和处理日志，选择同意或拒绝，填写仲裁说明。
6. 同意后由商家或管理员执行模拟退款；拒绝则结束本申请。每个申请只允许一次申诉，仲裁后不能无限重复申诉。
7. 申诉期限为拒绝后7天；同一订单已有其他进行中的申请时不能同时重新打开旧争议。

## 验证评价与回复

1. 用户在已完成订单页面点击“评价本次订单”。选择1–5星，填写文字，可附最多3张图片。
2. 提交后按钮显示“已评价”，同一订单不能再创建第二条评价。
3. 商家售后网页点击“店铺评价”，找到对应评价，点击“回复评价”并提交。
4. 用户回到订单售后页面或“我的评价”，能看到评分、图片与商家回复及时间。
5. 点击“查看店铺评价”，查看此店铺评价列表；也可在App店铺详情点击公告区域中的“点击查看店铺评价”。
6. 网页评价列表可填写店铺ID查询该店公开评价。公开列表不显示订单号、用户ID或收货联系方式。

评价文字、图片与回复会向登录后的店铺评价读者展示；不要把地址、手机号等私人信息放进评价图片。售后图片只向本人、所属商家与售后管理员开放，未提交的上传图片只有上传本人可以查看。

评价期限为完成后15天。首版商家只可回复一次；不含匿名评价设置、分菜品评分、骑手评分、用户修改/删除评价或内容审核后台。

## 权限和边界验收

- 换08192978不能查看08192977的售后订单或私有凭证。
- merchant2不能审核或回复店铺1的申请/评价。
- 普通用户和dispatcher不能冒充supportadmin调用售后管理接口。
- 未完成订单不能发起本期售后或评价；超出7天/15天也被后端拒绝。
- 退款金额必须大于0、最多两位小数，不能超过剩余可退金额。
- 同时提交不同申请只允许一笔进行中；同标识同内容重试返回原记录，同标识不同内容返回409。
- 图片必须属于提交人；服务端解码并重新编码为PNG，拒绝非图片、格式不符、尺寸过大和过多图片。
- 已成功退款的申请重复执行只返回原结果，不重复入账；失败重试仍受剩余可退金额检查。
- 部分退款后继续保留订单的完成状态和配送历史，不把“售后状态”当成订单履约状态。

## 存储与接口

新增表：support_admins、support_images、aftersales、refund_records、support_logs、reviews。

退款记录按case_id唯一；申请/评价使用用户绑定的requestId；每个订单评价唯一。退款累计由DECIMAL/BigDecimal计算；订单行锁串行化同一订单的退款状态变更。当前模拟器由定时任务处理PROCESSING记录，重启后会继续处理未完成模拟退款。

关键接口均在 `/api/v1/support/` 下：

- `POST /{customer|merchant|admin}/login`
- `GET /orders`、`GET /orders/{id}`
- `POST /orders/{id}/cases`
- `GET /{role}/cases`
- `POST /{merchant|admin}/cases/{id}/decision`
- `POST /cases/{id}/appeal`
- `POST /{merchant|admin}/cases/{id}/refund`
- `POST /orders/{id}/review`
- `GET /{role}/reviews?shopId=1`
- `POST /reviews/{id}/reply`
- `POST /images`、`GET /images/{id}`

图片保存在项目MySQL中，当前没有自动清理未提交图片或轨迹/凭证保留周期。Android本期通过App内WebView复用售后页面，文件选择器使用系统文档选择，未要求整库相册权限。

## 自动验收

先完成rider1当前配送任务，再运行；验收会通过真实支付模拟、商家与骑手接口创建已完成SUPPORT_TEST订单。会保留订单、退款、评价及图片证据，成功下单正常消耗演示库存；临时地址删除，订单地址快照保留。临时真实渠道标记用于验证拒绝模拟退款，并在finally中恢复。

```powershell
& 'D:\Program Files\python\python.exe' scripts\verify-support.py
```

结果：`docs/support-results.json`。

原有回归依次运行，勿与改价、库存测试并行：

```powershell
& 'D:\Program Files\python\python.exe' scripts\verify-delivery.py
& 'D:\Program Files\python\python.exe' scripts\verify-merchant.py
& 'D:\Program Files\python\python.exe' scripts\verify-business-api.py
& 'D:\Program Files\python\python.exe' scripts\verify-commerce.py
```

Android点餐、配送、售后回归（含模拟GPS注入，排除独立的短信账号测试）：

```powershell
$env:ANDROID_SERIAL='emulator-5554'
& 'D:\Program Files\python\python.exe' scripts\run-support-android-tests.py
```

单独验证App内售后页面、用户会话自动带入与评价表单：

```powershell
$env:JAVA_HOME='D:\Software\Java\temurin-11'
$env:ANDROID_SERIAL='emulator-5554'
.\gradlew.bat connectedDebugAndroidTest --console=plain '-Pandroid.testInstrumentationRunnerArguments.class=com.example.order.SupportUiTest'
```

报告：`app/build/reports/androidTests/connected/index.html`。测试期间保持服务运行，不要中途重启后端。

本次直接运行所有20项Android测试时，独立AccountUiTest的验证码发送被已有的每网络每小时限额拦截；本模块未修改该限额。售后回归脚本仅排除此独立账号流程，保留原点餐、地址、购物车、配送与新增售后测试。
