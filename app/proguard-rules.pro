# kotlinx.serialization: 保留生成的 serializer
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class com.panwear.watch.**$$serializer { *; }
-keepclassmembers class com.panwear.watch.** { *** Companion; }
-keepclasseswithmembers class com.panwear.watch.** { kotlinx.serialization.KSerializer serializer(...); }
# Retrofit
-keepattributes Signature, Exceptions
-keep,allowobfuscation,allowshrinking interface retrofit2.Call
-keep,allowobfuscation,allowshrinking class retrofit2.Response
-keep,allowobfuscation,allowshrinking class kotlin.coroutines.Continuation
# Hilt / Room generated code
-keep class dagger.hilt.** { *; }
-keep class androidx.room.** { *; }
# OkHttp
-dontwarn okhttp3.**
-dontwarn okio.**

# Tink 引用的 errorprone 编译期注解，运行时不存在，R8 可安全忽略
-dontwarn com.google.errorprone.annotations.**
-dontwarn com.google.api.client.**
-dontwarn org.joda.time.**

# WebView 登录：保留 webkit 子类与回调（防 R8 优化边界问题）
-keep class * extends android.webkit.WebViewClient { *; }
-keep class * extends android.webkit.WebChromeClient { *; }

# GeckoView：捆绑的 snakeyaml 引用了 Android 不存在的 java.beans（仅编译期依赖，运行时不会走到）
-dontwarn java.beans.**
-dontwarn org.yaml.snakeyaml.**
