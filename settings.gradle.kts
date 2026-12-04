pluginManagement {
    repositories {
        // 国内镜像优先，官方源兜底
        maven { url = uri("https://maven.aliyun.com/repository/gradle-plugin") }
        maven { url = uri("https://maven.aliyun.com/repository/google") }
        maven { url = uri("https://maven.aliyun.com/repository/central") }
        gradlePluginPortal()
        google()
        mavenCentral()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        maven { url = uri("https://maven.aliyun.com/repository/google") }
        maven { url = uri("https://maven.aliyun.com/repository/central") }
        // GeckoView（内置浏览器引擎）仅发布在 Mozilla 官方 Maven 仓库
        maven {
            url = uri("https://maven.mozilla.org/maven2")
            content { includeGroup("org.mozilla.geckoview") }
        }
        google()
        mavenCentral()
    }
}
rootProject.name = "BaiduPanWear"
include(":app")
// 手机端「凭证助手」：手机系统 WebView 登录百度抓 BDUSS/STOKEN，供手表粘贴。
// 与手表端完全解耦（无 GMS / 无 DataLayer），仅作为可选辅助工具独立分发。
include(":phone")
