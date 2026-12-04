# R8/ProGuard 规则
-keepattributes Signature
-keepattributes *Annotation*

# androidx.security.crypto 内部依赖 Tink，编译时引用了可选注解类，运行时不会用到。
-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.annotation.**
-dontwarn javax.annotation.concurrent.**
-dontwarn com.google.api.client.**
-dontwarn org.joda.time.**

# EncryptedSharedPreferences / Tink 反射构造，保留以免 R8 精简后无法实例化。
-keep class com.google.crypto.tink.** { *; }
-keep class androidx.security.crypto.** { *; }
