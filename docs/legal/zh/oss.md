# 腕盘开源协议与第三方组件说明

生效日期：2026 年 12 月 16 日

腕盘（Wandisk）是一款开源软件。本说明列明本应用所遵循的开源许可证、MIT 许可证全文、第三方开源组件及其许可，以及我们在分发时对许可证的遵守方式。

## 一、项目整体许可证

本应用源代码以 MIT 许可证发布，仓库根目录的 LICENSE 文件为正式文本。在遵守 MIT 许可证的前提下，你可以自由使用、复制、修改、合并、发布、分发、再许可和销售本软件，但须在所有副本或重要部分中保留版权声明与许可声明。

### MIT 许可证全文（英文，正式文本）

MIT License

Copyright (c) 2026 Thinking114514

Permission is hereby granted, free of charge, to any person obtaining a copy of this software and associated documentation files (the "Software"), to deal in the Software without restriction, including without limitation the rights to use, copy, modify, merge, publish, distribute, sublicense, and/or sell copies of the Software, and to permit persons to whom the Software is furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM, OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.

### 中文参考译文（仅供参考，如与英文原文不一致，以英文原文为准）

MIT 许可证

版权所有 (c) 2026 Thinking114514

特此授予任何人免费获得本软件及相关文档文件（“软件”）副本的许可，允许不受限制地处理本软件，包括但不限于使用、复制、修改、合并、发布、分发、再许可和/或销售本软件副本的权利，并允许获得本软件的人这样做，但须符合以下条件：

上述版权声明和本许可声明应包含在本软件的所有副本或重要部分中。

本软件按“现状”提供，不附带任何明示或默示的担保，包括但不限于适销性、特定用途适用性和非侵权担保。在任何情况下，作者或版权持有人均不对因本软件或本软件的使用或其他交易而产生、引起或与之相关的任何索赔、损害或其他责任承担责任，无论是在合同诉讼、侵权诉讼还是其他诉讼中。

## 二、第三方开源组件

本应用在构建时使用了以下开源组件，它们分别遵循各自的开源许可证。各组件的版权归其作者或项目组织所有；本应用未修改其许可声明，并在下方予以致谢：

- AndroidX / Jetpack 系列（Core KTX、Activity Compose、Lifecycle、Navigation、Room、DataStore、WorkManager、Security Crypto、Hilt 等）：Apache License 2.0，版权归 The Android Open Source Project 及贡献者所有。
- Jetpack Compose（UI、Foundation、Material3、Material Icons）：Apache License 2.0，版权归 The Android Open Source Project 及贡献者所有。
- Wear OS 相关库（Wear Compose Foundation / Material3 / Navigation、Wear Tiles、ProtoLayout、Wear Input、Wear 基础库）：Apache License 2.0，版权归 The Android Open Source Project 及贡献者所有。
- Dagger / Hilt（依赖注入）：Apache License 2.0，版权归 Google LLC 及贡献者所有。
- Kotlin 标准库、kotlinx.coroutines、kotlinx.serialization：Apache License 2.0，版权归 JetBrains s.r.o. 及贡献者所有。
- OkHttp、Logging Interceptor、Retrofit 及 kotlinx-serialization-converter：Apache License 2.0，版权归 Square, Inc.、Jake Wharton 及贡献者所有。
- Coil（图片加载）：Apache License 2.0，版权归 Coil Contributors 所有。
- Shizuku（API 与 Provider，本地文件管理可选能力）：Apache License 2.0，版权归 RikkaApps / Rikka 及贡献者所有。
- kyant0/backdrop（液态玻璃折射与模糊效果，部分源码内嵌于本应用并保留原始许可头）：Apache License 2.0，版权归 2025 Kyant 所有。

仅用于开发与测试、不随应用分发的组件：JUnit（Eclipse Public License 1.0）、Robolectric（MIT License）、AndroidX Test 与 Espresso（Apache License 2.0）。它们不包含在安装包中。

## 三、Apache License 2.0 说明

上述标注 Apache License 2.0 的组件，其许可全文可在 https://www.apache.org/licenses/LICENSE-2.0 查阅。根据该许可证：

1. 你可以在遵守许可证条款的前提下使用、修改和分发这些组件；
2. 分发包含这些组件的作品时，应保留其版权声明、许可声明与 NOTICE 文件（如有），并在修改过的文件中注明修改；
3. 这些组件按“现状”提供，不附带明示或默示担保；
4. 许可证还包含专利授权条款及商标使用限制，具体以许可证全文为准。

## 四、许可证合规说明

- 本应用的分发形式为包含上述第三方组件的安装包。对于以源码形式内嵌的组件（如 kyant0/backdrop 的液态玻璃实现），我们保留了原始版权与许可声明；对于以依赖形式引入的组件，其许可信息随构建元数据保留，并在此处集中列示。
- 本应用未对任何第三方组件进行违反其许可证的修改或再许可。
- 本应用整体以 MIT 许可证开源，不改变任何第三方组件自身许可证的效力；当本许可证与第三方组件许可证冲突时，就该组件而言以该组件许可证为准。

## 五、获取完整许可证文本

- MIT 许可证全文：仓库根目录 LICENSE 文件，或 https://opensource.org/license/mit
- Apache License 2.0：https://www.apache.org/licenses/LICENSE-2.0
- 各组件源码与许可证：见开源仓库 https://github.com/Thinking114514/wandisk 的依赖配置，或访问各组件官方仓库。

## 六、联系我们

如对开源许可有任何疑问，或认为本应用在使用开源组件时未遵守相应许可证，请通过以下方式联系：

- 开源仓库 Issues：https://github.com/Thinking114514/wandisk/issues
- 应用内“设置 → 关于”页面公布的官方反馈群
