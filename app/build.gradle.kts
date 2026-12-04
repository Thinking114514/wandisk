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
        versionCode = 44
        versionName = "1.5.12"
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

    // 按 ABI 拆分：GeckoView 原生库巨大（全 ABI 打包 APK 会几百 MB）。
    // 手表固件 ABI 不统一：有的声明 arm64-v8a，有的只声明 armeabi-v7a；
    // 打包错 ABI 会直接报「应用与您的手机不兼容」。两个包体积都在可传输范围。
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
    }
    // GeckoView 的类库会让 lintVital 崩溃（lint 自身 bug），自用分发关闭 release lint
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
        // 压缩存储 .so：libxul.so 有 143MB，不压缩 APK 会到 173MB；
        // 压缩后 APK 体积大幅缩小（安装时解压，占用略增但便于传输）。
        jniLibs.useLegacyPackaging = true
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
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

    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.hilt.work)
    ksp(libs.androidx.hilt.compiler)
    implementation(libs.androidx.wear)
    implementation(libs.androidx.wear.input)
    // GeckoView 140 ESR：内置 Mozilla 浏览器引擎。部分手表固件（如 SM-L3150）
    // 不带 Android System WebView，网页登录依赖该引擎兜底。AAR 自带混淆规则。
    implementation("org.mozilla.geckoview:geckoview:140.0.20250707120347")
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
