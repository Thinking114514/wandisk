# 腕盘（BaiduPanWear）—— Wear OS 百度网盘客户端

> **开源仓库**：<https://github.com/Thinking114514/wandisk> · **许可证**：[MIT](LICENSE)

一个可直接编译运行的 Wear OS 3+（minSdk 30 / targetSdk 35）百度网盘应用。数据来自
`pan.baidu.com` / `openapi.baidu.com` 的 Web 接口；UI 全部使用 Jetpack Compose +
Wear Material 3 **Expressive（M3E）**。需粘贴 BDUSS/STOKEN 登录查看真实网盘；也可「不登录继续」仅浏览界面（不含演示数据）。

> 仅供个人学习与技术交流。百度网盘协议属逆向/非官方接口，随时可能失效；请勿用于商业、爬取或绕过风控。
> 登录凭证等同于账号控制权，务必妥善保管。

## 零 Google 框架依赖
- 不引入 `com.google.android.gms:*`（含 play-services-wearable / Wearable Data Layer），
  不依赖 `com.google.android.wearable` 共享库，可在无 GMS 的 Wear OS / 类 Wear 手表上独立运行。
- UI 与架构层仅使用 AndroidX + Wear Compose + Hilt + OkHttp/Retrofit，均为 JVM/AndroidX 组件。
- 登录完全在手表上完成，不再需要手机伴侣 App（phone 模块已移出构建，代码仅存档）。

## 技术栈
- Kotlin 2.0.21 + Gradle Kotlin DSL + Version Catalog；单 Activity + Compose Navigation。
- UI：`androidx.wear.compose:compose-foundation` + `compose-material3`（1.5.0-beta01，M3E）。
- 架构：MVVM + 单向数据流 + Repository；Hilt 依赖注入；Room + DataStore；EncryptedSharedPreferences 加密凭证。
- 网络：OkHttp + Retrofit + kotlinx.serialization；协程 + Flow；Coil 图片；WorkManager 后台传输。

## 目录结构
```
app/src/main/kotlin/com/panwear/watch/
  data/model         领域模型
  data/local         Room / DataStore / 加密 TokenStore
  data/remote        BaiduPanApi（接口收敛层）、DTO、错误码映射
  data/repository    PanRepository 接口 + Remote 真实实现（体验模式/Mock 已移除）
  data/wear          Data Layer 监听服务 + PhoneBridge
  transfer           WorkManager 传输调度与 Worker
  ui/screens        各页面；ui/components 复用组件；ui/navigation 路由
```

## 配置 client_id 与回调
1. 在 [百度网盘开放平台](https://pan.baidu.com/union/) 创建应用，得到 AppKey（client_id）与 SecretKey（client_secret）。
2. 编辑根目录 `local.properties`（不要提交仓库）：
   ```properties
   baidu.client.id=你的AppKey
   baidu.client.secret=你的SecretKey
   ```
3. 主用登录（粘贴 BDUSS/STOKEN）**不需要** AppKey/SecretKey；这两项仅为兼容早期 OAuth 会话的 token 刷新而保留在 `BuildConfig`，
   可留空，不影响正常登录。

> 风险：若填写了 `client_secret`，它会被打进 APK 无法真正保密。既然设备码登录已移除且主用方式不需要它，建议留空。

## 如何登录

- **粘贴 BDUSS/STOKEN（推荐，最稳定）**：在手机装「腕盘 · 登录助手」→ 打开百度网盘登录 → 自动抓取 BDUSS/STOKEN →
  点「复制完整 Cookie」→ 手表「登录腕盘 → 粘贴 BDUSS / STOKEN」粘贴。手机助手源码在 `phone/` 模块，独立分发、无需 GMS。
  - 登录完成后点登录页右上角「**我登录好了**」立即抓取返回；抓到 BDUSS 后会等约 2.5 秒尽量补上 STOKEN。
  - 助手主界面底部有「**诊断日志**」（查看/刷新/复制/清空）：只记流程节点和 cookie 键名、不记凭证值，
    写入 `filesDir/phone_login_log.txt`，抓取异常时复制出来便于排查。
  - 修复记录（v1.2）：此前登录返回后主界面不刷新（凭证其实已加密保存，重进才显示），原因是状态未在回调中更新；
    现已把凭证状态提升到 Activity 层，登录回调直接更新，凭证即时出现。
- **手机号登录（实验性，收在二级菜单）**：登录页「网页登录（实验性）›」→ 用手表系统 WebView 打开百度登录页。
  国行三星手表（如 SM-L3150）出厂无系统 WebView，点进去会提示改用粘贴方式；不作为主用登录方式。
- **不登录继续**：登录页「不登录，继续浏览」可直接进入界面查看布局，**不注入任何演示数据**；主页显示「未登录」引导，各功能页需登录后才可用。

> 说明：体验模式（内置演示文件）已从 v1.5.18 起彻底移除——代码里的 Mock 数据源、模拟传输、演示缓存均已删除，
> 升级后首次启动会一次性清空历史遗留的演示缓存索引。设备码登录（openapi）也从 v1.5.16 起移除。
> 浏览个人网盘根目录需 BDUSS/STOKEN，通过手机助手抓取后粘贴获得。

## 编译运行
```bash
# 不依赖 Google 服务；x86_64 开发机确保 gradle.properties 里的 aapt2 覆盖行已注释
cd baidupan-wear
./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```
构建产物 `app-debug.apk` 可直接侧载到手表面板 / 模拟器。

## 测试
```bash
./gradlew :app:testDebugUnitTest          # 单元测试（错误码映射 / 分片规划 + Compose UI 启动冒烟）
```

## 已知限制与 TODO（未假装验证的字段）
- 网页 `api/membership/user`（会员状态）非官方文档，见 `BaiduDtos.kt` 中 TODO 抓包方法。
- 分享、下载直链、上传（precreate/superfile2/create）等字段均以网页抓包为参照，见 `docs/api-map.md` 每行的「验证方法」。
- 上传域名应通过「获取上传域名」接口获取，代码中 `d.pcs.baidu.com` 仅为示例，勿在生产固定。
- Wear OS 后台限制：长时间传输依赖前台服务；WorkManager 在手表息屏后可能被系统延迟，AOD 下只展示进度不播放大动画。

## 合规与账号安全
- 本项目不会上传你的凭证；BDUSS/STOKEN/token 仅用 `EncryptedSharedPreferences`（AES256-GCM/SIV）加密存本机。
- Data Layer 传输内容可被配对设备读取，故不额外加密传输；敏感环境建议只在你自己的手机/手表间使用。
- 频繁/并发请求可能触发风控（errno 31045/31066、-62），已内置节流与指数退避，但请勿恶意调用。
- 删除、彻底删除、取消分享等危险操作需二次确认；M3 1.5 的 `ConfirmationDialog` 是瞬态结果提示（无确认/取消按钮），
  因此预确认改用 M3 `AlertDialog`（confirm/dismiss），成功后再用 `SuccessConfirmationDialog` 提示结果。

## 接口对照表
见 [docs/api-map.md](docs/api-map.md)。

## 法律与协议
- 应用内：「设置 → 关于 → 法律与协议」离线查看《用户服务协议》《隐私政策》《版权声明》《开源协议说明》，支持中 / 英切换；首次启动需同意协议后才能使用。
- 网页版：https://thinking114514.github.io/wandisk/legal/ （源文件在 `app/src/main/assets/legal/`，由 `tools/gen_legal_web.py` 生成 `docs/legal/`）。
- 隐私口径：无开发者服务器、无统计 / 广告 / 崩溃上传 SDK；登录凭证、设置与日志仅保存在本机；网络仅直连百度网盘接口与 GitHub 更新源。

## 开源许可

本项目以 [MIT License](LICENSE) 开源，欢迎 Issue / PR。
仓库只包含源码与文档，构建产物（APK）和发布归档不随仓库分发；可在 GitHub Releases 下载。
应用内「设置 → 关于 → 开源仓库（GitHub）」按钮可直接跳转到本仓库。
