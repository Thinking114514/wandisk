package com.panwear.watch.di

import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import com.panwear.watch.data.local.TokenStore
import com.panwear.watch.data.remote.BaiduConstants
import com.panwear.watch.data.remote.BaiduPanService
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {
    @Provides @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        isLenient = true
    }

    @Provides @Singleton
    fun provideOkHttp(tokenStore: TokenStore): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        // 日志仅 debug 构建开启；release 下 BASIC 级日志会带来持续的字符串拼接与 IO 开销。
        .addInterceptor(HttpLoggingInterceptor().apply {
            level = if (com.panwear.watch.BuildConfig.DEBUG) HttpLoggingInterceptor.Level.BASIC else HttpLoggingInterceptor.Level.NONE
        })
        .addInterceptor { chain ->
            val req = chain.request()
            val host = req.url.host
            val b = req.newBuilder()
                .header("User-Agent", BaiduConstants.UA_WEB)
            if (host.contains("pan.baidu.com") || host.contains("d.pcs.baidu.com")) {
                b.header("Referer", BaiduConstants.REFERER_WEB).header("Origin", BaiduConstants.ORIGIN)
                    // api/filemanager 等网页 ajax 接口要求这些头，缺失时可能被判参数错误。
                    .header("X-Requested-With", "XMLHttpRequest")
                    .header("Accept", "application/json, text/plain, */*")
                tokenStore.cookieHeader()?.let { b.header("Cookie", it) }
            }
            chain.proceed(b.build())
        }
        .build()

    @Provides @Singleton
    fun provideBaiduPanService(okHttp: OkHttpClient, json: Json): BaiduPanService =
        Retrofit.Builder()
            .baseUrl(BaiduConstants.PAN_BASE + "/")
            .client(okHttp)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(BaiduPanService::class.java)
}
