# Wandisk Open Source Licenses & Third-Party Notices

Effective date: December 16, 2026

Wandisk is open-source software. This document sets out the open-source license governing the App, the full text of the MIT License, the third-party open-source components and their licenses, and how we comply with those licenses when distributing the App.

## 1. Project License

The App's source code is released under the MIT License; the official text is the LICENSE file in the repository root. Subject to the MIT License, you may freely use, copy, modify, merge, publish, distribute, sublicense and sell the software, provided that the copyright notice and permission notice are retained in all copies or substantial portions.

### MIT License (official English text)

MIT License

Copyright (c) 2026 Thinking114514

Permission is hereby granted, free of charge, to any person obtaining a copy of this software and associated documentation files (the "Software"), to deal in the Software without restriction, including without limitation the rights to use, copy, modify, merge, publish, distribute, sublicense, and/or sell copies of the Software, and to permit persons to whom the Software is furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM, OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.

## 2. Third-Party Open Source Components

The App uses the following open-source components. Each is governed by its own license; copyright belongs to its respective authors or projects. We leave their license notices unaltered and acknowledge them below:

- AndroidX / Jetpack (Core KTX, Activity Compose, Lifecycle, Navigation, Room, DataStore, WorkManager, Security Crypto, Hilt, etc.): Apache License 2.0, © The Android Open Source Project and contributors.
- Jetpack Compose (UI, Foundation, Material3, Material Icons): Apache License 2.0, © The Android Open Source Project and contributors.
- Wear OS libraries (Wear Compose Foundation / Material3 / Navigation, Wear Tiles, ProtoLayout, Wear Input, Wear base library): Apache License 2.0, © The Android Open Source Project and contributors.
- Dagger / Hilt (dependency injection): Apache License 2.0, © Google LLC and contributors.
- Kotlin standard library, kotlinx.coroutines, kotlinx.serialization: Apache License 2.0, © JetBrains s.r.o. and contributors.
- OkHttp, Logging Interceptor, Retrofit and kotlinx-serialization-converter: Apache License 2.0, © Square, Inc., Jake Wharton and contributors.
- Coil (image loading): Apache License 2.0, © Coil Contributors.
- Shizuku (API and Provider, optional local file management): Apache License 2.0, © RikkaApps / Rikka and contributors.
- kyant0/backdrop (liquid glass refraction and blur effects; portions embedded in the App with original license headers preserved): Apache License 2.0, © 2025 Kyant.

Components used only for development and testing and not distributed with the App: JUnit (Eclipse Public License 1.0), Robolectric (MIT License), AndroidX Test and Espresso (Apache License 2.0). They are not included in the installation package.

## 3. About the Apache License 2.0

The full text of the Apache License 2.0 for the components listed above is available at https://www.apache.org/licenses/LICENSE-2.0. Under that license:

1. You may use, modify and distribute these components subject to the license terms;
2. When distributing works that include these components, you should retain their copyright notices, license notices and NOTICE files (if any), and note modifications in modified files;
3. These components are provided “AS IS”, without express or implied warranties;
4. The license also contains patent grant terms and trademark restrictions; the full license text prevails.

## 4. License Compliance

- The App is distributed as an installation package containing the third-party components listed above. For components embedded as source (such as kyant0/backdrop's liquid glass implementation), we retain the original copyright and license notices; for components included as dependencies, license information is retained in build metadata and listed here.
- We do not modify or relicense any third-party component in violation of its license.
- The App as a whole is open-sourced under the MIT License, which does not alter the effect of any third-party component's own license; if this license conflicts with a third-party component's license, that component's license prevails for that component.

## 5. Obtaining Full License Texts

- MIT License: the LICENSE file in the repository root, or https://opensource.org/license/mit
- Apache License 2.0: https://www.apache.org/licenses/LICENSE-2.0
- Component sources and licenses: see the dependency configuration in the open-source repository https://github.com/Thinking114514/wandisk, or visit each component's official repository.

## 6. Contact Us

For questions about open-source licensing, or if you believe the App fails to comply with a component's license, please contact us via:

- Repository Issues: https://github.com/Thinking114514/wandisk/issues
- The official feedback group listed on the “Settings → About” page in the App
