# 腕盘（BaiduPan Wear）会话移交说明

生成时间：2026-12-02 · 目标：把本项目转移到另一台设备继续开发。

> **最新状态（v1.5.18）**：下方历史记录中提到的 `DEVICE_CODE` 设备码登录**已移除**，`LoginMode`/`loginMode`
> 设置项也已删除；现行登录方式为「粘贴 BDUSS/STOKEN（主用）」+「网页登录（系统 WebView，实验性，二级菜单）」，
> 另有「不登录继续」仅浏览界面。**体验模式（Mock 演示数据）已彻底移除**：`MockPanRepository`、
> `PanRepositoryRouter`、`useMock` 设置、模拟传输及演示缓存清理逻辑全部删除，DI 直接绑定 `RemotePanRepository`。
> `phone/` 模块已重新启用为「腕盘 · 登录助手」（独立凭证抓取工具，非 GMS 伴侣）。GeckoView 曾短暂引入后因 OOM 移除。
> 下文为 2026-12-02 时点快照，仅作历史参考。

## 2026-12-02 之后的重要变更（去 Google 框架 + 手表独立登录）

- 移除全部 GMS 依赖：`play-services-wearable`、`kotlinx-coroutines-play-services` 已从
  Version Catalog 与 app/build.gradle.kts 删除；Manifest 删除了 Wearable Listener Service
  与 `com.google.android.wearable` 共享库声明。
- 删除 `PhoneBridge` / `DataLayerListenerService`；`PhoneViewModel`、`LoginMode.PHONE_PUSH`
  已移除，登录方式改为 `DEVICE_CODE` / `WATCH_WEBVIEW`。
- 手表独立登录：新增 `ui/login/WatchWebLoginActivity`，手表 WebView 打开百度登录页，
  自动捕获 BDUSS/STOKEN 并经 TokenStore 加密保存；另有设备码与粘贴 BDUSS 两条路径。
- 「发送到手机查看」改为「下载到手表」（PreviewViewModel.download → TransferScheduler）。
- 崩溃上报由 Wearable DataClient 推送改为本地通知（filesDir/crash.txt + NotificationManager）。
- `settings.gradle.kts` 不再 include `:phone`（手机伴侣下线，目录仅存档）。
- 历史存储值 `login_mode=PHONE_PUSH` 会安全回退为 `DEVICE_CODE`。

## 项目是什么

Wear OS 手表端「百度网盘」客户端（模块 `app`，包名 com.panwear.watch）+ 手机伴侣
（模块 `phone`，包名 com.panwear.watch.phone，通过 wearApp 内嵌手表 APK）。
技术栈：Kotlin + Compose for Wear OS + Wear Material 3 + MVVM/Hilt + Retrofit/OkHttp +
kotlinx.serialization + Room/DataStore + EncryptedSharedPreferences + Coil + WorkManager +
Wearable Data Layer。详见 README.md。

## 当前进度

| 阶段 | 状态 |
| --- | --- |
| ① 工程骨架与依赖 | ✅ 双模块可编译，单测全绿 |
| ② 主题与导航 | ✅ 已实现（OLED 主题、AOD 降级、全路由） |
| ③ Api/Repository/存储 | ✅ 代码齐全；接口字段部分标 TODO: verify |
| ④ 各页面 | ✅ 10 个页面齐全（登录/主页/浏览/预览/搜索/传输/回收站/收藏最近/容量/设置） |
| ⑤ 传输模块 | ✅ 断点续传/分片/并发2/前台服务已实现，未真机验证 |
| ⑥ 测试与 README | 🔶 单测 5 个全绿（含启动冒烟）；README 与 docs/api-map.md 已有草稿 |

**手机端（腕盘伴侣 v1.1）**：已修复启动崩溃（包名与类路径不一致），在用户手机上可打开。
功能：WebView 登录捕获 BDUSS/STOKEN、加密存储、打码显示、手表连接状态、远程输入、
撤销授权、接收手表崩溃堆栈通知。

**手表端（腕盘 v1.1.0）**：已做启动加固（TokenStore 加密失败降级、Ambient 防御包裹），
但在用户手表上仍打不开。已内置「崩溃上报」：手表崩溃时自动经 DataClient 把堆栈发到
手机，手机伴侣会弹「手表端崩溃」通知——**拿到该通知里的堆栈即可精准定位**。
本地已通过 MainActivityLaunchTest 启动冒烟测试（Robolectric，Hilt+导航+Mock 全链路）。

## 新设备构建步骤

1. 解压本包；`local.properties.example` 复制为 `local.properties`，填 sdk.dir（和百度凭据）。
2. 环境要求：JDK 17、Android SDK（platforms;android-35 + build-tools;35.0.0）、
   Gradle 8.9（`./gradlew` 会自动下载，或装本地发行版）。
3. **x86_64 机器**：删除 `gradle.properties` 中的 `android.aapt2FromMavenOverride=/root/tools/aapt2` 行。
4. **aarch64 机器**（如手机 proot 环境）：
   ```bash
   apt-get install -y openjdk-17-jdk-headless unzip curl qemu-user-static
   dpkg --add-architecture amd64 && apt-get update
   apt-get install -y libc6:amd64 libstdc++6:amd64 libgcc-s1:amd64 libz1:amd64
   mkdir -p /root/tools && cp tools/aapt2 /root/tools/aapt2 && chmod +x /root/tools/aapt2
   ```
5. 构建与测试：
   ```bash
   ./gradlew :app:assembleDebug :phone:assembleDebug   # 双端 APK
   ./gradlew :app:testDebugUnitTest                    # 单元测试（含启动冒烟）
   ```
   产物在 `app/build/outputs/apk/debug/` 与 `phone/build/outputs/apk/debug/`；
   本包 `产物/` 目录里已带 2026-12-02 的最新 APK。

## 下一步计划（建议顺序）

1. 手表真机验证：安装 `产物/腕盘-watch-debug.apk`，若崩溃读手机端「手表端崩溃」通知。
2. 阶段③ 接口核实（已有线索）：网页通道 list 用 page/num 分页；OAuth refresh_token
   一次性使用（刷新后必须保存新值）；下载直链参数、分享接口以抓包为准。
3. 阶段⑥ 收尾：README 补全「如何配置 client_id 与回调、登录、合规风险」；
   对照表见 docs/api-map.md。

## 环境遗留说明

- `gradle.properties` 中 `ksp.incremental=false`：proot/aarch64 下 KSP 增量会报
  NoSuchFileException，x86_64 正常机器可删。
- Robolectric 在 aarch64 上缺 Conscrypt 原生库，测试类都加了
  `@ConscryptMode(ConscryptMode.Mode.OFF)`，勿删。
- 并行会话说明：仓库里 ②④⑤⑥ 的草稿由另一并行会话产出，本会话完成整合、
  编译修复与验证；两个会话都改过 phone 模块，最终已统一为 com.panwear.watch.phone。

## 安全提醒

- 本包不含任何登录凭证（local.properties 未打包，TokenStore 数据只存在于各设备本机）。
- BDUSS 等于账号密码：只在本机加密存储，泄露即账号失控；网页接口非官方通道，有风控/封号风险。
