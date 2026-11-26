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
