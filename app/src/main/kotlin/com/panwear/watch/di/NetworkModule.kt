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
        .addInterceptor(HttpLoggingInterceptor().apply { level = HttpLoggingInterceptor.Level.BASIC })
        .addInterceptor { chain ->
            val req = chain.request()
            val host = req.url.host
            val b = req.newBuilder()
                .header("User-Agent", BaiduConstants.UA_WEB)
            if (host.contains("pan.baidu.com") || host.contains("d.pcs.baidu.com")) {
                b.header("Referer", BaiduConstants.REFERER_WEB).header("Origin", BaiduConstants.ORIGIN)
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
