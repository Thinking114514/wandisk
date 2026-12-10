# 腕盘（BaiduPan Wear）会话移交说明

## 发布与版本归档规则（重要，勿删旧版）

- 发布一律用 `tools/release.sh`（加 `--build` 则先构建）：自动把三个 ABI 包归档到
  `产物/历史版本/vX.Y.Z/`，根层只保留当前最新版。
- **历史版本保留最近 10 个**（按版本号数值排序），更早的才清理。
- 禁止手工 `rm 产物/腕盘-v*.apk` 批量删包——用户需要回档能力。
- 背景：v2.0.11~13 曾因「产物太多」一次性删干净，导致无法回档，用户明确要求以后保留 10 个版本。

生成时间：2026-12-02 · 目标：把本项目转移到另一台设备继续开发。

> **最新状态（v1.5.29 / 手机助手 v1.3.1）**：手表关于页 + 手机助手主界面均新增「开发人员」卡片（圆形头像 + ty + 开发人员标签 + QQ：3264826631），头像资源 `ty_avatar.png`（app 与 phone 模块各一份）。
> v1.5.29 Shizuku 文件访问：Wear OS 没有「所有文件访问」设置项，v1.5.28 的 `MANAGE_EXTERNAL_STORAGE` 方案在手表上无效。改用 Shizuku——依赖 `dev.rikka.shizuku:api/provider:13.1.5`、开启 AIDL、Manifest 加 `ShizukuProvider`（authority `${applicationId}.shizuku`）、移除 MANAGE_EXTERNAL_STORAGE。核心：`IFileService.aidl` + `ShizukuFileService`（运行在 shell/root 身份的 user service，纯 java.io 列目录/复制/删除/读文本，`@Keep` + proguard 保类名）+ `ShizukuManager`（单例：权限申请、绑定 UserServiceArgs 必须设 `processNameSuffix`/`tag`）、`ShizukuViewModel`。首次引导：LoginScreen 在免责声明同意后弹「文件访问权限」引导（申请/跳过，标记 `shizuku_guide_done`）；设置页加 Shizuku 状态/重试入口。FileManagerViewModel 走 Shizuku 列全盘目录；上传时若 app 读不到源文件，先由 shell 进程 `copyToAppReadable` 到应用外部目录 `.upload_stage` 再入队；长按菜单支持删除。未授权时降级为只列应用自身目录。**用新版 `newProcess` 已私有、API14 移除，故用 UserService。** 验证：merged manifest 含 ShizukuProvider、AIDL 类 R8 后保名、签名 OK。前提：手表需先装并启动 Shizuku（或 Magisk Sui 模块）。
> v1.5.27：本地下载长按菜单加「删除文件」（带确认对话框 + 路径安全校验，仅限下载目录内文件）；修复长文件名（无空格）撑破 OptionsMenu 对话框被圆形表盘裁掉——标题改 `titleSmall` + `maxLines=3` + Ellipsis。
> v1.5.28 自建文件管理器：Wear OS 无系统文件选择器，ACTION_OPEN_DOCUMENT 不可用。新增 `FileManagerScreen`/`FileManagerViewModel`（浏览手表存储、上下级导航、选文件上传到网盘根目录，风格沿用 Wear M3 + ScalingLazyColumn + EdgeBack + Lime/Sky/Coral）。Manifest 声明 `MANAGE_EXTERNAL_STORAGE`，页面内提供「授予文件访问权限」按钮跳系统设置（未授权时公共目录读不到，提示只能访问应用目录）。主页「文件管理」入口、传输页「↑ 上传文件」、本地下载页「上传文件」均跳转此页。
> v1.5.26 新增三项：①「本地下载」浏览页（`LocalFilesScreen` + `LocalFilesViewModel`，列出应用下载目录，点击经 FileProvider `content://` 弹系统应用选择器打开，长按可上传回网盘，顶部「上传文件」走 ACTION_OPEN_DOCUMENT）；② 浏览页/预览页下载后自动跳转传输队列；③ 上传 UI 入口（主页「本地下载」+ 传输页「↑ 上传文件」），底层 `enqueueUpload/runUpload` 本就完整。配套：`res/xml/file_paths.xml` + Manifest FileProvider（`${applicationId}.fileprovider`）、`DownloadPaths` 统一下载目录、修复 BrowseScreen 下载路径 bug（旧代码重复拼文件名导致下到 `/文件名/文件名`）。
> v1.5.25 修复下载闪退：Android 16/targetSDK 35 强制要求前台服务声明类型，WorkManager 的 `SystemForegroundService` 以 type=none 启动抛 `InvalidForegroundServiceTypeException` 直接崩溃（不是文件权限问题，无需 Shizuku；下载目录为 `getExternalFilesDir` 应用专属目录免权限）。修复：① `TransferNotifications.foregroundInfo()` 在 API 34+ 用三参数构造传 `FOREGROUND_SERVICE_TYPE_DATA_SYNC`；② Manifest 覆盖 `SystemForegroundService` 声明 `android:foregroundServiceType="dataSync"`（已验证合并进最终 manifest）。
> v1.5.25 修复下载闪退：Android 16/targetSDK 35 强制要求前台服务声明类型，WorkManager 的 `SystemForegroundService` 以 type=none 启动抛 `InvalidForegroundServiceTypeException` 直接崩溃（不是文件权限问题，无需 Shizuku；下载目录为 `getExternalFilesDir` 应用专属目录免权限）。修复：① `TransferNotifications.foregroundInfo()` 在 API 34+ 用三参数构造传 `FOREGROUND_SERVICE_TYPE_DATA_SYNC`；② Manifest 覆盖 `SystemForegroundService` 声明 `android:foregroundServiceType="dataSync"`（已验证合并进最终 manifest）。
> v1.5.22 修复下载：api/download 补上 bdstoken（errno=2 根因），并加 gettemplatevariable 诊断日志。
> v1.5.24 下载方案重构：api/download 的 sign 在 Cookie 通道下恒为空（gettemplatevariable 不返回 sign），errno=2 无解。改为 PCS REST 下载 `d.pcs.baidu.com/rest/2.0/pcs/file?method=download&app_id=250528&path=<urlencoded>`，直接用 BDUSS/STOKEN Cookie 鉴权、无需 sign/dlink（BaiduPCS-Go 同款通道，支持 Range 续传）。`resolveDownload` 签名 fsId→path，TransferWorker 用 task.remotePath；下载响应为 JSON 错误体时抛异常避免写坏文件。
> v1.5.23 新增：主页容量区上方「用户卡片」（圆形头像 AsyncImage + 昵称 + 会员标签，同开发者卡片样式）；uinfo 解析 netdisk_name/avatar_url 并缓存（AccountInfo 加 avatarUrl 字段）。
> v1.5.21 修复：开发者卡片 Column 加 `weight(1f)` + QQ 行 `fillMaxWidth/Ellipsis`，解决手表小屏上 QQ 号被裁成「QQ:」只剩前缀的问题。
> 下方历史记录中提到的 `DEVICE_CODE` 设备码登录**已移除**，`LoginMode`/`loginMode`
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
