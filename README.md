# PangGuai-Lite（胖乖淋浴轻量客户端研究）

针对胖乖生活（`com.qiekj.user`）淋浴业务流程的静态分析与独立轻量客户端验证项目。

> 仅用于学习研究与本人账号、本人现场设备的正常用户业务流程验证。请遵守服务条款与适用法律。

## 目录结构

| 目录/文件 | 说明 | 是否入库 |
| --- | --- | --- |
| `analysis/shower-startup-flow.md` | 扫码至淋浴启动完整调用链静态分析报告 + 真机实测修正记录 | 是 |
| `android-app/` | 独立 Android 轻量客户端源码（Kotlin + OkHttp + CameraX + MLKit） | 是 |
| `tools/` | 早期 Node.js 只读预检 / 受控淋浴启动验证脚本 | 是 |
| `local-artifacts/` | 原 APK 样本（`base.apk`）、JADX 工具、反编译产物（`decompiled/`）、临时诊断文件 | 否（`.gitignore`） |

## 轻量客户端构建

前置环境（全部在 D 盘，不影响系统默认 Java）：
- Android Studio 本体：`D:\Android\android-studio`（自带 JDK `jbr`）
- Android SDK：`D:\Android\Sdk`（含 `platforms\android-37.0`、`build-tools\36.0.0`、`platform-tools`）
- Gradle：`D:\Android\gradle-9.6.0`（由构建脚本自动下载）

构建并安装到已开启 USB 调试的 Android 手机：

```powershell
pwsh -NoProfile -ExecutionPolicy Bypass -File ".\android-app\build-local.ps1" -Task "assembleDebug"
& 'D:\Android\Sdk\platform-tools\adb.exe' install -r '.\android-app\app\build\outputs\apk\debug\app-debug.apk'
```

### 签名常量说明
应用请求签名所需的两个常量（通用 `appSecret` 与 `LOCATION_SECRET`）由 `android-app/app/build.gradle.kts` 在编译时从本地反编译文件 `local-artifacts/decompiled/clean-src/com/qiekj/user/http/interceptor/HeadInterceptor.java` 读取并注入 `BuildConfig`，源码中不硬编码明文密钥。

## 已实测验证的链路要点
- 签名：`SHA256(appSecret=...&channel=android_app&timestamp=...&token=...&version=1.152.0&<path>)`，表单末尾附 `token=`，Header 带 `Authorization`。
- 解锁额外带 `orderRiskSign` / `orderRiskTimestamp` 与 Header `imei/categoryCode/lat/lng`。
- **关键前置**：必须先 `POST /payChannelRoute/addUserAfterPayChannel`（`method=15` 支付宝免密）返回 `code=0`，否则 `goods/shower/unlock` 返回 `code=-1 下单异常`。
- 启动后 `machine/msg/sync`（1s × 15 次，`state=OK` 或 `code=05` 判成功）→ `goods/shower/sync`（1.5s，`status=3/5` 结束、`6` 异常）。
- 远程结束：`shower/goods/remoteEnd`；免密渠道下服务端自动结算扣费。