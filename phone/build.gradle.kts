plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.panwear.watch.phone"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.panwear.watch.phone"
        minSdk = 26
        targetSdk = 35
        versionCode = 11
        versionName = "1.3.7"
    }

    buildTypes {
        debug { isMinifyEnabled = false }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // 自用分发：用 debug 签名，构建出的 APK 可直接安装（与手表端一致）。
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    packaging {
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}", "META-INF/LICENSE*")
    }
}

dependencies {
    // 手机端为独立「凭证助手」：不内嵌手表 APK（手表 81MB，独立分发），
    // 也不依赖 Google Play 服务——国行三星手表无 GMS，DataLayer 通道不通。
    // 职责：手机系统 WebView 登录百度 → 抓取 BDUSS/STOKEN → 显示 + 一键复制，
    // 用户再用手表端 RemoteInput 粘贴到腕盘。
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material.icons.core)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.security.crypto)
    debugImplementation(libs.compose.ui.tooling)
}
