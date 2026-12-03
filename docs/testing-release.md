# 测试、构建与发布说明

## 一、自动化测试

### 本地单元测试（JVM，无需设备/模拟器）

覆盖纯逻辑工具与数据模型，不依赖 Android 框架：

| 测试类 | 覆盖内容 |
| --- | --- |
| `utils/MoneyTest` | 金额两位小数格式化、四舍五入（HALF_UP）、零值/负数/大额边界 |
| `bean/CheckoutQuoteTest` | 服务端报价 JSON 解析、金额与店铺优惠/优惠券抵扣明细拼接、无券时隐藏券行 |
| `bean/FoodBeanTest` | 购物车键对选项顺序归一化、按规格/商品区分、名称与规格摘要拼接 |

运行命令（项目根目录）：

```powershell
$env:JAVA_HOME='D:\Software\Java\temurin-11'
.\gradlew.bat testDebugUnitTest
```

报告位置：`app/build/reports/tests/testDebugUnitTest/index.html`。

### 仪器化测试（androidTest，需模拟器/设备）

覆盖点餐、购物车、地址、配送、售后、账号等主流程 UI 与网络链路，运行：

```powershell
.\gradlew.bat connectedDebugAndroidTest
```

## 二、Release 构建与混淆

`app/build.gradle` 的 `release` 构建类型已开启：

- `minifyEnabled true`：代码混淆与压缩；
- `shrinkResources true`：移除未引用资源；
- `proguardFiles`：默认优化规则 + `app/proguard-rules.pro`。

`proguard-rules.pro` 已保留：

- `bean`、`data` 包模型字段（Gson 反射序列化依赖字段名）；
- Room 实体与数据库类；
- Serializable 写入/读取方法；
- Gson / OkHttp / Okio / Glide 必要类与注解；
- 行号属性（便于定位 release 堆栈）。

### 正式签名配置

仓库不内置发布密钥。正式上架前，在**项目根目录**新建 `keystore.properties`（已加入忽略，勿提交）：

```properties
storeFile=../release.keystore
storePassword=你的库密码
keyAlias=你的别名
keyPassword=你的密钥密码
```

生成密钥库示例：

```powershell
keytool -genkeypair -v -keystore release.keystore -alias order-release -keyalg RSA -keysize 2048 -validity 10000
```

- 未配置 `keystore.properties` 时，release 包回退 debug 签名，**仅用于演示，不可上架**；
- 构建产物：`app/build/outputs/apk/release/app-release.apk`。

## 三、演示账号隔离

登录页的演示账号/密码说明仅在**可调试（debuggable）**构建显示：

- 判断依据 `ApplicationInfo.FLAG_DEBUGGABLE`；
- release 包中「查看演示账号」入口与账号密码说明整块隐藏；
- 后端演示账号（`08192977 / 08192978`，密码 `123456`）不得出现在正式包文案或接口返回中。

## 四、下一阶段待办清单

以下项在本地演示环境暂以模拟/占位实现，正式化前需补齐：

1. **支付与退款**：接入真实支付渠道（微信/支付宝）、支付结果异步回调、退款到账状态与凭证；当前为本地模拟扣款与模拟退款。
2. **配送闭环**：真实地图底图与道路路线规划、骑手导航、到店/取餐扫码、收货码二维码核销、送达拍照凭证上传；当前收货码为 6 位数字人工核对。
3. **营销体系**：优惠券后台发放与过期规则、满减门槛可视化后台配置、配送费按距离/时段真实分档计价；当前配送费为商家固定值。
4. **账号与安全**：第三方登录（微信/QQ 等）、头像上传、手机号验证码真实短信网关；当前验证码为本地演示码。
5. **商家后台**：新订单声音/弹窗提醒、加料选项（口味/加料/饮料）编辑界面、经营统计卡片在 Vue 后台的界面消费；统计接口已就绪。
6. **评价与售后**：分菜品评分、骑手评分、匿名评价、评价修改/删除；售后图片本地大图预览与上传。
7. **工程与体验**：全设备无障碍（TalkBack）走查、截图与多屏适配、Crash 上报、Release 包实测回归。
