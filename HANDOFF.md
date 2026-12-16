# 腕盘（BaiduPan Wear）会话移交说明

## 需求确认规则（2026-12-15 用户明确要求）

- **用户每提一个需求，先围绕该需求问几个澄清问题，等用户确认后再动手改代码/发版**，不要直接开做。
  用户原话：「以后我提一个要求你可以关于这个要求问我几个问题」。
  背景：此前开关方向、系统 Tile 风格、液态玻璃等需求多次返工，用户希望先对齐再实现。
- 提问聚焦在容易理解错、会导致返工的点：
  - **作用范围**：哪个页面/哪种场景、是否全局生效；
  - **交互与呈现**：点击还是长按、显示成什么样、要不要弹菜单；
  - **边界条件**：未登录 / 空数据 / 已存在 / 失败时怎么处理；
  - **是否保留原行为**：新增还是替换既有功能。
- 问题数量克制（一般 1～4 个）。极简单、无歧义的需求（纯文案、明确 bug）可少问或不问，
  避免为问而问拖慢节奏。确认后再实现 → 升级版本 → 出正式版。

## 发布与版本归档规则（重要，勿删旧版）

- 发布一律用 `tools/release.sh`（加 `--build` 则先构建）：自动把三个 ABI 包归档到
  `产物/历史版本/vX.Y.Z/`，根层只保留当前最新版。
- **历史版本保留最近 10 个**（按版本号数值排序），更早的才清理。
- 禁止手工 `rm 产物/腕盘-v*.apk` 批量删包——用户需要回档能力。
- **只出正式版（2026-12-13 用户明确要求）**：以后每次迭代构建完直接 `tools/release.sh` 归档为正式版，
  不再另建「vX.Y.Z测试版」目录。原因：测试包与正式版内容完全一致，重复产出只增加安装选择成本。
- 当前版本：**v2.4.55 (275)**。全量多语言切换（九语言），文案表 **547 条/语言**。
  - **法律协议全套 + 首次启动强制同意（v2.4.55，用户要求）**：① `app/src/main/assets/legal/{zh,en}/{terms,privacy,copyright,oss}.md`
    四类协议中英全文（用户服务协议 / 隐私政策 / 版权声明 / 开源协议说明）；隐私政策按现状如实写（无服务器、无统计广告崩溃 SDK、
    凭证与日志仅本机、仅连百度 API 与 GitHub）。② `ui/screens/LegalScreen.kt`（路由 `legal`）：离线阅读、四类切换、中英切换、
    网页版入口（`AppLinks.legalWebUrl(lang, doc)` → `https://github.com/Thinking114514/wandisk/blob/master/docs/legal/{zh,en}/<doc>.md`，
    GitHub 直接渲染，无需 Pages）；关于页新增「法律与协议」按钮。
    ③ 首次启动：`SettingsRepository` 新增 `legalAccepted`（键 `legal_accepted_v1`）+ `setLegalAccepted()`（同时置位 disclaimerAccepted）；
    `AuthViewModel.legalAccepted / acceptLegal()`；LoginScreen 合并弹窗（同意并继续 / 不同意并退出 / 查看协议全文），
    未同意前禁止自动跳主页与 Shizuku 引导。④ 网页版：Markdown 副本在 `docs/legal/{zh,en}/`；`tools/gen_legal_web.py` 额外生成
    自包含合并页 `docs/legal/index.html`（中英切换 + 四类协议标签）。GitHub Pages 未启用：当前细粒度 PAT 无 Pages 权限
    （POST /repos/.../pages 返回 403），需用户在仓库 Settings → Pages 手动选 master /docs 开启后，
    才能用 `https://thinking114514.github.io/wandisk/legal/`。⑤ 九语言各补 14 条界面文案。
  - **手机兼容 + 布局适配（v2.4.54，用户要求）**：① 闪退根因是 `MainActivity` 注册 `AmbientLifecycleObserver`
    依赖手表共享库 `com.google.android.wearable`，手机无此库在生命周期回调抛 `IllegalStateException: Could not find
    wearable shared library classes`（`runCatching` 兜不住异步回调）；现在 `packageManager.hasSystemFeature(FEATURE_WATCH)`
    为 true 才注册。manifest `android.hardware.type.watch` 改 `required="false"`。② 新增 `LocalIsWatch`（默认 true，手表行为不变）：
    非手表设备跳过 `ScreenShapeOnboardingDialog`；`PanGlassScaffold` 用 `WatchViewport` 把页面内容限宽 360dp 顶部居中（背景仍全屏）；
    `PanScreenScaffold` 手机模式不画手表时间/滚动条，padding 避开状态栏与手势栏；`GlassDialogSurface` 弹层内容限宽 360dp 居中；
    `RoundToast` 方屏药丸限宽 320dp；`GlassAlertDialog` 按钮居中。③ 检查更新失败改为本地化短提示，原始异常写 `Log.w`。
  - 模拟器实测：`phone34`（Android 14 手机镜像 x86_64，无 KVM 纯软件 TCG，`-wipe-data` 后首次启动约 5–10 分钟），
    `adb install -r app/build/outputs/apk/debug/app-universal-debug.apk`。
  - **开源 + 关于页开源入口（v2.4.53，用户要求）**：项目以 MIT 许可证开源（根目录 `LICENSE`、README 增加开源地址与许可说明；
    `.gitignore` 排除 `产物/`、`更新发布/`、`*.apk`，`产物/` 已从 git 索引移除，只留源码+文档）。外链集中在
    `util/AppLinks.kt`（`OPEN_SOURCE_URL = https://github.com/Thinking114514/wandisk`）。设置 → 关于页在「检查更新」下方
    新增独立按钮「开源仓库（GitHub）」（PanChip + ic_win11_globe，`openDownloadPage` 跳转，无浏览器时 RoundToast 显示地址）。
    ✅ 两个仓库已用用户授权的细粒度 PAT 建好并上线：源码 `https://github.com/Thinking114514/wandisk`（master，v2.4.54），
    更新源 `https://github.com/Thinking114514/wandisk-update`（Release v2.4.54 含 update.json + 3 个 APK）。
    实测 `releases/latest/download/update.json` 返回 200、清单内 APK 链接可下载。
  - **所有二级弹层适配自定义背景 + 液态玻璃（v2.4.52，用户要求）**：新增 `ui/components/GlassDialog.kt`——
    `GlassDialogSurface { content }` 是弹层统一背景容器（`PanBackgroundCanvas` 整屏铺 `LocalBgSpec` 背景图 +
    `rememberLayerBackdrop` 录层通过 `LocalLiquidBackdrop` 下发，弹层内玻璃可采样背景；背景图始终显示，
    玻璃跟随液态玻璃开关/性能档位）；`GlassAlertDialog(...)` 替代原生 `AlertDialog`（title/text/confirmButton/
    dismissButton，内部 Dialog + GlassDialogSurface + ScalingLazyColumn）。
    - Wear `Dialog` 的 content 外层自带 `matchParentSize().background(colorScheme.background)` 黑底，
      必须在 content 最外层包 `GlassDialogSurface` 盖住它，否则弹层仍是纯黑。
    - 已改：OptionsMenu 本体（5 处调用全受益）、ScreenShapeOnboardingDialog、DirectoryPickerDialog、
      Browse 的 ShareDialog / 分享结果（RoundToastCard 玻璃化）、Settings 的更新提示/支持开发图/群二维码、
      Login 两处、Browse/FileManager/LocalFiles/Trash/ShareManage 的 AlertDialog（统一改 `GlassAlertDialog`）。
    - 弹层内 `Card` 需 `rememberControlGlass(shape, solid=表面色)` + `Card(colors=transparent)`；`JellyButton`
      （Button 别名）自带玻璃，提供 backdrop 即自动生效。以后新增弹层请沿用 `GlassDialogSurface`。
  - **应用内自动更新已启用（v2.4.51）**：`data/remote/UpdateChecker.kt` 的 `MANIFEST_URL` =
    `https://github.com/Thinking114514/wandisk-update/releases/latest/download/update.json`。
    **以后每次发版**：在 GitHub 仓库 `Thinking114514/wandisk-update` 建/更新一个 Release（tag 用最新版本号），
    上传 4 个附件且文件名固定为 `update.json` / `wandisk-universal.apk` / `wandisk-arm64-v8a.apk` /
    `wandisk-armeabi-v7a.apk`，并把该 Release 设为 latest。因为用 `latest/download` 固定路径，
    客户端无需改代码。**务必保持这 4 个文件名不变**，否则 update.json 里的 url 会失效。
    - 本地清单模板在 `/workspace/更新发布/update.json`（versionCode/versionName/notes/url/minVersionCode）。
      `url` 目前指向 `.../latest/download/wandisk-universal.apk`；`minVersionCode=0` 表示不强制。
    - GitHub token 是细粒度、无建仓库权限，助手无法自动建仓库/传附件；建仓库与上传需用户在网页操作。
    - Wear OS 上「立即下载」只是 ACTION_VIEW 打开 url（浏览器下载），手表一般无法直接装 APK，
      真正安装仍需配对手机侧载；应用内更新定位为「提醒 + 下载入口」。
    - **首次建库上传步骤（网页操作）**：① <https://github.com/new> 新建仓库 `wandisk-update`，选 Public、
      不要勾初始化 README；② 仓库右侧 Releases → Create a new release，Tag 用最新版本号（如 v2.4.51）；
      ③ 把 `/workspace/更新发布/GitHub上传包/` 里的 4 个文件全拖进附件区，Publish release（默认即 latest）。
      上传包由 release 后整理，APK 已改成固定英文名，避免中文在 URL 里的编码问题。
  - **液态玻璃性能档位（v2.4.50 用户要求，降低功耗）**：三档 `full`/`balanced`/`power`，
    存 `SettingsRepository.glassPerfTier`（另有 `glassPerfTierChosen` 标记是否已选过）。
    - 全局 Snapshot 状态 `LiquidGlass.kt` 的 `glassPerfTier`，MainActivity 冷启动 / 改档时
      `LaunchedEffect(settings?.glassPerfTier)` 同步；配套 `glassRefractionEnabled()`（均衡/省电关
      AGSL lens/arcLens）与 `glassBlurEnabled()`（省电再关 blur）。**同 glassBlurScale 用 Snapshot
      而非 CompositionLocal**——设置页改档即时生效、无需参数透传。
    - 所有玻璃效果块（LiquidGlass 的 `rememberGlassSurface`、GlassChrome 三处、RoundToast 两处）
      在组合期读这两个开关到局部 val，再在 `effects` lambda 里 `if (refractionOn) lens/arcLens`、
      `if (blurOn) blur`。增 vibrancy/高光各档保留。**新增玻璃效果时必须同样按档位包裹**。
    - UI：设置页「液态玻璃」开关首次从关→开且 `!glassPerfTierChosen` 时弹 `OptionsMenu` 选档
      （`showTierMenu`），选过写 `setGlassPerfTier` 并置 chosen=true 不再自动弹；另有「性能档位：{0}」
      项可随时重选。档位显示名用 `tierLabel()`。
  - **「打开分享」页文件点按弹菜单（v2.4.49 用户要求加转存）**：`ShareOpenScreen` 里目录仍直接进，
    文件点按改为 `actionFile` 状态 → `OptionsMenu`「下载到手表 / 转存到网盘」。转存走
    `ShareOpenViewModel.transfer()`：先查 `tokenStore.session` 是否 Anonymous（未登录提示
    「转存需要先登录网盘账号」，不发请求），再调 `BaiduShareGuestApi.transferToNetdisk()`。
    - **转存 API 结构**（`BaiduShareGuestApi.kt`）：`transferCore()` 是共用核心（拿 bdstoken →
      建 `/来自分享` 目录 → `share/transfer` 转存 → errno=2 时定位或时间戳子目录兜底），返回网盘
      fs_id。两条入口：① `transferFallback()`（原 9019 下载风控降级，再经 `dlinkOfTransferred()`
      拿 dlink，行为不变）；② `transferToNetdisk()`（用户主动转存，只转存不换 dlink，返回
      `/来自分享`）。**不要**把转存逻辑写死在下载链路里，否则下载降级会回归。
    - 转存是账号级操作依赖 BDUSS/STOKEN cookie，`transferToNetdisk` 开头 `seedAccountCookies()`。
  - **背景图文件每次导入都用唯一文件名**：`BackgroundImageStore` 不再固定写 `bg.jpg`，改为
    `bg_<时间戳>.jpg` 并在成功后删旧文件；`rememberBgImage` 按 path 作为 key 缓存位图，若复用同名文件
    换图后 path 不变会一直显示旧图（2026-12-14 用户反馈）。不要把文件名改回固定名；`delete()` 会清空
    `files/background/` 下全部文件。
  - **分段开关 `SplitToggleChip` 的方向固定为「左开右关」，不要再改成右开**：`checked=true`
    （开）时亮块贴**左**（`dragX=0f`）、压在「开」上，`false`（关）贴右（`halfPx`、压在「关」上）；
    `onTap` 用 `pos.x < halfPx` 判开、拖动落位用 `dragX < halfPx/2` 判开。v2.4.37 曾按「系统 Switch
    右为开」改成左关右开，用户明确要求改回左开右关（2026-12-14）。改方向时上面 6 处（dragX 初值、
    LaunchedEffect 同步、SegLabel 顺序、onTap、onDragStarted、onDragStopped）必须同时改，只改一半会
    出现「开却显示在关上」的错位。
    - ⚠️ **用户反馈的「开关反了」其实不是开关方向问题，是玻璃显现值卡死**（见下条）：开关显示「开」
      但界面永远实心、显示「关」反而是玻璃，看起来就像是判定取反。v2.4.37/2.4.38 两次去改
      `SplitToggleChip` 的顺序都治错了病。**再遇到「开关反了」，先查 `LocalGlassAmount` 有没有真的跟着
      动画走，不要动开关方向。**
  - **液态玻璃开关有平滑过渡动效（2026-12-14 用户要求）**：`glassAmount`(0..1) 用
    **CompositionLocal `LocalGlassAmount`** 下发，MainActivity 用
    `animateFloatAsState(spring, dampingRatio=0.92)` 把开关布尔驱动成 0/1 后
    `LocalGlassAmount provides glassAnim`。`rememberGlassSurface` / `rememberControlGlass` 不再在
    「实心底 / drawBackdrop」两布尔路径间硬切，而是按 amount 连续缩放 blur/lens 强度、把实心底以
    `(1-amount)` alpha 盖在采样层上、高光 alpha 随 amount，实现实心↔玻璃 crossfade。
    `blur(0)` / `lens(amount=0)` 库内部安全跳过，不会出错。
    - **⚠️ 绝不能退回「全局 mutableFloatStateOf + SideEffect 写入」**（v2.4.36~v2.4.38 的写法）：
      `SideEffect { glassAmount.floatValue = glassAnim }` 里对动画值的读取发生在 apply 阶段，不算
      组合期依赖 → 动画推进时那个作用域不会重组 → SideEffect 不再重跑 → 全局值卡在动画第一帧（≈0）
      → 开关显示「开」但界面永远实心（截图像素实测轨道恒为 `SurfaceHigh (36,36,36)`）、显示「关」
      反而玻璃，用户原话「开的时候是关、关的时候是开，判定反了」（v2.4.39 已修）。用 CompositionLocal
      时 `glassAnim` 在组合期被读取，每帧正常重组且只失效 `LocalGlassAmount` 的读者。
    - **关键约束：只调制强度/透明度，绝不改 drawBackdrop 的形状、采样源、图层作用域**——
      历史黑块/崩溃都是动这些引起的。`PanGlassScaffold.enabled` 改为
      `supported && (开关 || LocalGlassAmount.current>0)`，让关闭动画期间采样层保留，淡到 0 才销毁，
      避免闪断。
    - 滚动条 / RoundToast 仍用 `LocalLiquidGlass.current` 布尔判断（结构不同、切换时不在屏上），
      不参与连续淡化，不要为它们引入采样层混合。
  - **系统 Tile M3E 风格 + 头像/容量/最近文件（v2.4.47 真凶修复，用户明确要求）**：
    布局构建全部抽到 `tile/TileLayoutBuilder.kt`（object），`PanTileService` 只做快照注入、
    资源协商、三级降级与日志。`buildTileSafe`：① `buildM3e`（`materialScopeWithResources` +
    `primaryLayout` + `card` + M3E `text`/`textButton`，头像+容量+最近文件）；② `buildFullCard`
    （基础 API 完整卡片）；③ `buildFallback`（纯文字兜底）。**不要**退回「只走基础 API 绕开 M3E」。
    - ⚠️ **v2.4.46 退化成纯文字的真正根因**：protolayout 1.4.2 的
      `Image.Builder.setImageResource` 强制要求 builder 由 `Image.Builder(ProtoLayoutScope)` 构造，
      无参 `Image.Builder()` 直接抛 `IllegalStateException: ...needs to be called with constructor that
      accepts ProtoLayoutScope`。头像一构建就抛 → 一级/二级全崩 → 只剩纯文字。此前反复改 Arc/M3E
      都没对症就是因为这个。现在每次构建新建 `ProtoLayoutScope()`，用 `Image.Builder(scope)`，
      并 `materialScopeWithResources(context, scope, deviceParams, false) {...}`（普通 `materialScope`
      没有 scope，用不了）。**再遇到卡片退化纯文字，先看这个构造方式有没有被改回去。**
    - **图片资源协商**：`setImageResource` 会把图片注册进 scope，tile 用非空 `resourcesVersion`
      （`v<递增计数>`）；`PanTileService` 用 `resourcesCache: ConcurrentHashMap<version, Resources>` 存
      `protoScope.collectResources()`（最多留 8 个），实现 `onTileResourcesRequest(request)` 按
      `request.version` 回传 `idToImageMapping`。兜底无图片走空版本，不缓存。
    - ⚠️ **绝不用 Arc**：ProtoLayout 规定 Arc 只能作 layout 根的直接子元素，嵌进 Box/Column 在
      序列化时抛异常。容量进度条用纯 Box+Background 横向条（轨道暗+填充亮）。v2.4.46 把 Arc 包
      40dp Box 里是第二隐患。所有 Background 必须 `setColor`（只设 corner 不设 color 部分固件抛）。
    - **防降级测试**：`app/src/test/.../TileLayoutBuilderTest.kt` 用 Robolectric 逐层构建 + 反射调用
      `toLayoutElementProto()` 强制序列化，断言头像资源已注册。改 Tile 布局后必须跑
      `./gradlew :app:testDebugUnitTest --tests '*TileLayoutBuilderTest'`，通过才可发版。
    - 每级降级异常写入 `filesDir/tile_error.txt`，已纳入设置页诊断日志与「清除日志」。真机若又降级，
      先让用户回传日志按堆栈定位，别盲改。
    - **卡片不显示底部「打开腕盘」按钮（v2.4.48 用户要求）**：`buildM3e` 的 `primaryLayout`
      只保留 `titleSlot` + `mainSlot`，删掉了原 `bottomSlot` 里的 M3E `textButton`。用户明确不要那个
      紫色按钮。卡片本体（card 的 `onClick = openClick`）仍可点击打开腕盘，不要再单独加按钮。
    - 最近打开的文件：`LibraryRepository` 在 recordRecent/remove/clear 后调 `syncRecentsToTile()`，
      把前 3 个文件名写入 `TileSnapshotStore.saveRecents()`（SharedPreferences，U+0001 分隔）。
  - **系统 Tile 用纯 protolayout 基础 API，不走 M3E 主布局（v2.4.45）**：`PanTileService` 的
    `buildTileSafe` 现在始终调用 `buildFullCard`——手工搭的圆形头像+昵称+VIP+容量进度环+
    已用/总量 + 圆角卡片底。**不要**改回 `materialScope`/`primaryLayout`/`card`/`avatarImage`/
    `circularProgressIndicator`：这些在用户的三星 One UI Watch（Android 16）上抛异常，会让卡片
    降级成纯文字（无头像、无容量环），用户 2026-12-15 明确反馈「和要求不一样」。任何新增元素都用
    `LayoutElementBuilders` 基础类，颜色字面量记得 `.toInt()`。头像走 `safeAvatarElement` 包 try。
  - **顶层时间走全局镜像 + 采整页层（v2.4.44）**：`timeText` slot 由最外层 `AppScaffold` 在
    `NavHost` 之外绘制，**拿不到页面的 `LocalLiquidBackdrop`（恒 null）**，所以必须走全局镜像。
    `PanGlassScaffold` 同时镜像两份：`CurrentPageBackdrop`（整页层：背景+列表内容）与
    `CurrentPagePureBackdrop`（纯背景层）。`GlassTimeText` 采**整页层** `CurrentPageBackdrop`
    （纯背景镜像仅兜底），这样玻璃带能折射到列表文字/卡片，而不只是氛围背景——与 RoundToast 同源。
    **关键区别**：时间画在 `AppScaffold` 层、在 `PanGlassScaffold` 录层范围之外，采整页层**不会**
    自采样；只有画在 content 内的组件（滚动条）才绝不能采整页层。保持 `fillMaxSize`、不加 Crossfade
    （v2.4.33 黑块真凶），就不要退回纯背景层——那会退化成「只折射背景」。
  - **滚动指示器关闭态还原原生**：液态玻璃关闭时 `GlassScrollIndicator` 直接返回原生
    `ScrollIndicator(state)` 默认外观，不自绘轨道、不自定义颜色；开启态才画玻璃弧带。
  - **顶部时间：原生样式 + 可选液态玻璃背景（2026-12-14 用户最终要求，v2.4.42 起）**：
    `GlassTimeText` 已放回 `ScreenScaffold` 的 `timeText` slot，恢复原生滚动显隐；时间文字
    始终由原生 `TimeText`（CurvedLayout）绘制，保证顶部居中、字头朝外、方向正确（不要自绘
    `drawTextOnPath`，v2.4.30 曾把字画倒）。
    - 液态玻璃关闭：`TimeText()` 原生底色，完全原生。
    - 液态玻璃开启：`TimeText(backgroundColor = Color.Transparent)` + 背后画一条采样
      `LocalLiquidBackdrop` 的玻璃弧带（`arcBandShape` + `vibrancy/blur/arcLens`），**只有背景
      变玻璃，文字仍是原生样式**。几何：bandW=18dp、inset=4dp、
      centerR=screenPx/2-inset-bandW/2、sweep=34°、起始角 -107°；这些值对齐原生文字弧，
      不要改回 v2.4.33 的 `inset≈0.026w`。
    - 分层：时间在 `AppScaffold` 层采整页层 `CurrentPageBackdrop`（能折射列表内容）；绝不叠加
      `Crossfade`（曾导致圆屏顶部纯黑块 `(9,9,11)`）。滚动条在 content 内，仍只能采 `LocalLiquidBackdrop`。
  - **⚠️ 页面内玻璃组件绝不能采样 `CurrentPageBackdrop`（整页层）**：`PanGlassScaffold` 里
    `toastBackdrop` 用 `layerBackdrop` 录的是「背景 + content 全部内容」。画在 `ScreenScaffold`
    内部（即 content 里）的玻璃组件若 `drawBackdrop(backdrop = CurrentPageBackdrop.value)`，
    等于让自己采样包含自己的图层 → 递归录层 → 一进页面就闪退（v2.4.30 的
    `GlassScrollIndicator` 就是这么崩的）。分层规则：`ScreenScaffold` content 内玻璃组件
    （scrollIndicator）**只能**用 `LocalLiquidBackdrop.current`（只录背景、不含 content 的层）；
    只有画在 `PanGlassScaffold` 之外的根层组件（RoundToast、GlassTimeText）才能用全局
    `CurrentPageBackdrop`。顶部时间自 v2.4.44 起采整页层以折射列表内容（它在 AppScaffold 层、录层外，安全）。
  - **底部弧形提示（RoundToast）适配液态玻璃要点**：toast 挂在 `MainActivity` 根层，
    **不在** 页面 `PanGlassScaffold` 的 `LocalLiquidBackdrop` 作用域内，拿不到背景图层做折射。
    因此 `CurvedRoundToast` 里用「玻璃观感」而非真折射：`LocalLiquidGlass.current &&
    liquidGlassSupported` 时，弧带填半透明 `0xFF0C0F13` @46%、描边白 34%、外缘再压一道
    白 26% 细高光（半径 `bandCenterR + bandH*0.30`，粗 `bandH*0.16`）。尺寸口径：带厚 `0.092w`、
    基准字号 `0.056w`、下限 `0.046w`。**不要**给弧带用整圆的 `verticalGradient` 做高光——
    弧带只在圆底一小段，垂直渐变在那里几乎取到透明端，高光整条看不见。
  - **底部提示用 Kyant0 真玻璃，不要手工模拟**：v2.4.25/26 用「白描边 + 半透明黑 + 白高光」
    叠出假玻璃，白透上来发灰泛白（用户反馈）。v2.4.27 起改走库：`PanGlassScaffold` 创建 backdrop
    后同步到全局 `CurrentPageBackdrop`（`LiquidGlass.kt`，`SideEffect` 写入、`DisposableEffect`
    销毁清空；关玻璃分支也清空），根层 `RoundToastHost` 借它 `drawBackdrop` 采样真实背景。
    - **务必 `highlight = null, shadow = null`**：库默认白色高光描边正是泛白元凶。
    - `onDrawSurface` 只画极淡深色 `Color(0x2B0C0F13)`（黑 17%），保证白字可读，别再叠白边。
    - **圆屏弧带不能用 `lens`**：Kyant0 的 `lens()` 只支持 `RoundedCornerShape`/`CornerBasedShape`，
      对自定义 Shape 会抛 `UnsupportedOperationException`。弧带用 `vibrancy() + blur()` 即可；
      弧带 Shape 由 `Paint.getFillPath`（圆头描边弧 → 填充路径）+ `GenericShape.addPath` 构造，
      与沿弧文字共用同一套几何（从 `BoxWithConstraints` 的 px 尺寸算）。
    - 方屏直条是圆角矩形，可用完整 `lens(14dp, 26dp) + blur + vibrancy`。
    - blur 半径读 `glassBlurScale.floatValue`（Snapshot），继续跟随设置里「玻璃模糊」滑块。
  - **滑动删除项不能再套 Material3 的 SwipeToDismissBox**：它会在内容层底下垫一层 scrim，
    颜色是 `colorScheme.background`（本项目纯黑），scrim 铺满整个内容槽，卡片圆角 + 内缩后
    四周会漏出一圈直角黑框。`SwipeToDismissItem` 已改用 `androidx.wear.compose.foundation.
    BasicSwipeToDismissBox` + `CompositionLocalProvider(LocalSwipeToDismiss{Background,Content}
    ScrimColor provides Color.Transparent)`；列表的内边距要加在 `SwipeToDismissItem` 的 modifier 上，
    不要加在卡片上，否则 scrim 又比卡片宽 6dp。
  - **玻璃不要投影**：`rememberGlassSurface` 调 `drawBackdrop` 时传 `shadow = null`。
    库默认给每块玻璃盖一圈 24dp 黑投影，列表里几张玻璃卡一叠，卡片缝隙会被糊成横贯屏幕的纯黑条
    （v2.4.22 修的就是这个）。深色背景 + 氛围光不需要投影，层次交给高光与折射。
  - **玻璃要有「厚度」**：`onDrawSurface` 里除 6% 白平铺外，再叠顶面窄高光（白 10%→0）
    和底边内暗边（黑 14%，只占下方 22%）。缺了这两道，浅色壁纸背后玻璃卡会和背景亮度相等、
    边界整块消失（v2.4.23 修的就是这个）。两道渐变明暗互相抵消，不会把画面压暗。
  - **整理页展开必须带动画**：`TileEditorCard` 的展开区包在 `AnimatedVisibility`
    （`expandVertically` spring + `fadeIn`，收起 `shrinkVertically` + `fadeOut`），
    箭头用同一个 chevron 旋转 180°；展开状态由 `HomeEditorScreen` 的 `expandedId` 持有（互斥），
    并在展开后 `animateScrollToItem` 把该卡滚到中央。
  - **胶囊控件高度不能写死 32dp**：开关/分段滑块用 `rememberCompactChipHeight()`（按 labelMedium
    行高算，最小 32dp）。系统字体放大后固定高度会把字形裁掉一半。
  - **分段标签要能缩字号**：英文标签（Landscape/Portrait/Capsule/Square）比中文长得多，
    `SegLabel` 按 `onTextLayout` 的 `didOverflowWidth` 逐级降字号（最小 9sp），否则会被省略号砍断。
  - 文案机制：`ui/i18n/Localize.kt`，**中文原文即 key**，`tx("中文", vararg args)` 取值，
    参数用 `{0}`/`{1}` 占位；表里查不到自动回退中文，漏翻不会崩。
    `currentLanguage` 是 `mutableStateOf`，Composable 里调用 `tx()` 会自动重组。
  - 语言清单：`ui/i18n/AppLang.kt`（ZH_HANS / ZH_HANT / EN / JA / KO / ES / PT / RU / AR，`grid = entries`）。
  - 词表：`ui/i18n/StrEn.kt` 等 8 份 `Map<String, String>`（含 `StrRu.kt` 俄语表，v2.4.41 替换原意大利语），**每份 520 条**（按 key 排序，
    新增条目直接插到对应位置即可）。校验脚本判据：代码里 `tx("...")` 的唯一 key 516 条
    → `缺 0 / 多 4 / 重复 0`，那 4 条是主页动态文案（`tx(tile.label)`，运行时才知 key）。
  - 动态文案：`data/model/HomeLayout.kt` 里卡片的 `label`/`subtitle` **保留中文原文**，
    在渲染处 `tx(tile.label)`；这样用户自定义的快捷方式文件名（不在表里）会原样返回，不会被翻坏。
  - 落库：`SettingsRepository.language`（默认 `zh-CN`）→ `SettingsUiState.language` →
    `MainActivity` 里 `LaunchedEffect(settings?.language) { setUiLanguage(AppLang.of(...)) }`。
  - 选择器：设置页「语言」分组，`ui/components/LanguageGridPicker.kt` 九宫格（3×3 一块亮块
    自由二维拖动、松手吸附、**必须长按亮块本身**才拖得动、按下反馈只认亮块落点；
    整块底在亮块之下，液态玻璃开启时为玻璃、关闭时为不透明实心）。
  - 已接入层：`ui/**`、`ViewModels`、`BaiduErrorMapper`、`BaiduPanApi`/`BaiduShareGuestApi` 的
    **用户可见异常**、`TransferWorker` 的失败原因、通知渠道与崩溃通知。
  - 仍为中文（仅日志/诊断，不影响界面）：`apiLog.append(...)`、`ShizukuManager` 的 diag 日志、
    `SettingsScreen.probeWebView` 写出的诊断报告、`TransferWorker` 的进度日志。
  - 阿拉伯语只做文本翻译，未做 `LocalLayoutDirection` 镜像（九宫格用绝对坐标，镜像会错位）。
- 应用内「检查更新」（`data/remote/UpdateChecker.kt`）：改 `MANIFEST_URL` 即可接入静态 update.json；
  设置页静默检查（6 小时节流）+ 关于页手动检查。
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
