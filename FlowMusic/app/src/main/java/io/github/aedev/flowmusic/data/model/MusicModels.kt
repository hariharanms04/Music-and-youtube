package io.github.aedev.flowmusic.data.model

import io.github.aedev.flowmusic.utils.ThumbnailUrlResolver
import kotlinx.serialization.Serializable

enum class MusicItemType { SONG, ALBUM, PLAYLIST, ARTIST }

@Serializable
data class MusicArtist(
    val name: String,
    val id: String? = null,
)

@Serializable
data class MusicTrack(
    val videoId: String,
    val title: String,
    val artist: String,
    val thumbnailUrl: String,
    val duration: Int,
    val views: Long = 0,
    val album: String = "",
    val channelId: String = "",
    val isExplicit: Boolean = false,
    val albumId: String? = null,
    val artists: List<MusicArtist> = emptyList(),
    val itemType: MusicItemType = MusicItemType.SONG,
    val isLocal: Boolean = false,
    val localUri: String? = null,
    val setVideoId: String? = null,
) {
    val highResThumbnailUrl: String
        get() = ThumbnailUrlResolver.resolveMusicThumbnail(videoId, thumbnailUrl, 1080)

    val listThumbnailUrl: String
        get() = ThumbnailUrlResolver.resolveMusicThumbnail(videoId, thumbnailUrl, 256)

    val formattedDuration: String
        get() {
            if (duration <= 0) return ""
            val mins = duration / 60
            val secs = duration % 60
            return "$mins:${secs.toString().padStart(2, '0')}"
        }
}

@Serializable
data class MusicPlaylist(
    val id: String,
    val title: String,
    val thumbnailUrl: String,
    val trackCount: Int = 0,
    val author: String = "",
    val authorId: String? = null,
    val isAlbum: Boolean = false,
    val year: Int? = null,
)

data class PlaylistDetails(
    val id: String,
    val title: String,
    val thumbnailUrl: String,
    val author: String,
    val authorId: String? = null,
    val trackCount: Int,
    val description: String? = null,
    val durationText: String? = null,
    val dateText: String? = null,
    val isAlbum: Boolean = false,
    val isExplicit: Boolean = false,
    val tracks: List<MusicTrack> = emptyList(),
    val continuation: String? = null,
    val otherVersions: List<MusicPlaylist> = emptyList(),
)

data class ArtistRelease(
    val id: String,
    val title: String,
    val thumbnailUrl: String,
    val year: String? = null,
    val subtitle: String? = null,
    val isAlbum: Boolean = true,
)

data class ArtistDetails(
    val name: String,
    val channelId: String,
    val thumbnailUrl: String,
    val subscriberCountText: String? = null,
    val monthlyListenersText: String? = null,
    val description: String? = null,
    val topTracks: List<MusicTrack> = emptyList(),
    val albums: List<ArtistRelease> = emptyList(),
    val singles: List<ArtistRelease> = emptyList(),
    val featuredOn: List<MusicPlaylist> = emptyList(),
    val similarArtists: List<ArtistItemUi> = emptyList(),
    val songsBrowseId: String? = null,
    val songsBrowseParams: String? = null,
    val albumsBrowseId: String? = null,
    val albumsBrowseParams: String? = null,
)

@Serializable
data class ArtistItemUi(
    val id: String,
    val name: String,
    val thumbnailUrl: String,
    val subtitle: String? = null,
)

data class HomeChip(
    val title: String,
    val browseId: String?,
    val params: String?,
)

data class HomeShelf(
    val title: String,
    val tracks: List<MusicTrack> = emptyList(),
    val playlists: List<MusicPlaylist> = emptyList(),
    val artists: List<ArtistItemUi> = emptyList(),
    val browseId: String? = null,
    val params: String? = null,
)

data class MoodGenreUi(
    val title: String,
    val browseId: String,
    val params: String?,
    val stripeColor: Long,
)

data class MusicHomeFeed(
    val chips: List<HomeChip> = emptyList(),
    val shelves: List<HomeShelf> = emptyList(),
    val moods: List<MoodGenreUi> = emptyList(),
    val newReleases: List<MusicPlaylist> = emptyList(),
    val chartTracks: List<MusicTrack> = emptyList(),
    val continuation: String? = null,
)

data class MusicSearchResults(
    val songs: List<MusicTrack> = emptyList(),
    val albums: List<MusicPlaylist> = emptyList(),
    val playlists: List<MusicPlaylist> = emptyList(),
    val artists: List<ArtistItemUi> = emptyList(),
    val topTrack: MusicTrack? = null,
    val topPlaylist: MusicPlaylist? = null,
    val topArtist: ArtistItemUi? = null,
)
