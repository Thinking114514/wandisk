package com.panwear.watch.data.local

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import com.panwear.watch.data.model.ErrorAction
import com.panwear.watch.data.model.PanCategory
import com.panwear.watch.data.model.TransferStatus
import com.panwear.watch.data.model.TransferType
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "transfer_tasks")
data class TransferEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String,
    val remotePath: String,
    val displayName: String,
    val localPath: String,
    val totalBytes: Long,
    val bytesDone: Long = 0,
    val status: String = TransferStatus.QUEUED.name,
    val speedBytesPerSec: Long = 0,
    val error: String? = null,
    val errorAction: String = ErrorAction.NONE.name,
    val createdAt: Long = System.currentTimeMillis(),
    val fsId: Long? = null,
    val sourceUri: String? = null,
)

@Entity(tableName = "favorites")
data class FavoriteEntity(
    @PrimaryKey val fsId: Long,
    val name: String,
    val path: String,
    val isDir: Boolean,
    val size: Long,
    val category: String,
    val thumbUrl: String?,
    val savedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "recents")
data class RecentEntity(
    @PrimaryKey val fsId: Long,
    val name: String,
    val path: String,
    val isDir: Boolean,
    val size: Long,
    val category: String,
    val thumbUrl: String?,
    val openedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "file_index",
    indices = [Index(value = ["parentPath", "fsId"], unique = true)],
)
data class FileIndexEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val parentPath: String,
    val fsId: Long,
    val name: String,
    val size: Long,
    val isDir: Boolean,
    val modifiedAt: Long,
    val category: String,
    val thumbUrl: String?,
    val position: Int,
)

@Dao
interface TransferDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insert(task: TransferEntity): Long
    @Query("SELECT * FROM transfer_tasks ORDER BY createdAt DESC") fun observeAll(): Flow<List<TransferEntity>>
    @Query("SELECT * FROM transfer_tasks WHERE id = :id") suspend fun get(id: Long): TransferEntity?
    @Query("UPDATE transfer_tasks SET bytesDone=:bytes, status=:status, speedBytesPerSec=:speed, error=:error WHERE id=:id")
    suspend fun update(id: Long, bytes: Long, status: String, speed: Long, error: String?)
    @Query("UPDATE transfer_tasks SET status=:status, error=:error WHERE id=:id") suspend fun setStatus(id: Long, status: String, error: String?)
    @Query("DELETE FROM transfer_tasks WHERE id=:id") suspend fun delete(id: Long)
    @Query("DELETE FROM transfer_tasks") suspend fun clear()
}

@Dao
interface LibraryDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertFavorite(f: FavoriteEntity)
    @Query("DELETE FROM favorites WHERE fsId=:fsId") suspend fun removeFavorite(fsId: Long)
    @Query("SELECT * FROM favorites ORDER BY savedAt DESC") fun observeFavorites(): Flow<List<FavoriteEntity>>
    @Query("SELECT EXISTS(SELECT 1 FROM favorites WHERE fsId=:fsId)") suspend fun isFavorite(fsId: Long): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertRecent(r: RecentEntity)
    @Query("SELECT * FROM recents ORDER BY openedAt DESC LIMIT 200") fun observeRecents(): Flow<List<RecentEntity>>
    @Query("DELETE FROM recents WHERE fsId=:fsId") suspend fun removeRecent(fsId: Long)
    @Query("DELETE FROM recents") suspend fun clearRecents()
}

@Dao
interface FileIndexDao {
    @Query("DELETE FROM file_index WHERE parentPath=:parent") suspend fun clear(parent: String)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertAll(items: List<FileIndexEntity>)
    @Query("SELECT * FROM file_index WHERE parentPath=:parent ORDER BY position") suspend fun list(parent: String): List<FileIndexEntity>
    @Query("DELETE FROM file_index") suspend fun clearAll()
}

@Database(
    entities = [TransferEntity::class, FavoriteEntity::class, RecentEntity::class, FileIndexEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun transferDao(): TransferDao
    abstract fun libraryDao(): LibraryDao
    abstract fun fileIndexDao(): FileIndexDao
}
