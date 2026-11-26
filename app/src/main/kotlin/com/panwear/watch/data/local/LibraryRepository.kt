package com.panwear.watch.data.local

import com.panwear.watch.data.model.FavoriteRecord
import com.panwear.watch.data.model.PanItem
import com.panwear.watch.data.model.RecentRecord
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LibraryRepository @Inject constructor(
    private val dao: LibraryDao,
) {
    val favorites: Flow<List<FavoriteRecord>> = dao.observeFavorites().map { list -> list.map { it.toRecord() } }
    val recents: Flow<List<RecentRecord>> = dao.observeRecents().map { list -> list.map { it.toRecord() } }

    suspend fun toggleFavorite(item: PanItem) {
        if (dao.isFavorite(item.fsId)) dao.removeFavorite(item.fsId)
        else dao.upsertFavorite(
            FavoriteEntity(
                fsId = item.fsId, name = item.name, path = item.path, isDir = item.isDir,
                size = item.size, category = item.category.name, thumbUrl = item.thumbUrl,
            )
        )
    }

    suspend fun removeFavorite(fsId: Long) = dao.removeFavorite(fsId)

    suspend fun recordRecent(item: PanItem) {
        dao.upsertRecent(
            RecentEntity(
                fsId = item.fsId, name = item.name, path = item.path, isDir = item.isDir,
                size = item.size, category = item.category.name, thumbUrl = item.thumbUrl,
            )
        )
    }

    suspend fun removeRecent(fsId: Long) = dao.removeRecent(fsId)
    suspend fun clearRecents() = dao.clearRecents()

    private fun FavoriteEntity.toRecord() = FavoriteRecord(
        fsId = fsId, name = name, path = path, isDir = isDir, size = size,
        category = runCatching { com.panwear.watch.data.model.PanCategory.valueOf(category) }.getOrDefault(com.panwear.watch.data.model.PanCategory.OTHER),
        thumbUrl = thumbUrl, savedAt = savedAt,
    )

    private fun RecentEntity.toRecord() = RecentRecord(
        fsId = fsId, name = name, path = path, isDir = isDir, size = size,
        category = runCatching { com.panwear.watch.data.model.PanCategory.valueOf(category) }.getOrDefault(com.panwear.watch.data.model.PanCategory.OTHER),
        thumbUrl = thumbUrl, openedAt = openedAt,
    )
}
