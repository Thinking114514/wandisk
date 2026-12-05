# 真机环境备忘（SM-L3150）

> 用户主力测试机：三星 Galaxy Watch7 44mm LTE（SM-L3150，Exynos W1000，Android 16 / API 36，Wear OS）。
> 以下是真机实测得出的硬性结论，后续构建与发版**务必遵守**。

## 体验模式（Mock 演示数据）已移除（2026-12-05 v1.5.18）

- 用户要求「删体验模式、演示内容全删、改成不登录继续」。已彻底删除 `MockPanRepository`、
  `PanRepositoryRouter`、`useMock` 设置项、`TransferWorker.runSimulation` 模拟传输、
  `MockPanRepositoryTest`；DI 改为直接 `@Binds RemotePanRepository : PanRepository`。
- 「不登录继续」= 登录页按钮直接 `onBack()` 进主页，**不改登录态、不注入任何假数据**：
  `HomeViewModel.refresh()` 未登录时不发网络请求、主页显示「未登录」引导，各功能页
  访问时由 `RemotePanRepository.withCookie` 给出「请先粘贴 BDUSS/STOKEN 登录」提示。
- 旧版体验模式曾把演示文件写入 Room `file_index` 缓存（网络失败会回退显示，历史上反复
  造成「浏览模式仍显示体验数据」）。v1.5.18 在 `PanWearApplication` 首次启动时用
  `demo_cache_purged_v1` 标记**一次性清空**索引缓存，升级后不再出现残留演示文件。

## GeckoView 已移除（2026-12-05 v1.5.15）

- v1.5.10~v1.5.13 连续 4 版省内存优化（关 Fission、关扩展进程、18 项 pref、largeHeap、
  crashHandler 独立进程）后，真机日志仍是**启动后 ~16.2s（16154/16233ms）进程终止**，
  崩溃前后无 `onFirstContentfulPaint`/`onCrash`/`onKill`/`[GECKO-CRASH]` 任何回调，
  `crash.txt` 为空 → 整个进程被系统 LMK SIGKILL（OOM）。**32 位小内存手表加载
  wappass 登录页必然 OOM，代码层无法根治。**
- v1.5.15 彻底移除 GeckoView（含 Mozilla Maven、内置 WebExtension、crash 服务），
  APK 从 81MB 回到 **3.9MB**。`WatchWebLoginActivity` 只依赖系统 WebView；
  固件缺失组件时页面直接引导「粘贴 BDUSS / STOKEN」。
- 「外部浏览器抓 Cookie」不可行：Cookie 沙箱隔离 + BDUSS HttpOnly，第三方 App 无 API。
- 恢复网页登录的唯一路径：给手表**侧载官方 WebView Provider APK**（需与固件
  `config_webview_packages.xml` 白名单包名一致、可能要求系统签名、必须 arm32 变体）。
- **2026-12-05 补充（可行性调研）**：Wear OS 官方不支持 WebView（`getCurrentWebViewPackage()`
  在 Wear OS 恒返回 null，framework 可能整个裁掉 webkit API）；XDA 上 Galaxy Watch 用户实测侧载
  `com.google.android.webview` 后「浏览器能用，但其他应用 `new WebView()` 仍失败」，其 dump 的白名单
  包名是 `com.android.webview`（AOSP）——上次失败可能是包名不匹配。**成功率不高，真机自检才能定论。**
  - 试验用单文件 standalone WebView（自带内核、免 Trichrome 三件套）：
    `https://github.com/JonaNorman/WebViewPackage` → android tag（包名 `com.android.webview`）/
    google tag，选 `..._min26_arm32.apk`，约 86MB。
  - 判定方式：v1.5.15 设置 → 关于 → **WebView 环境自检**（`probeWebView()`，探测当前实现 +
    已装候选包 + 能否 `new WebView()`）。装 APK 前后各测一次即可定论。
  - 完整步骤见 `/workspace/产物/WebView侧载试验指南.md`。
  - 沙箱网络到 GitHub/ghproxy 仅 ~20KB/s，86MB 未代下，由用户本地下载。
- 主力登录方式定为「粘贴 BDUSS + STOKEN」，配套手机端「腕盘 · 登录助手」（phone 模块，
  手机 WebView 登录 → 抓 BDUSS/STOKEN → 复制完整 Cookie，1.4MB，无 GMS 依赖）。

## 交互与会员状态修复（2026-12-05 v1.5.17）

- **浏览页首屏必显「此目录为空」，需手动刷新才有内容**：根因是 `BrowseUiState` 初始
  `path="/"` 且 `isLoading=false`，而从主页「浏览文件」传入的 path 恰好也是 `/`，
  `LaunchedEffect` 里 `state.path != path` 为 false → 首次完全不发请求，直接落到空态分支。
  修复：初始 `path=""` 哨兵 + `isLoading=true`，Screen 无条件触发 `open(path)`，
  ViewModel 用 `loadedPath` 做幂等（避免重组重复请求），`refresh()`/`setSort()` 强制重载。
  **教训：状态机初始值不要与真实入参撞车。**
- **主页会员状态恒为「会员状态未知」（红色 Coral）**：三重原因——
  ①主页读的是 `QuotaInfo.vipLevel`，但 `quota()` 构造时从未设置该字段（默认 UNKNOWN）；
  ②真正解析会员的 `account()` 走 `api/membership/user`，在网页 Cookie 通道实测 404，异常被吞掉；
  ③`account()` 结果存在 `state.account`，主页却没用。
  修复：改用网页端 **`rest/2.0/xpan/nas?method=uinfo`**（Cookie 通道可用，返回
  `vip_type`: 0普通/1会员/2超会，项目里 `NasDto` 早已为此定义却从未接上）为主接口，
  降级 `rest/2.0/membership/user?method=query`；结果按 BDUSS 前缀缓存、切换账号自动失效。
  `HomeViewModel.refresh()` 拆成「容量快速刷首屏 + 会员等级异步补充回填」，
  探测走**不重试、5s 超时**的轻量通道，绕开 `execute()` 的 3 次重试与全局节流锁，
  不拖慢首屏。会员配色改为 SVIP/VIP=Lime、普通/未获取=中性灰（不再一律红色像报错）。
  - 若真机仍显示「会员未获取」，导出 `api_log.txt` 看 `vip`/`uinfo` 行即可定位是哪个接口不通。

## ABI（2026-12-04 实测确认）

- **手表固件实际使用 32 位 `armeabi-v7a` 用户空间**——用户确认 `腕盘-watch-standalone-v1.5.10-armv7.apk`（versionCode 42）安装成功。
- 只含 `arm64-v8a` 的 APK 会在安装时报「应用未安装：应用与您的手机不兼容」（v1.5.9 的教训，即 `INSTALL_FAILED_NO_MATCHING_ABIS`）。
- 因此：
  - **分发默认用 `armeabi-v7a` 包**（或含两种 ABI 的通用包）；
  - `splits.abi` 配置保留在 `app/build.gradle.kts`，产物命名规则：
    - `腕盘-watch-standalone-vX.Y.Z-armv7.apk`（首选）
    - `腕盘-watch-standalone-vX.Y.Z-arm64.apk`（备用）
    - `腕盘-watch-standalone-vX.Y.Z.apk`（universal 通用包，289MB，仅在用户不在意体积时用）

## WebView（固件缺失）

- 该固件**不内置 Android System WebView**，任何 `new WebView()` 都抛 `UnsupportedOperationException`。
- 网页登录靠 v1.5.9 引入的 **GeckoView 140 ESR**（`org.mozilla.geckoview:geckoview:140.0.20250707120347`）：
  - 双引擎策略：先试系统 WebView，失败自动降级 GeckoView（见 `WatchWebLoginActivity.startGecko()`）；
  - HttpOnly 的 BDUSS 由内置 WebExtension（`assets/mozilla_extensions/panwear-login/`，cookies 权限）
    经 `browser.runtime` 消息通道回传捕获；
  - GeckoView AAR 285MB（全 ABI），armv7 原生库约 121MB；`.so` 以压缩方式打包
    （`jniLibs.useLegacyPackaging = true`）。

## GeckoView 结论（2026-12-04 v1.5.13 日志坐实：不可行）

- v1.5.10~v1.5.13 连续 4 版省内存优化（关 Fission、关扩展进程、18 项 pref、largeHeap、
  crashHandler 独立进程）后，真机日志仍是**启动后 ~16.2s（16154/16233ms）进程终止**。
- 关键判定证据：崩溃前后**没有任何** `onFirstContentfulPaint` / `onCrash` / `onKill` /
  `[GECKO-CRASH]` 回调，`crash.txt` / `api_log.txt` 为空 → 不是 native SIGSEGV，是
  **整个进程被系统 LMK（低内存杀手）SIGKILL**（LMK 不给 Java 层任何回调）。
- 结论：32 位小内存手表加载百度 wappass 登录页必然触发 OOM，GeckoView 在此机**无法根治**，
  代码层已到极限。后续勿再重复调 pref 死磕。
- `Only one GeckoRuntime instance is allowed` 是次生现象：进程被杀后立刻重启，native 单例
  槽位未释放，create() 撞车；已在 v1.5.14 用 getDefault 重试缓解。
- v1.5.14 措施：① 连续 2 次非正常退出触发**熔断**，不再自动重启，引导改用「粘贴 BDUSS /
  STOKEN」登录（已验证可用），打破崩溃死循环；② 启动时写**内存快照**日志坐实 OOM。
- **主力登录方式定为「粘贴 BDUSS + STOKEN」**（轻量、秒开、稳定）；Gecko 网页登录仅保留为
  可选尝试，默认熔断。

## 传输与安装

- 手表端文件卡片查看/下载器对大文件会一次性申请 128MB 缓冲，83MB 的 APK 会触发
  `Failed to allocate a 134217744 byte allocation`——用户自行处理传输（不受此限制）。
- 首选安装方式：armv7 分包直接在手表端 Package Installer 安装。

## 其他真机行为记录

- `api/membership/user` 在网页 Cookie 通道恒 404（仅 OAuth 通道存在），account 信息已做降级。
- 网页通道 `api/list` 曾报 `errno=-6`：粘贴登录**必须带 STOKEN**（仅 BDUSS 会被列表接口拒绝）。
- WorkManager 的 `setMaxSchedulerLimit` 不得低于 20（低于会崩溃，已移除该配置）。
