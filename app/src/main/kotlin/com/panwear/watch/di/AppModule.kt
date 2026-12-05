package com.panwear.watch.di

import android.content.Context
import androidx.room.Room
import coil.ImageLoader
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.panwear.watch.data.local.AppDatabase
import com.panwear.watch.data.local.FileIndexDao
import com.panwear.watch.data.local.LibraryDao
import com.panwear.watch.data.local.TransferDao
import com.panwear.watch.data.repository.PanRepository
import com.panwear.watch.data.repository.RemotePanRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class AppModule {
    // 体验模式（Mock 数据源）已移除：PanRepository 恒为真实网盘实现。
    // 未登录时各处请求由 RemotePanRepository.withCookie 给出「请先登录」提示，
    // 不再有任何内置演示数据。
    @Binds
    abstract fun bindPanRepository(remote: RemotePanRepository): PanRepository
}

@Module
@InstallIn(SingletonComponent::class)
object PersistenceModule {
    @Provides @Singleton
    fun provideDatabase(@ApplicationContext context: Context): AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, "pan_wear.db").build()

    @Provides fun provideTransferDao(db: AppDatabase): TransferDao = db.transferDao()
    @Provides fun provideLibraryDao(db: AppDatabase): LibraryDao = db.libraryDao()
    @Provides fun provideFileIndexDao(db: AppDatabase): FileIndexDao = db.fileIndexDao()
}

@Module
@InstallIn(SingletonComponent::class)
object ImageModule {
    @Provides @Singleton
    fun provideImageLoader(@ApplicationContext context: Context): ImageLoader =
        ImageLoader.Builder(context)
            .memoryCache {
                MemoryCache.Builder(context).maxSizeBytes(20 * 1024 * 1024).build()
            }
            .diskCache {
                DiskCache.Builder().directory(context.cacheDir.resolve("coil_cache")).maxSizeBytes(64 * 1024 * 1024).build()
            }
            // 手表低色深屏 + 内存紧张：RGB_565 占用减半，减少 GC；淡入时间短，避免列表滚动闪烁。
            .allowRgb565(true)
            .crossfade(120)
            .build()
}
