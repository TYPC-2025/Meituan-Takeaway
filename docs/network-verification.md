# 第四批：Tomcat 网络数据与失败重试

## 当前配置
- Tomcat 9.0.124，位于 server/apache-tomcat-9.0.124，下载包已核对官方 SHA-512。
- Java：D:\Software\Java\temurin-11；HTTP 端口 8080，Tomcat 关闭端口 8005。
- 模拟器根地址：http://10.0.2.2:8080/order/。
- 两个接口：shop_list_data.json、banner_list_data.json。
- 图片路径使用 img/... 相对地址，由 OkHttp HttpUrl.resolve 解析。
- 首页默认为网络模式；失败不会自动替换为本地数据。点击“离线演示”才切换，页面明确显示模式。

## 一键启动
```powershell
Set-Location D:\Projects\Meituan-Takeaway
powershell -ExecutionPolicy Bypass -File .\start-demo.ps1 -Build
```
脚本先启动 Tomcat，再启动模拟器、安装应用；账号 08192977 / 123456。
仅启动服务：
```powershell
powershell -ExecutionPolicy Bypass -File .\server\start-server.ps1
```

## 电脑检查接口
- http://localhost:8080/order/shop_list_data.json
- http://localhost:8080/order/banner_list_data.json
- http://localhost:8080/order/img/foods/kung_pao_chicken.png
浏览器应能分别看到 JSON 数组和图片。

## 正常加载
首页显示“已连接服务器 · 店铺 3 家”，福利字段显示“Tomcat 在线数据”。
轮播点击进入对应店铺，店铺和菜品图片从服务器加载；点餐到订单流程保持不变。

## 实际停服与重试
1. 在 PowerShell 运行：
```powershell
powershell -ExecutionPolicy Bypass -File .\server\stop-server.ps1
```
2. 首页点“刷新服务器数据”，应显示无法连接服务器或超时，以及“重试”；旧店铺会清空，不误显示为在线。
3. 点“离线演示”：能显示本地店铺，状态明确为“当前为离线演示数据”。
4. 运行 start-server.ps1，回到首页点“刷新服务器数据/重试”，恢复在线数据。
注意：start-demo.ps1 会自动启动服务器，因此验证停服时不要重新运行一键启动脚本。

## 修改服务器数据，确认不是 APK 内置内容
资源源文件：server/site/order/。
实际服务目录：server/apache-tomcat-9.0.124/webapps/order/。
推荐修改源文件的 shopName、saleNum 或价格，再部署：
```powershell
powershell -ExecutionPolicy Bypass -File .\server\start-server.ps1 -Deploy
```
首页点击刷新即可看到变化，不需要重新编译 Android。
也可直接修改实际服务目录中的 JSON 后刷新，但后续 -Deploy 会覆盖为源文件内容。
所有 JSON 使用 UTF-8 保存，不要删除必须字段或更改字段类型。

## 空数据与格式错误（建议自动化验证）
fixtures/empty：店铺和广告均为空数组，显示“暂无店铺（服务器数据）”。
fixtures/invalid：店铺 JSON 语法错误，显示格式错误。
fixtures/bad-banner：广告 JSON 类型错误，显示格式错误。
不存在路径：HTTP 404，显示服务端错误。
自动化测试用这些隔离目录，不修改正常演示接口。

## 自动化复测
先启动 Tomcat，保持模拟器亮屏和解锁：
```powershell
$env:JAVA_HOME='D:\Software\Java\temurin-11'
.\gradlew.bat connectedDebugAndroidTest --console=plain '-Pandroid.testInstrumentationRunnerArguments.class=com.example.order.NetworkTest'
```
覆盖成功、空数据、JSON 错误、广告错误、404、拒绝连接、重试、离线模式、独立广告接口、HTTP 图片、请求取消、读取超时。
完整回归：
```powershell
.\gradlew.bat connectedDebugAndroidTest --console=plain
```
报告：app/build/reports/androidTests/connected/index.html。

## 请求与生命周期
连接超时 5 秒、读取超时 8 秒、单个请求总超时 12 秒；JSON 请求在后台线程执行。
响应体通过 try-with-resources 关闭，HTTP 与 JSON 错误分开提示。
加载期间禁用刷新，避免重复请求；Activity 销毁取消 Call、关闭后台任务；过期结果不更新界面。

## 真机运行
修改 Constant.WEB_SITE 为电脑局域网 IP，例如 http://192.168.1.100:8080/order/，保留末尾斜线，重新构建。
手机与电脑需在可互访的局域网，必要时允许本机防火墙的 8080 入站访问。本轮未更改系统防火墙。
JSON 使用相对图片地址，因此不必逐项替换 IP。

本轮提供静态 JSON 和图片服务，没有数据库、真实订单后端或真实支付；HTTP 放行用于本地开发演示。
