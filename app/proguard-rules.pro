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

# Shizuku：user service 由 Shizuku 按类名反射实例化，必须保留类名与全部方法
-keep class com.panwear.watch.shizuku.ShizukuFileService { *; }
-keep class com.panwear.watch.shizuku.IFileService { *; }
-keep class com.panwear.watch.shizuku.IFileService$Stub { *; }
-keep class com.panwear.watch.shizuku.IFileService$Stub$Proxy { *; }
-keep class rikka.shizuku.** { *; }
-dontwarn rikka.shizuku.**
