import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

val local = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
fun prop(key: String, fallback: String = ""): String = (local.getProperty(key) ?: fallback)

android {
    namespace = "com.panwear.watch"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.panwear.watch"
        minSdk = 30
        targetSdk = 35
        versionCode = 274
        versionName = "2.4.54"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "BAIDU_CLIENT_ID", "\"" + prop("baidu.client.id") + "\"")
        buildConfigField("String", "BAIDU_CLIENT_SECRET", "\"" + prop("baidu.client.secret") + "\"")
    }

    buildTypes {
        debug { isMinifyEnabled = false }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            // 用 debug 签名：优化后的 release 包可直接覆盖安装已装版本（自用分发）。
            signingConfig = signingConfigs.getByName("debug")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    // 按 ABI 拆分：v1.5.14 及之前 GeckoView 原生库巨大（全 ABI 几百 MB）必须拆分；
    // 移除 Gecko 后已无原生库，但保留拆分以防将来 reintroduce 原生依赖时踩 ABI 坑。
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a")
            // 同时产出通用包（两种 ABI 都在一个 APK 里）：用户不用猜手表是哪一种，
            // 装一个即可，覆盖安装也不会有 ABI 不匹配问题。
            isUniversalApk = true
        }
    }
    buildFeatures {
        compose = true
        buildConfig = true
        aidl = true // Shizuku UserService 需要 AIDL 接口实现跨进程文件访问
    }
    // 自用分发关闭 release lint（lintVital 曾因三方库崩溃）
    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            isReturnDefaultValues = true
        }
    }
    packaging {
        resources.excludes += setOf(
            "/META-INF/{AL2.0,LGPL2.1}",
            "META-INF/LICENSE*",
            "META-INF/INDEX.LIST",
            "META-INF/DEPENDENCIES"
        )
        // 压缩存储 .so：原生库较大时不压缩 APK 体积会翻倍（GeckoView 时代的经验值）。
        jniLibs.useLegacyPackaging = true
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

// 单元测试只在 debug 变体执行：ui-test-manifest（提供 createAndroidComposeRule 的宿主
// ComponentActivity）是 debugImplementation，release 变体跑同一批用例只会因缺宿主而失败。
tasks.withType<Test>().configureEach {
    if (name.contains("ReleaseUnitTest")) enabled = false
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.foundation)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material.icons.core)
    implementation(libs.wear.compose.foundation)
    implementation(libs.wear.compose.material3)
    implementation(libs.wear.compose.navigation)
    // 莫奈取色：dynamicDarkColorScheme 来自 phone 版 material3（仅用取色，不混用组件）
    implementation(libs.compose.material3)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.security.crypto)

    implementation(libs.kotlinx.serialization.json)
    implementation(libs.retrofit)
    implementation(libs.retrofit.serialization)
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging)
    implementation(libs.coil.compose)

    // Shizuku：Wear OS 无「所有文件访问」设置项，用 Shizuku 的 shell/root 身份浏览全盘文件。
    implementation(libs.shizuku.api)
    implementation(libs.shizuku.provider)

    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.hilt.work)
    ksp(libs.androidx.hilt.compiler)
    implementation(libs.androidx.wear)
    implementation(libs.androidx.wear.input)
    // 系统级 Tile：让腕盘出现在表盘左滑的「添加卡片」列表里（Wear OS Tiles）
    implementation(libs.androidx.wear.tiles)
    implementation(libs.androidx.wear.tiles.material)
    implementation(libs.androidx.wear.protolayout)
    implementation(libs.androidx.wear.protolayout.material)
    // Material 3 Expressive（M3E）Tile 组件：titleCard / avatarImage / buttonGroup / primaryLayout
    implementation(libs.androidx.wear.protolayout.material3)
    implementation(libs.kotlinx.coroutines.guava)
    // v1.5.15 起移除 GeckoView（81MB → ~4MB）：低内存手表加载登录页必被 LMK 杀死，
    // 网页登录依赖系统 WebView（固件缺失时提示改用粘贴 BDUSS/STOKEN）。
    // 说明：不引入 com.google.android.gms / play-services-wearable，
    // 本应用零 Google 框架依赖，可在无 GMS 的 Wear OS / 类 Wear 手表上独立运行。

    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.test.manifest)
    debugImplementation(libs.wear.compose.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.test.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.runner)
}
