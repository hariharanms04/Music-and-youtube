package io.github.aedev.raivotube.data.local

import io.github.aedev.raivotube.data.model.Video
import kotlinx.coroutines.flow.Flow
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class VideoLibraryRepository @Inject constructor(
    private val videoDao: VideoDao,
    private val subscriptionDao: SubscriptionDao,
    private val playlistDao: PlaylistDao,
    private val searchHistoryDao: SearchHistoryDao,
) {
    fun observeWatchHistory(limit: Int = 100): Flow<List<VideoEntity>> = videoDao.observeWatchHistory(limit)
    fun observeLikedVideos(): Flow<List<VideoEntity>> = videoDao.observeLikedVideos()
    fun observeWatchLater(): Flow<List<VideoEntity>> = videoDao.observeWatchLater()
    fun observeDownloads(): Flow<List<VideoEntity>> = videoDao.observeDownloads()
    fun observeVideoState(videoId: String): Flow<VideoEntity?> = videoDao.observeById(videoId)

    fun observeSubscriptions(): Flow<List<SubscriptionEntity>> = subscriptionDao.observeAll()
    fun observeIsSubscribed(channelId: String): Flow<Boolean> = subscriptionDao.observeIsSubscribed(channelId)

    fun observePlaylists(): Flow<List<PlaylistEntity>> = playlistDao.observeAll()
    fun observePlaylistVideos(playlistId: String): Flow<List<VideoEntity>> = playlistDao.observePlaylistVideos(playlistId)
    fun observePlaylistVideoCount(playlistId: String): Flow<Int> = playlistDao.observePlaylistVideoCount(playlistId)

    fun observeSearchHistory(limit: Int = 25): Flow<List<SearchHistoryEntity>> = searchHistoryDao.observeRecent(limit)

    suspend fun ensureVideoStored(video: Video): VideoEntity {
        val existing = videoDao.getById(video.id)
        val merged = if (existing == null) {
            VideoEntity(
                id = video.id,
                title = video.title.ifBlank { "Video" },
                channelName = video.channelName,
                channelId = video.channelId,
                thumbnailUrl = video.thumbnailUrl,
                channelThumbnailUrl = video.channelThumbnailUrl,
                durationSeconds = video.duration,
                viewCount = video.viewCount,
                uploadDate = video.uploadDate,
                description = video.description,
                isShort = video.isShort,
                isLive = video.isLive,
            )
        } else {
            existing.copy(
                title = video.title.ifBlank { existing.title },
                channelName = video.channelName.ifBlank { existing.channelName },
                channelId = video.channelId.ifBlank { existing.channelId },
                thumbnailUrl = video.thumbnailUrl.ifBlank { existing.thumbnailUrl },
                channelThumbnailUrl = video.channelThumbnailUrl.ifBlank { existing.channelThumbnailUrl },
                durationSeconds = if (video.duration > 0) video.duration else existing.durationSeconds,
                viewCount = if (video.viewCount > 0L) video.viewCount else existing.viewCount,
                uploadDate = video.uploadDate.ifBlank { existing.uploadDate },
                description = video.description.ifBlank { existing.description },
                isShort = existing.isShort || video.isShort,
                isLive = video.isLive,
            )
        }
        videoDao.upsert(merged)
        return merged
    }

    suspend fun getSavedPositionMs(videoId: String): Long =
        videoDao.getById(videoId)?.watchedPositionMs ?: 0L

    suspend fun recordWatchProgress(video: Video, positionMs: Long) {
        ensureVideoStored(video)
        videoDao.updateWatchPosition(
            videoId = video.id,
            positionMs = positionMs.coerceAtLeast(0L),
            timestamp = System.currentTimeMillis(),
        )
    }

    suspend fun clearWatchHistory() = videoDao.clearWatchHistory()
    suspend fun removeFromHistory(videoId: String) = videoDao.removeFromHistory(videoId)

    suspend fun toggleLike(video: Video): Boolean {
        val current = ensureVideoStored(video)
        val next = !current.isLiked
        videoDao.updateLiked(video.id, next, if (next) System.currentTimeMillis() else 0L)
        return next
    }

    suspend fun toggleWatchLater(video: Video): Boolean {
        val current = ensureVideoStored(video)
        val next = !current.isWatchLater
        videoDao.updateWatchLater(video.id, next, if (next) System.currentTimeMillis() else 0L)
        return next
    }

    suspend fun toggleSubscription(
        channelId: String,
        name: String,
        avatarUrl: String = "",
        subscriberCountText: String = "",
    ): Boolean {
        if (channelId.isBlank()) return false
        val currentlySubscribed = subscriptionDao.isSubscribed(channelId)
        if (currentlySubscribed) {
            subscriptionDao.deleteById(channelId)
            return false
        }
        subscriptionDao.upsert(
            SubscriptionEntity(
                channelId = channelId,
                name = name.ifBlank { "Channel" },
                avatarUrl = avatarUrl,
                subscriberCountText = subscriberCountText,
            )
        )
        return true
    }

    suspend fun getSubscriptionsSnapshot(): List<SubscriptionEntity> = subscriptionDao.getAll()

    suspend fun createPlaylist(title: String, description: String = "", initialVideo: Video? = null): PlaylistEntity {
        val playlist = PlaylistEntity(
            id = "local_${UUID.randomUUID().toString().take(8)}",
            title = title.trim().ifBlank { "Playlist" },
            description = description.trim(),
            thumbnailUrl = initialVideo?.thumbnailUrl.orEmpty(),
        )
        playlistDao.upsert(playlist)
        if (initialVideo != null) {
            addVideoToPlaylist(playlist.id, initialVideo)
        }
        return playlist
    }

    suspend fun addVideoToPlaylist(playlistId: String, video: Video) {
        ensureVideoStored(video)
        playlistDao.addVideo(PlaylistVideoCrossRef(playlistId = playlistId, videoId = video.id))
        playlistDao.getById(playlistId)?.let { existing ->
            playlistDao.upsert(
                existing.copy(
                    thumbnailUrl = existing.thumbnailUrl.ifBlank { video.thumbnailUrl },
                    updatedAt = System.currentTimeMillis(),
                )
            )
        }
    }

    suspend fun removeVideoFromPlaylist(playlistId: String, videoId: String) {
        playlistDao.removeVideo(playlistId, videoId)
    }

    suspend fun deletePlaylist(playlistId: String) {
        playlistDao.clearPlaylistVideos(playlistId)
        playlistDao.deletePlaylist(playlistId)
    }

    suspend fun getPlaylist(playlistId: String): PlaylistEntity? = playlistDao.getById(playlistId)

    suspend fun saveSearchQuery(query: String) {
        val clean = query.trim()
        if (clean.isNotEmpty()) {
            searchHistoryDao.insert(SearchHistoryEntity(query = clean, searchedAt = System.currentTimeMillis()))
        }
    }

    suspend fun removeSearchQuery(query: String) = searchHistoryDao.delete(query)
    suspend fun clearSearchHistory() = searchHistoryDao.clear()

    suspend fun markDownloaded(video: Video, path: String, quality: String, sizeBytes: Long) {
        ensureVideoStored(video)
        videoDao.updateDownload(
            videoId = video.id,
            path = path,
            quality = quality,
            downloadedAt = System.currentTimeMillis(),
            sizeBytes = sizeBytes,
        )
    }

    suspend fun deleteDownload(videoId: String) {
        val entity = videoDao.getById(videoId)
        val path = entity?.downloadedPath
        if (!path.isNullOrBlank()) {
            runCatching { File(path).delete() }
        }
        videoDao.updateDownload(videoId, null, null, 0L, 0L)
    }

    suspend fun getDownloadedFilePath(videoId: String): String? {
        val path = videoDao.getById(videoId)?.downloadedPath ?: return null
        val file = File(path)
        return if (file.exists() && file.length() > 0L) path else null
    }
}
