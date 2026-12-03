# 首页广告轮播验证

## 实现
- ViewPager2 1.0.0 + BannerAdapter；BannerBean 保存 shopId 和 imageUrl。
- 当前广告从本地店铺生成，三家店铺对应三个入口，复用 banner.png/banner1.png。
- 主线程 Handler 每 5 秒切页，最后一页回到第一页。
- 页面暂停时移除定时任务，恢复时重新计时，手动滑动停止后重新计时。
- 圆点随选中页变化；容器高度为实际宽度的 1/3。
- 空广告隐藏区域；单广告隐藏圆点并停止自动切换。

## 启动
在 PowerShell 执行：

```powershell
Set-Location D:\Projects\Meituan-Takeaway
powershell -ExecutionPolicy Bypass -File .\start-demo.ps1 -Build
```

账号 08192977，密码 123456。

## 手动验收
1. 登录后观察首页，广告下有三个圆点，当前圆点为白色。
2. 不操作，等待约 5 秒，切换到下一页；再观察最后一页回到第一页。
3. 在广告区域横向滑动，图片与圆点一起更新；停手后约 5 秒继续自动切换。
4. 点击当前广告，核对详情店铺；第 1/2/3 页分别对应本地店铺列表的第 1/2/3 家。
5. 在详情页等待超过 5 秒，返回首页，轮播从返回后重新计时。
6. 手机 Home 键离开再返回，应用正常恢复，不出现连续快速跳页。
7. 点击普通店铺列表，确认原店铺详情入口依然正常。
8. 返回后选购商品并进入订单，确认原点餐流程未受影响。

## 自动化验证
保持模拟器在线，执行：

```powershell
$env:JAVA_HOME='D:\Software\Java\temurin-11'
.\gradlew.bat connectedDebugAndroidTest --console=plain '-Pandroid.testInstrumentationRunnerArguments.class=com.example.order.BannerTest'
```

测试覆盖自动切换、末页循环、圆点选中、详情页期间暂停、返回恢复、单条/空数据场景；测试在内存中更换数据，不修改 assets 文件。
报告：app/build/reports/androidTests/connected/index.html。

本轮仅实现第一批功能；广告为本地素材，没有接入远程广告接口。
