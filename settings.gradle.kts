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
// 手机伴侣模块已下线：手表改为完全独立登录（手表内 WebView / 设备码），不再依赖手机 App。
// 历史代码保留在 phone/ 目录供参考，不参与构建。
// include(":phone")
