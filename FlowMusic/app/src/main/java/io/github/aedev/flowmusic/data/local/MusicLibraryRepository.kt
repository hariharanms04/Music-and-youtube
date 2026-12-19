package io.github.aedev.flowmusic.data.local

import io.github.aedev.flowmusic.data.model.MusicArtist
import io.github.aedev.flowmusic.data.model.MusicPlaylist
import io.github.aedev.flowmusic.data.model.MusicTrack
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class UserPlaylistUi(
    val playlist: MusicPlaylist,
    val tracks: List<MusicTrack>,
)

@Singleton
class MusicLibraryRepository
    @Inject
    constructor(
        private val trackDao: TrackDao,
        private val playlistDao: PlaylistDao,
        private val searchHistoryDao: SearchHistoryDao,
    ) {
        val likedTracks: Flow<List<MusicTrack>> =
            trackDao.observeLikedTracks().map { list -> list.map { it.toMusicTrack() } }

        val recentHistory: Flow<List<MusicTrack>> =
            trackDao.observeRecentHistory(100).map { list -> list.map { it.toMusicTrack() } }

        val downloadedTracks: Flow<List<MusicTrack>> =
            trackDao.observeDownloadedTracks().map { list ->
                list.filter { entity ->
                    val path = entity.downloadedPath
                    !path.isNullOrBlank() && File(path).exists()
                }.map { it.toMusicTrack() }
            }

        val playlists: Flow<List<UserPlaylistUi>> =
            playlistDao.observePlaylistsWithTracks().map { rows ->
                rows.map { row ->
                    val tracks = row.tracks.map { it.toMusicTrack() }
                    UserPlaylistUi(
                        playlist = MusicPlaylist(
                            id = row.playlist.id,
                            title = row.playlist.name,
                            thumbnailUrl = row.playlist.coverUrl ?: tracks.firstOrNull()?.thumbnailUrl.orEmpty(),
                            trackCount = tracks.size,
                            author = "You",
                        ),
                        tracks = tracks,
                    )
                }
            }

        val searchHistory: Flow<List<String>> =
            searchHistoryDao.observeRecent().map { list -> list.map { it.query } }

        fun observeIsLiked(videoId: String): Flow<Boolean> =
            trackDao.observeIsLiked(videoId).map { it == true }

        suspend fun isLiked(videoId: String): Boolean =
            trackDao.getById(videoId)?.isLiked == true

        suspend fun toggleLike(track: MusicTrack): Boolean {
            ensureTrack(track)
            val currentlyLiked = trackDao.getById(track.videoId)?.isLiked == true
            val newLiked = !currentlyLiked
            trackDao.setLiked(
                videoId = track.videoId,
                liked = newLiked,
                likedAt = if (newLiked) System.currentTimeMillis() else null,
            )
            return newLiked
        }

        suspend fun recordPlay(track: MusicTrack) {
            ensureTrack(track)
            trackDao.markPlayed(track.videoId, System.currentTimeMillis())
        }

        suspend fun getDownloadedPath(videoId: String): String? {
            val path = trackDao.getDownloadedPath(videoId) ?: return null
            return path.takeIf { File(it).exists() }
        }

        suspend fun markDownloaded(track: MusicTrack, filePath: String) {
            ensureTrack(track)
            trackDao.setDownloadPath(track.videoId, filePath, System.currentTimeMillis())
        }

        suspend fun removeDownload(videoId: String) {
            val existing = trackDao.getDownloadedPath(videoId)
            if (!existing.isNullOrBlank()) {
                runCatching { File(existing).delete() }
            }
            trackDao.setDownloadPath(videoId, null, null)
        }

        suspend fun createPlaylist(name: String, initialTrack: MusicTrack? = null): String {
            val id = "local_pl_${UUID.randomUUID()}"
            playlistDao.upsertPlaylist(
                PlaylistEntity(
                    id = id,
                    name = name.trim().ifBlank { "My Playlist" },
                    coverUrl = initialTrack?.thumbnailUrl,
                ),
            )
            if (initialTrack != null) {
                addTrackToPlaylist(id, initialTrack)
            }
            return id
        }

        suspend fun renamePlaylist(playlistId: String, newName: String) {
            playlistDao.renamePlaylist(playlistId, newName.trim())
        }

        suspend fun deletePlaylist(playlistId: String) {
            playlistDao.deletePlaylist(playlistId)
        }

        suspend fun addTrackToPlaylist(playlistId: String, track: MusicTrack) {
            ensureTrack(track)
            val pos = playlistDao.nextPosition(playlistId)
            playlistDao.addTrackCrossRef(
                PlaylistTrackCrossRef(
                    playlistId = playlistId,
                    videoId = track.videoId,
                    position = pos,
                ),
            )
        }

        suspend fun removeTrackFromPlaylist(playlistId: String, videoId: String) {
            playlistDao.removeTrackCrossRef(playlistId, videoId)
        }

        fun observePlaylist(playlistId: String): Flow<UserPlaylistUi?> =
            playlistDao.observePlaylistWithTracks(playlistId).map { row ->
                row?.let {
                    val tracks = it.tracks.map { entity -> entity.toMusicTrack() }
                    UserPlaylistUi(
                        playlist = MusicPlaylist(
                            id = it.playlist.id,
                            title = it.playlist.name,
                            thumbnailUrl = it.playlist.coverUrl ?: tracks.firstOrNull()?.thumbnailUrl.orEmpty(),
                            trackCount = tracks.size,
                            author = "You",
                        ),
                        tracks = tracks,
                    )
                }
            }

        suspend fun saveSearchQuery(query: String) {
            val trimmed = query.trim()
            if (trimmed.isNotEmpty()) {
                searchHistoryDao.upsert(SearchHistoryEntity(query = trimmed))
            }
        }

        suspend fun deleteSearchQuery(query: String) {
            searchHistoryDao.delete(query)
        }

        suspend fun clearSearchHistory() {
            searchHistoryDao.clearAll()
        }

        suspend fun clearListeningHistory() {
            trackDao.clearHistory()
        }

        private suspend fun ensureTrack(track: MusicTrack) {
            val existing = trackDao.getById(track.videoId)
            if (existing == null) {
                trackDao.insertIfMissing(track.toEntity())
            } else {
                trackDao.upsert(
                    existing.copy(
                        title = track.title.ifBlank { existing.title },
                        artist = track.artist.ifBlank { existing.artist },
                        album = track.album.ifBlank { existing.album },
                        albumId = track.albumId ?: existing.albumId,
                        channelId = track.channelId.ifBlank { existing.channelId },
                        thumbnailUrl = track.thumbnailUrl.ifBlank { existing.thumbnailUrl },
                        duration = if (track.duration > 0) track.duration else existing.duration,
                        isExplicit = track.isExplicit || existing.isExplicit,
                    ),
                )
            }
        }

        private fun MusicTrack.toEntity(): TrackEntity =
            TrackEntity(
                videoId = videoId,
                title = title,
                artist = artist,
                album = album,
                albumId = albumId,
                channelId = channelId,
                thumbnailUrl = thumbnailUrl,
                duration = duration,
                isExplicit = isExplicit,
                isLocal = isLocal,
                localUri = localUri,
            )

        private fun TrackEntity.toMusicTrack(): MusicTrack =
            MusicTrack(
                videoId = videoId,
                title = title,
                artist = artist,
                thumbnailUrl = thumbnailUrl,
                duration = duration,
                album = album,
                channelId = channelId,
                isExplicit = isExplicit,
                albumId = albumId,
                artists = artist.split(",").map { MusicArtist(it.trim(), channelId.takeIf { id -> id.isNotBlank() }) },
                isLocal = isLocal,
                localUri = localUri,
            )
    }
