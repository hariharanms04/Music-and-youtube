package io.github.aedev.raivotube.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import io.github.aedev.raivotube.data.model.Video
import kotlinx.coroutines.flow.Flow
import javax.inject.Singleton

@Entity(tableName = "videos")
data class VideoEntity(
    @PrimaryKey val id: String,
    val title: String,
    val channelName: String,
    val channelId: String,
    val thumbnailUrl: String,
    val channelThumbnailUrl: String = "",
    val durationSeconds: Int = 0,
    val viewCount: Long = 0L,
    val uploadDate: String = "",
    val description: String = "",
    val isShort: Boolean = false,
    val isLive: Boolean = false,
    val watchedPositionMs: Long = 0L,
    val lastWatchedAt: Long = 0L,
    val isLiked: Boolean = false,
    val likedAt: Long = 0L,
    val isWatchLater: Boolean = false,
    val watchLaterAt: Long = 0L,
    val downloadedPath: String? = null,
    val downloadedQuality: String? = null,
    val downloadedAt: Long = 0L,
    val fileSizeBytes: Long = 0L,
) {
    fun toDomain(): Video = Video(
        id = id,
        title = title,
        channelName = channelName,
        channelId = channelId,
        thumbnailUrl = thumbnailUrl,
        duration = durationSeconds,
        viewCount = viewCount,
        uploadDate = uploadDate,
        description = description,
        channelThumbnailUrl = channelThumbnailUrl,
        isShort = isShort,
        isLive = isLive,
    )
}

@Entity(tableName = "subscriptions")
data class SubscriptionEntity(
    @PrimaryKey val channelId: String,
    val name: String,
    val avatarUrl: String = "",
    val subscriberCountText: String = "",
    val subscribedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey val id: String,
    val title: String,
    val description: String = "",
    val thumbnailUrl: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "playlist_videos",
    primaryKeys = ["playlistId", "videoId"],
    indices = [Index("videoId")],
)
data class PlaylistVideoCrossRef(
    val playlistId: String,
    val videoId: String,
    val addedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "search_history")
data class SearchHistoryEntity(
    @PrimaryKey val query: String,
    val searchedAt: Long = System.currentTimeMillis(),
)

@Dao
interface VideoDao {
    @Query("SELECT * FROM videos WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): VideoEntity?

    @Query("SELECT * FROM videos WHERE id = :id LIMIT 1")
    fun observeById(id: String): Flow<VideoEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: VideoEntity)

    @Query("SELECT * FROM videos WHERE lastWatchedAt > 0 ORDER BY lastWatchedAt DESC LIMIT :limit")
    fun observeWatchHistory(limit: Int = 100): Flow<List<VideoEntity>>

    @Query("SELECT * FROM videos WHERE isLiked = 1 ORDER BY likedAt DESC")
    fun observeLikedVideos(): Flow<List<VideoEntity>>

    @Query("SELECT * FROM videos WHERE isWatchLater = 1 ORDER BY watchLaterAt DESC")
    fun observeWatchLater(): Flow<List<VideoEntity>>

    @Query("SELECT * FROM videos WHERE downloadedPath IS NOT NULL AND downloadedPath != '' ORDER BY downloadedAt DESC")
    fun observeDownloads(): Flow<List<VideoEntity>>

    @Query("UPDATE videos SET lastWatchedAt = 0, watchedPositionMs = 0")
    suspend fun clearWatchHistory()

    @Query("UPDATE videos SET lastWatchedAt = 0, watchedPositionMs = 0 WHERE id = :videoId")
    suspend fun removeFromHistory(videoId: String)

    @Query("UPDATE videos SET watchedPositionMs = :positionMs, lastWatchedAt = :timestamp WHERE id = :videoId")
    suspend fun updateWatchPosition(videoId: String, positionMs: Long, timestamp: Long)

    @Query("UPDATE videos SET isLiked = :liked, likedAt = :timestamp WHERE id = :videoId")
    suspend fun updateLiked(videoId: String, liked: Boolean, timestamp: Long)

    @Query("UPDATE videos SET isWatchLater = :watchLater, watchLaterAt = :timestamp WHERE id = :videoId")
    suspend fun updateWatchLater(videoId: String, watchLater: Boolean, timestamp: Long)

    @Query("UPDATE videos SET downloadedPath = :path, downloadedQuality = :quality, downloadedAt = :downloadedAt, fileSizeBytes = :sizeBytes WHERE id = :videoId")
    suspend fun updateDownload(videoId: String, path: String?, quality: String?, downloadedAt: Long, sizeBytes: Long)
}

@Dao
interface SubscriptionDao {
    @Query("SELECT * FROM subscriptions ORDER BY subscribedAt DESC")
    fun observeAll(): Flow<List<SubscriptionEntity>>

    @Query("SELECT * FROM subscriptions ORDER BY subscribedAt DESC")
    suspend fun getAll(): List<SubscriptionEntity>

    @Query("SELECT EXISTS(SELECT 1 FROM subscriptions WHERE channelId = :channelId)")
    fun observeIsSubscribed(channelId: String): Flow<Boolean>

    @Query("SELECT EXISTS(SELECT 1 FROM subscriptions WHERE channelId = :channelId)")
    suspend fun isSubscribed(channelId: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SubscriptionEntity)

    @Query("DELETE FROM subscriptions WHERE channelId = :channelId")
    suspend fun deleteById(channelId: String)
}

@Dao
interface PlaylistDao {
    @Query("SELECT * FROM playlists ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<PlaylistEntity>>

    @Query("SELECT * FROM playlists WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): PlaylistEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: PlaylistEntity)

    @Query("DELETE FROM playlists WHERE id = :playlistId")
    suspend fun deletePlaylist(playlistId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addVideo(crossRef: PlaylistVideoCrossRef)

    @Query("DELETE FROM playlist_videos WHERE playlistId = :playlistId AND videoId = :videoId")
    suspend fun removeVideo(playlistId: String, videoId: String)

    @Query("DELETE FROM playlist_videos WHERE playlistId = :playlistId")
    suspend fun clearPlaylistVideos(playlistId: String)

    @Query(
        """
        SELECT v.* FROM videos v
        INNER JOIN playlist_videos pv ON pv.videoId = v.id
        WHERE pv.playlistId = :playlistId
        ORDER BY pv.addedAt DESC
        """
    )
    fun observePlaylistVideos(playlistId: String): Flow<List<VideoEntity>>

    @Query("SELECT COUNT(*) FROM playlist_videos WHERE playlistId = :playlistId")
    fun observePlaylistVideoCount(playlistId: String): Flow<Int>
}

@Dao
interface SearchHistoryDao {
    @Query("SELECT * FROM search_history ORDER BY searchedAt DESC LIMIT :limit")
    fun observeRecent(limit: Int = 25): Flow<List<SearchHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: SearchHistoryEntity)

    @Query("DELETE FROM search_history WHERE `query` = :query")
    suspend fun delete(query: String)

    @Query("DELETE FROM search_history")
    suspend fun clear()
}

@Database(
    entities = [
        VideoEntity::class,
        SubscriptionEntity::class,
        PlaylistEntity::class,
        PlaylistVideoCrossRef::class,
        SearchHistoryEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class RaivoTubeDatabase : RoomDatabase() {
    abstract fun videoDao(): VideoDao
    abstract fun subscriptionDao(): SubscriptionDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun searchHistoryDao(): SearchHistoryDao
}

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): RaivoTubeDatabase =
        Room.databaseBuilder(context, RaivoTubeDatabase::class.java, "raivo_tube.db")
            .fallbackToDestructiveMigration(dropAllTables = true)
            .build()

    @Provides
    fun provideVideoDao(db: RaivoTubeDatabase): VideoDao = db.videoDao()

    @Provides
    fun provideSubscriptionDao(db: RaivoTubeDatabase): SubscriptionDao = db.subscriptionDao()

    @Provides
    fun providePlaylistDao(db: RaivoTubeDatabase): PlaylistDao = db.playlistDao()

    @Provides
    fun provideSearchHistoryDao(db: RaivoTubeDatabase): SearchHistoryDao = db.searchHistoryDao()

    @Provides
    @Singleton
    fun provideVideoStreamResolver(): io.github.aedev.raivotube.player.stream.VideoStreamResolver =
        io.github.aedev.raivotube.player.stream.VideoStreamResolver
}
