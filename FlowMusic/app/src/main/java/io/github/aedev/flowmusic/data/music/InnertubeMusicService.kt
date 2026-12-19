package io.github.aedev.flowmusic.data.music

import io.github.aedev.flowmusic.data.model.ArtistDetails
import io.github.aedev.flowmusic.data.model.ArtistItemUi
import io.github.aedev.flowmusic.data.model.ArtistRelease
import io.github.aedev.flowmusic.data.model.HomeChip
import io.github.aedev.flowmusic.data.model.HomeShelf
import io.github.aedev.flowmusic.data.model.MoodGenreUi
import io.github.aedev.flowmusic.data.model.MusicArtist
import io.github.aedev.flowmusic.data.model.MusicHomeFeed
import io.github.aedev.flowmusic.data.model.MusicPlaylist
import io.github.aedev.flowmusic.data.model.MusicSearchResults
import io.github.aedev.flowmusic.data.model.MusicTrack
import io.github.aedev.flowmusic.data.model.PlaylistDetails
import io.github.aedev.flowmusic.innertube.YouTube
import io.github.aedev.flowmusic.innertube.YouTube.SearchFilter
import io.github.aedev.flowmusic.innertube.models.AlbumItem
import io.github.aedev.flowmusic.innertube.models.ArtistItem
import io.github.aedev.flowmusic.innertube.models.BrowseEndpoint
import io.github.aedev.flowmusic.innertube.models.PlaylistItem
import io.github.aedev.flowmusic.innertube.models.SearchSuggestions
import io.github.aedev.flowmusic.innertube.models.SongItem
import io.github.aedev.flowmusic.innertube.models.WatchEndpoint
import io.github.aedev.flowmusic.innertube.models.YTItem
import io.github.aedev.flowmusic.innertube.pages.ArtistSectionKind
import io.github.aedev.flowmusic.innertube.pages.ChartsPage
import io.github.aedev.flowmusic.innertube.pages.SearchSummaryKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

object InnertubeMusicService {

    suspend fun fetchHomeFeed(
        browseId: String = "FEmusic_home",
        params: String? = null,
    ): MusicHomeFeed =
        withContext(Dispatchers.IO) {
            coroutineScope {
                val homeDeferred = async { YouTube.home(browseId = browseId, params = params).getOrNull() }
                val exploreDeferred = async {
                    if (params == null) YouTube.explore().getOrNull() else null
                }
                val chartsDeferred = async {
                    if (params == null) YouTube.getChartsPage().getOrNull() else null
                }

                val home = homeDeferred.await()
                val explore = exploreDeferred.await()
                val charts = chartsDeferred.await()

                val chips = home?.chips.orEmpty().map { chip ->
                    HomeChip(
                        title = chip.title,
                        browseId = chip.endpoint?.browseId,
                        params = chip.endpoint?.params,
                    )
                }

                val shelves = home?.sections.orEmpty().mapNotNull { section ->
                    val tracks = section.items.filterIsInstance<SongItem>().map { it.toMusicTrack() }
                    val playlists = section.items.mapNotNull { item ->
                        when (item) {
                            is AlbumItem -> item.toMusicPlaylist()
                            is PlaylistItem -> item.toMusicPlaylist()
                            else -> null
                        }
                    }
                    val artists = section.items.filterIsInstance<ArtistItem>().map { it.toArtistItemUi() }
                    if (tracks.isEmpty() && playlists.isEmpty() && artists.isEmpty()) {
                        null
                    } else {
                        HomeShelf(
                            title = section.title,
                            tracks = tracks,
                            playlists = playlists,
                            artists = artists,
                            browseId = section.endpoint?.browseId,
                            params = section.endpoint?.params,
                        )
                    }
                }

                val moods = explore?.moodAndGenres.orEmpty().map { item ->
                    MoodGenreUi(
                        title = item.title,
                        browseId = item.endpoint.browseId,
                        params = item.endpoint.params,
                        stripeColor = item.stripeColor,
                    )
                }

                val newReleases = explore?.newReleaseAlbums.orEmpty().map { it.toMusicPlaylist() }

                val chartTracks = charts?.sections.orEmpty()
                    .filter { it.chartType == ChartsPage.ChartType.SONGS }
                    .flatMap { it.items }
                    .filterIsInstance<SongItem>()
                    .map { it.toMusicTrack() }

                MusicHomeFeed(
                    chips = chips,
                    shelves = shelves,
                    moods = moods,
                    newReleases = newReleases,
                    chartTracks = chartTracks,
                    continuation = home?.continuation,
                )
            }
        }

    suspend fun fetchMoodsAndGenres(): List<Pair<String, List<MoodGenreUi>>> =
        withContext(Dispatchers.IO) {
            runCatching {
                YouTube.moodAndGenres().getOrNull().orEmpty().map { group ->
                    group.title to group.items.map { item ->
                        MoodGenreUi(
                            title = item.title,
                            browseId = item.endpoint.browseId,
                            params = item.endpoint.params,
                            stripeColor = item.stripeColor,
                        )
                    }
                }
            }.getOrDefault(emptyList())
        }

    suspend fun browseMoodOrGenre(browseId: String, params: String?): Pair<String?, List<HomeShelf>> =
        withContext(Dispatchers.IO) {
            val result = YouTube.browse(browseId, params).getOrNull() ?: return@withContext null to emptyList()
            val shelves = result.items.mapNotNull { section ->
                val tracks = section.items.filterIsInstance<SongItem>().map { it.toMusicTrack() }
                val playlists = section.items.mapNotNull { item ->
                    when (item) {
                        is AlbumItem -> item.toMusicPlaylist()
                        is PlaylistItem -> item.toMusicPlaylist()
                        else -> null
                    }
                }
                val artists = section.items.filterIsInstance<ArtistItem>().map { it.toArtistItemUi() }
                if (tracks.isEmpty() && playlists.isEmpty() && artists.isEmpty()) {
                    null
                } else {
                    HomeShelf(
                        title = section.title.orEmpty(),
                        tracks = tracks,
                        playlists = playlists,
                        artists = artists,
                    )
                }
            }
            result.title to shelves
        }

    data class LiveSearchBundle(
        val queries: List<String> = emptyList(),
        val songs: List<MusicTrack> = emptyList(),
        val artists: List<ArtistItemUi> = emptyList(),
        val playlists: List<MusicPlaylist> = emptyList(),
    )

    suspend fun searchSuggestions(query: String): SearchSuggestions? =
        withContext(Dispatchers.IO) {
            YouTube.searchSuggestions(query).getOrNull()
        }

    suspend fun fetchLiveSearchSuggestions(query: String): LiveSearchBundle =
        withContext(Dispatchers.IO) {
            coroutineScope {
                val sugDeferred = async { YouTube.searchSuggestions(query).getOrNull() }
                val songsDeferred = async { runCatching { searchSongs(query) }.getOrDefault(emptyList()) }

                val sug = sugDeferred.await()
                val directSongs = songsDeferred.await()

                val recItems = sug?.recommendedItems.orEmpty()
                val sugSongs = recItems.filterIsInstance<SongItem>().map { it.toMusicTrack() }
                val sugArtists = recItems.filterIsInstance<ArtistItem>().map { it.toArtistItemUi() }
                val sugPlaylists = recItems.mapNotNull { item ->
                    when (item) {
                        is AlbumItem -> item.toMusicPlaylist()
                        is PlaylistItem -> item.toMusicPlaylist()
                        else -> null
                    }
                }

                var combinedSongs = (sugSongs + directSongs).distinctBy { it.videoId }
                val topQuery = sug?.queries?.firstOrNull()
                if (combinedSongs.size < 4 && !topQuery.isNullOrBlank() && !topQuery.equals(query, ignoreCase = true)) {
                    val extraSongs = runCatching { searchSongs(topQuery) }.getOrDefault(emptyList())
                    combinedSongs = (combinedSongs + extraSongs).distinctBy { it.videoId }
                }

                LiveSearchBundle(
                    queries = sug?.queries.orEmpty().distinct(),
                    songs = combinedSongs.take(10),
                    artists = sugArtists.distinctBy { it.id }.take(2),
                    playlists = sugPlaylists.distinctBy { it.id }.take(2),
                )
            }
        }

    suspend fun searchSongs(query: String): List<MusicTrack> =
        withContext(Dispatchers.IO) {
            YouTube.search(query, SearchFilter.FILTER_SONG)
                .getOrNull()
                ?.items
                .orEmpty()
                .filterIsInstance<SongItem>()
                .map { it.toMusicTrack() }
        }

    suspend fun searchAll(query: String): MusicSearchResults =
        withContext(Dispatchers.IO) {
            coroutineScope {
                val summaryDeferred = async { YouTube.searchSummary(query).getOrNull() }
                val songsDeferred = async { YouTube.search(query, SearchFilter.FILTER_SONG).getOrNull() }
                val albumsDeferred = async { YouTube.search(query, SearchFilter.FILTER_ALBUM).getOrNull() }
                val artistsDeferred = async { YouTube.search(query, SearchFilter.FILTER_ARTIST).getOrNull() }
                val playlistsDeferred = async { YouTube.search(query, SearchFilter.FILTER_COMMUNITY_PLAYLIST).getOrNull() }

                val summary = summaryDeferred.await()
                val topItems = summary?.summaries?.firstOrNull { it.kind == SearchSummaryKind.TOP_RESULT }?.items.orEmpty()

                val songs = songsDeferred.await()?.items.orEmpty()
                    .filterIsInstance<SongItem>()
                    .map { it.toMusicTrack() }
                    .ifEmpty {
                        summary?.summaries.orEmpty()
                            .flatMap { it.items }
                            .filterIsInstance<SongItem>()
                            .map { it.toMusicTrack() }
                    }

                val albums = albumsDeferred.await()?.items.orEmpty()
                    .filterIsInstance<AlbumItem>()
                    .map { it.toMusicPlaylist() }

                val artists = artistsDeferred.await()?.items.orEmpty()
                    .filterIsInstance<ArtistItem>()
                    .map { it.toArtistItemUi() }

                val playlists = playlistsDeferred.await()?.items.orEmpty()
                    .filterIsInstance<PlaylistItem>()
                    .map { it.toMusicPlaylist() }

                MusicSearchResults(
                    songs = songs,
                    albums = albums,
                    playlists = playlists,
                    artists = artists,
                    topTrack = topItems.filterIsInstance<SongItem>().firstOrNull()?.toMusicTrack() ?: songs.firstOrNull(),
                    topPlaylist = topItems.mapNotNull {
                        when (it) {
                            is AlbumItem -> it.toMusicPlaylist()
                            is PlaylistItem -> it.toMusicPlaylist()
                            else -> null
                        }
                    }.firstOrNull(),
                    topArtist = topItems.filterIsInstance<ArtistItem>().firstOrNull()?.toArtistItemUi(),
                )
            }
        }

    suspend fun getAlbumOrPlaylistDetails(id: String, isAlbumHint: Boolean = false): PlaylistDetails? =
        withContext(Dispatchers.IO) {
            val cleanId = id.removePrefix("VL")
            val tryAlbumFirst = isAlbumHint || cleanId.startsWith("MPRE") || cleanId.startsWith("OLAK")
            if (tryAlbumFirst) {
                val album = YouTube.album(cleanId).getOrNull()
                if (album != null) {
                    return@withContext PlaylistDetails(
                        id = album.album.browseId,
                        title = album.album.title,
                        thumbnailUrl = album.album.thumbnail,
                        author = album.album.artists.orEmpty().joinToString(", ") { it.name },
                        authorId = album.album.artists?.firstOrNull()?.id,
                        trackCount = album.songs.size,
                        durationText = album.durationText,
                        dateText = album.album.year?.toString(),
                        isAlbum = true,
                        isExplicit = album.album.explicit,
                        tracks = album.songs.map { it.toMusicTrack() },
                        otherVersions = album.otherVersions.map { it.toMusicPlaylist() },
                    )
                }
            }

            val playlist = YouTube.playlist(cleanId).getOrNull() ?: return@withContext null
            PlaylistDetails(
                id = playlist.playlist.id,
                title = playlist.playlist.title,
                thumbnailUrl = playlist.playlist.thumbnail.orEmpty(),
                author = playlist.playlist.author?.name.orEmpty(),
                authorId = playlist.playlist.author?.id,
                trackCount = playlist.trackCount ?: playlist.songs.size,
                durationText = playlist.playlist.songCountText,
                isAlbum = false,
                tracks = playlist.songs.map { it.toMusicTrack() },
                continuation = playlist.songsContinuation ?: playlist.continuation,
            )
        }

    suspend fun loadMorePlaylistTracks(continuation: String): Pair<List<MusicTrack>, String?> =
        withContext(Dispatchers.IO) {
            val page = YouTube.playlistContinuation(continuation).getOrNull() ?: return@withContext emptyList<MusicTrack>() to null
            page.songs.map { it.toMusicTrack() } to page.continuation
        }

    suspend fun getArtistDetails(channelId: String): ArtistDetails? =
        withContext(Dispatchers.IO) {
            val page = YouTube.artist(channelId).getOrNull() ?: return@withContext null
            val topSection = page.sections.firstOrNull { it.kind == ArtistSectionKind.TOP_SONGS }
            val albumsSection = page.sections.firstOrNull { it.kind == ArtistSectionKind.ALBUMS }
            val singlesSection = page.sections.firstOrNull { it.kind == ArtistSectionKind.SINGLES }
            val featuredSection = page.sections.firstOrNull { it.kind == ArtistSectionKind.FEATURED_ON || it.kind == ArtistSectionKind.ARTIST_PLAYLISTS }
            val relatedSection = page.sections.firstOrNull { it.kind == ArtistSectionKind.RELATED_ARTISTS }

            ArtistDetails(
                name = page.artist.title,
                channelId = page.artist.id,
                thumbnailUrl = page.artist.thumbnail.orEmpty(),
                subscriberCountText = page.subscriberCountText ?: page.artist.subscriberCountText,
                monthlyListenersText = page.monthlyListenersText,
                description = page.description,
                topTracks = topSection?.items.orEmpty().filterIsInstance<SongItem>().map { it.toMusicTrack() },
                albums = albumsSection?.items.orEmpty().filterIsInstance<AlbumItem>().map {
                    ArtistRelease(
                        id = it.browseId,
                        title = it.title,
                        thumbnailUrl = it.thumbnail,
                        year = it.year?.toString(),
                        isAlbum = true,
                    )
                },
                singles = singlesSection?.items.orEmpty().filterIsInstance<AlbumItem>().map {
                    ArtistRelease(
                        id = it.browseId,
                        title = it.title,
                        thumbnailUrl = it.thumbnail,
                        year = it.year?.toString(),
                        isAlbum = false,
                    )
                },
                featuredOn = featuredSection?.items.orEmpty().mapNotNull {
                    when (it) {
                        is PlaylistItem -> it.toMusicPlaylist()
                        is AlbumItem -> it.toMusicPlaylist()
                        else -> null
                    }
                },
                similarArtists = relatedSection?.items.orEmpty().filterIsInstance<ArtistItem>().map { it.toArtistItemUi() },
                songsBrowseId = topSection?.moreEndpoint?.browseId,
                songsBrowseParams = topSection?.moreEndpoint?.params,
                albumsBrowseId = albumsSection?.moreEndpoint?.browseId,
                albumsBrowseParams = albumsSection?.moreEndpoint?.params,
            )
        }

    suspend fun getArtistMoreTracks(browseId: String, params: String?): List<MusicTrack> =
        withContext(Dispatchers.IO) {
            YouTube.artistItems(BrowseEndpoint(browseId = browseId, params = params))
                .getOrNull()
                ?.items
                .orEmpty()
                .filterIsInstance<SongItem>()
                .map { it.toMusicTrack() }
        }

    suspend fun getRelatedRadioTracks(videoId: String): List<MusicTrack> =
        withContext(Dispatchers.IO) {
            val nextResult = YouTube.next(WatchEndpoint(videoId = videoId)).getOrNull()
            val fromNext = nextResult?.items.orEmpty()
                .filter { it.id != videoId }
                .map { it.toMusicTrack() }
            if (fromNext.isNotEmpty()) return@withContext fromNext

            val relatedEndpoint = nextResult?.relatedEndpoint ?: return@withContext emptyList()
            YouTube.related(relatedEndpoint).getOrNull()?.songs.orEmpty()
                .filter { it.id != videoId }
                .map { it.toMusicTrack() }
        }

    fun SongItem.toMusicTrack(): MusicTrack =
        MusicTrack(
            videoId = id,
            title = title,
            artist = artists.joinToString(", ") { it.name }.ifBlank { "Unknown Artist" },
            thumbnailUrl = thumbnail,
            duration = duration ?: 0,
            album = album?.name.orEmpty(),
            channelId = artists.firstOrNull()?.id.orEmpty(),
            isExplicit = explicit,
            albumId = album?.id,
            artists = artists.map { MusicArtist(name = it.name, id = it.id) },
            setVideoId = setVideoId,
        )

    fun AlbumItem.toMusicPlaylist(): MusicPlaylist =
        MusicPlaylist(
            id = browseId,
            title = title,
            thumbnailUrl = thumbnail,
            author = artists.orEmpty().joinToString(", ") { it.name },
            authorId = artists?.firstOrNull()?.id,
            isAlbum = true,
            year = year,
        )

    fun PlaylistItem.toMusicPlaylist(): MusicPlaylist =
        MusicPlaylist(
            id = id,
            title = title,
            thumbnailUrl = thumbnail.orEmpty(),
            author = author?.name.orEmpty(),
            authorId = author?.id,
            isAlbum = false,
        )

    fun ArtistItem.toArtistItemUi(): ArtistItemUi =
        ArtistItemUi(
            id = id,
            name = title,
            thumbnailUrl = thumbnail.orEmpty(),
            subtitle = subscriberCountText,
        )

    fun convertYtItemToMusicTrack(item: YTItem): MusicTrack? = (item as? SongItem)?.toMusicTrack()
}
