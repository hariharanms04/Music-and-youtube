package io.github.aedev.flowmusic.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.aedev.flowmusic.data.download.AudioDownloadManager
import io.github.aedev.flowmusic.data.local.AppThemeMode
import io.github.aedev.flowmusic.data.local.FlowMusicPreferences
import io.github.aedev.flowmusic.data.local.MusicLibraryRepository
import io.github.aedev.flowmusic.data.local.UserPlaylistUi
import io.github.aedev.flowmusic.data.localmedia.LocalAudioRepository
import io.github.aedev.flowmusic.data.model.ArtistDetails
import io.github.aedev.flowmusic.data.model.ArtistItemUi
import io.github.aedev.flowmusic.data.model.HomeChip
import io.github.aedev.flowmusic.data.model.HomeShelf
import io.github.aedev.flowmusic.data.model.MoodGenreUi
import io.github.aedev.flowmusic.data.model.MusicHomeFeed
import io.github.aedev.flowmusic.data.model.MusicPlaylist
import io.github.aedev.flowmusic.data.model.MusicSearchResults
import io.github.aedev.flowmusic.data.model.MusicTrack
import io.github.aedev.flowmusic.data.model.PlaylistDetails
import io.github.aedev.flowmusic.data.music.InnertubeMusicService
import io.github.aedev.flowmusic.innertube.models.SearchSuggestions
import io.github.aedev.flowmusic.player.MusicPlayerController
import io.github.aedev.flowmusic.player.stream.AudioQuality
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class PlayerViewModel
    @Inject
    constructor(
        val player: MusicPlayerController,
        private val libraryRepository: MusicLibraryRepository,
        private val downloadManager: AudioDownloadManager,
        private val preferences: FlowMusicPreferences,
    ) : ViewModel() {

        val isCurrentTrackLiked: StateFlow<Boolean> =
            player.currentTrack
                .flatMapLatest { track ->
                    if (track == null) flowOf(false) else libraryRepository.observeIsLiked(track.videoId)
                }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

        val likedIds: StateFlow<Set<String>> =
            libraryRepository.likedTracks
                .map { tracks -> tracks.mapTo(HashSet()) { it.videoId } }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

        val downloadedIds: StateFlow<Set<String>> =
            libraryRepository.downloadedTracks
                .map { tracks -> tracks.mapTo(HashSet()) { it.videoId } }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

        val downloadProgress: StateFlow<Map<String, Float>> = downloadManager.progress

        val userPlaylists: StateFlow<List<UserPlaylistUi>> =
            libraryRepository.playlists.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

        val dynamicPlayerTheme: StateFlow<Boolean> =
            preferences.dynamicPlayerTheme.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

        val lyricsOffsetMs: StateFlow<Long> =
            preferences.lyricsOffsetMs.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)

        fun toggleLike(track: MusicTrack) {
            viewModelScope.launch {
                libraryRepository.toggleLike(track)
            }
        }

        fun downloadTrack(track: MusicTrack) {
            downloadManager.download(track)
        }

        fun removeDownload(videoId: String) {
            downloadManager.remove(videoId)
        }

        fun addToPlaylist(playlistId: String, track: MusicTrack) {
            viewModelScope.launch {
                libraryRepository.addTrackToPlaylist(playlistId, track)
            }
        }

        fun createPlaylistAndAdd(name: String, track: MusicTrack) {
            viewModelScope.launch {
                libraryRepository.createPlaylist(name, initialTrack = track)
            }
        }

        fun adjustLyricsOffset(deltaMs: Long) {
            val next = (lyricsOffsetMs.value + deltaMs).coerceIn(-10_000L, 10_000L)
            viewModelScope.launch {
                preferences.setLyricsOffsetMs(next)
            }
        }
    }

data class HomeUiState(
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val selectedChip: HomeChip? = null,
    val feed: MusicHomeFeed = MusicHomeFeed(),
    val personalizedShelves: List<HomeShelf> = emptyList(),
    val error: String? = null,
)

@HiltViewModel
class HomeViewModel
    @Inject
    constructor(
        libraryRepository: MusicLibraryRepository,
        localAudioRepository: LocalAudioRepository,
        private val playerController: MusicPlayerController,
    ) : ViewModel() {

        private val _uiState = MutableStateFlow(HomeUiState())
        val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

        private val relatedCache = ConcurrentHashMap<String, List<MusicTrack>>()

        val recentTracks: StateFlow<List<MusicTrack>> =
            libraryRepository.recentHistory.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

        val likedTracks: StateFlow<List<MusicTrack>> =
            libraryRepository.likedTracks.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

        val localTracks: StateFlow<List<MusicTrack>> = localAudioRepository.tracks

        init {
            loadHome(isRefresh = false)
            observePersonalizedSeeds()
        }

        private fun observePersonalizedSeeds() {
            viewModelScope.launch {
                combine(
                    playerController.currentTrack,
                    recentTracks,
                    likedTracks,
                ) { active, recent, liked ->
                    Triple(active, recent.take(5), liked.take(5))
                }
                    .debounce(350)
                    .distinctUntilChanged { old, new ->
                        old.first?.videoId == new.first?.videoId &&
                            old.second.firstOrNull()?.videoId == new.second.firstOrNull()?.videoId &&
                            old.third.firstOrNull()?.videoId == new.third.firstOrNull()?.videoId
                    }
                    .collect { (active, recent, liked) ->
                        refreshPersonalizedRecommendations(active, recent, liked)
                    }
            }
        }

        private suspend fun refreshPersonalizedRecommendations(
            active: MusicTrack?,
            recent: List<MusicTrack>,
            liked: List<MusicTrack>,
        ) {
            val primarySeed = active ?: recent.firstOrNull() ?: liked.firstOrNull() ?: return
            val secondarySeed = (recent + liked).firstOrNull {
                it.videoId != primarySeed.videoId && !it.artist.equals(primarySeed.artist, ignoreCase = true)
            }

            coroutineScope {
                val primaryDeferred = async { fetchRelatedForSeed(primarySeed) }
                val secondaryDeferred = async { secondarySeed?.let { fetchRelatedForSeed(it) }.orEmpty() }

                val primaryRelated = primaryDeferred.await()
                val secondaryRelated = secondaryDeferred.await()

                val shelves = buildList {
                    if (primaryRelated.isNotEmpty()) {
                        add(
                            HomeShelf(
                                title = "More like ${primarySeed.title}",
                                tracks = primaryRelated.take(12),
                            ),
                        )
                    }
                    val primaryIds = primaryRelated.mapTo(HashSet()) { it.videoId }
                    val blended = (secondaryRelated + primaryRelated.drop(6))
                        .filter { it.videoId != primarySeed.videoId && it.videoId !in primaryIds }
                        .distinctBy { it.videoId }
                        .take(15)
                    if (blended.isNotEmpty()) {
                        add(
                            HomeShelf(
                                title = "Recommended for you",
                                tracks = blended,
                            ),
                        )
                    }
                }

                if (shelves.isNotEmpty()) {
                    _uiState.update { it.copy(personalizedShelves = shelves) }
                }
            }
        }

        private suspend fun fetchRelatedForSeed(seed: MusicTrack): List<MusicTrack> {
            relatedCache[seed.videoId]?.let { return it }
            val resolvedId = if (seed.isLocal) {
                InnertubeMusicService.searchSongs("${seed.title} ${seed.artist}")
                    .firstOrNull()
                    ?.videoId
                    ?: return emptyList()
            } else {
                seed.videoId
            }
            val related = InnertubeMusicService.getRelatedRadioTracks(resolvedId)
                .filter { it.videoId != resolvedId }
                .distinctBy { it.videoId }
            if (related.isNotEmpty()) {
                relatedCache[seed.videoId] = related
            }
            return related
        }

        fun refresh() {
            relatedCache.clear()
            loadHome(isRefresh = true)
            viewModelScope.launch {
                refreshPersonalizedRecommendations(
                    playerController.currentTrack.value,
                    recentTracks.value.take(5),
                    likedTracks.value.take(5),
                )
            }
        }

        fun selectChip(chip: HomeChip?) {
            val current = _uiState.value.selectedChip
            val next = if (current == chip) null else chip
            _uiState.update { it.copy(selectedChip = next, isLoading = true, error = null) }
            loadHome(
                isRefresh = false,
                browseId = next?.browseId ?: "FEmusic_home",
                params = next?.params,
            )
        }

        private fun loadHome(
            isRefresh: Boolean,
            browseId: String = _uiState.value.selectedChip?.browseId ?: "FEmusic_home",
            params: String? = _uiState.value.selectedChip?.params,
        ) {
            viewModelScope.launch {
                _uiState.update {
                    it.copy(
                        isLoading = !isRefresh && it.feed.shelves.isEmpty(),
                        isRefreshing = isRefresh,
                        error = null,
                    )
                }
                runCatching {
                    InnertubeMusicService.fetchHomeFeed(browseId = browseId, params = params)
                }.onSuccess { feed ->
                    val preservedChips = if (params != null && _uiState.value.feed.chips.isNotEmpty()) {
                        _uiState.value.feed.chips
                    } else {
                        feed.chips
                    }
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            feed = feed.copy(chips = preservedChips),
                            error = if (feed.shelves.isEmpty() && feed.chartTracks.isEmpty()) "Couldn't load music feed" else null,
                        )
                    }
                }.onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            error = err.localizedMessage ?: "Network error",
                        )
                    }
                }
            }
        }
    }

data class SearchUiState(
    val query: String = "",
    val isSearching: Boolean = false,
    val isLoadingSuggestions: Boolean = false,
    val hasSubmitted: Boolean = false,
    val selectedFilter: String = "All",
    val suggestions: SearchSuggestions? = null,
    val suggestedQueries: List<String> = emptyList(),
    val suggestedSongs: List<MusicTrack> = emptyList(),
    val suggestedArtists: List<ArtistItemUi> = emptyList(),
    val suggestedPlaylists: List<MusicPlaylist> = emptyList(),
    val results: MusicSearchResults = MusicSearchResults(),
    val localMatches: List<MusicTrack> = emptyList(),
    val moodCategories: List<Pair<String, List<MoodGenreUi>>> = emptyList(),
)

@OptIn(FlowPreview::class)
@HiltViewModel
class SearchViewModel
    @Inject
    constructor(
        private val libraryRepository: MusicLibraryRepository,
        private val localAudioRepository: LocalAudioRepository,
    ) : ViewModel() {

        private val _query = MutableStateFlow("")
        private val _uiState = MutableStateFlow(SearchUiState())
        val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

        val searchHistory: StateFlow<List<String>> =
            libraryRepository.searchHistory.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

        val likedIds: StateFlow<Set<String>> =
            libraryRepository.likedTracks
                .map { list -> list.mapTo(HashSet()) { it.videoId } }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

        init {
            loadBrowseCategories()
            viewModelScope.launch {
                _query
                    .debounce(200)
                    .distinctUntilChanged()
                    .collectLatest { q ->
                        if (q.isBlank()) {
                            _uiState.update {
                                it.copy(
                                    isLoadingSuggestions = false,
                                    suggestions = null,
                                    suggestedQueries = emptyList(),
                                    suggestedSongs = emptyList(),
                                    suggestedArtists = emptyList(),
                                    suggestedPlaylists = emptyList(),
                                )
                            }
                        } else if (!_uiState.value.hasSubmitted) {
                            _uiState.update { it.copy(isLoadingSuggestions = true) }
                            val localMatching = localAudioRepository.tracks.value
                                .filter {
                                    it.title.contains(q, ignoreCase = true) ||
                                        it.artist.contains(q, ignoreCase = true)
                                }
                                .take(2)
                            val bundle = runCatching { InnertubeMusicService.fetchLiveSearchSuggestions(q) }.getOrNull()
                            if (!_uiState.value.hasSubmitted && _query.value == q) {
                                _uiState.update {
                                    it.copy(
                                        isLoadingSuggestions = false,
                                        suggestedQueries = bundle?.queries.orEmpty(),
                                        suggestedSongs = ((localMatching + (bundle?.songs.orEmpty())).distinctBy { s -> s.videoId }),
                                        suggestedArtists = bundle?.artists.orEmpty(),
                                        suggestedPlaylists = bundle?.playlists.orEmpty(),
                                    )
                                }
                            }
                        }
                    }
            }
        }

        private fun loadBrowseCategories() {
            viewModelScope.launch {
                val moods = InnertubeMusicService.fetchMoodsAndGenres()
                _uiState.update { it.copy(moodCategories = moods) }
            }
        }

        fun onQueryChange(newQuery: String) {
            _query.value = newQuery
            _uiState.update {
                it.copy(
                    query = newQuery,
                    hasSubmitted = false,
                )
            }
        }

        fun setFilter(filter: String) {
            _uiState.update { it.copy(selectedFilter = filter) }
        }

        fun submitSearch(queryOverride: String? = null) {
            val q = (queryOverride ?: _uiState.value.query).trim()
            if (q.isEmpty()) return
            _query.value = q
            _uiState.update { it.copy(query = q, isSearching = true, hasSubmitted = true) }

            viewModelScope.launch {
                libraryRepository.saveSearchQuery(q)
                val local = localAudioRepository.tracks.value.filter {
                    it.title.contains(q, ignoreCase = true) ||
                        it.artist.contains(q, ignoreCase = true) ||
                        it.album.contains(q, ignoreCase = true)
                }
                val remote = InnertubeMusicService.searchAll(q)
                _uiState.update {
                    it.copy(
                        isSearching = false,
                        results = remote,
                        localMatches = local,
                    )
                }
            }
        }

        fun clearQuery() {
            _query.value = ""
            _uiState.update {
                it.copy(
                    query = "",
                    hasSubmitted = false,
                    isSearching = false,
                    isLoadingSuggestions = false,
                    suggestions = null,
                    suggestedQueries = emptyList(),
                    suggestedSongs = emptyList(),
                    suggestedArtists = emptyList(),
                    suggestedPlaylists = emptyList(),
                    results = MusicSearchResults(),
                    localMatches = emptyList(),
                )
            }
        }

        fun toggleLike(track: MusicTrack) {
            viewModelScope.launch { libraryRepository.toggleLike(track) }
        }

        fun deleteHistoryQuery(q: String) {
            viewModelScope.launch { libraryRepository.deleteSearchQuery(q) }
        }

        fun clearSearchHistory() {
            viewModelScope.launch { libraryRepository.clearSearchHistory() }
        }
    }

@HiltViewModel
class LibraryViewModel
    @Inject
    constructor(
        private val libraryRepository: MusicLibraryRepository,
        private val localAudioRepository: LocalAudioRepository,
    ) : ViewModel() {

        val likedTracks: StateFlow<List<MusicTrack>> =
            libraryRepository.likedTracks.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

        val recentHistory: StateFlow<List<MusicTrack>> =
            libraryRepository.recentHistory.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

        val downloadedTracks: StateFlow<List<MusicTrack>> =
            libraryRepository.downloadedTracks.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

        val playlists: StateFlow<List<UserPlaylistUi>> =
            libraryRepository.playlists.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

        val localTracks: StateFlow<List<MusicTrack>> = localAudioRepository.tracks
        val hasLocalPermission: StateFlow<Boolean> = localAudioRepository.hasPermission

        fun onLocalPermissionResult(granted: Boolean) {
            localAudioRepository.onPermissionResult(granted)
        }

        fun refreshLocalAudio() {
            localAudioRepository.refresh()
        }

        fun createPlaylist(name: String) {
            viewModelScope.launch { libraryRepository.createPlaylist(name) }
        }

        fun deletePlaylist(playlistId: String) {
            viewModelScope.launch { libraryRepository.deletePlaylist(playlistId) }
        }

        fun renamePlaylist(playlistId: String, name: String) {
            viewModelScope.launch { libraryRepository.renamePlaylist(playlistId, name) }
        }
    }

data class CollectionUiState(
    val isLoading: Boolean = true,
    val details: PlaylistDetails? = null,
    val isUserPlaylist: Boolean = false,
    val error: String? = null,
)

@HiltViewModel
class CollectionViewModel
    @Inject
    constructor(
        private val libraryRepository: MusicLibraryRepository,
        private val localAudioRepository: LocalAudioRepository,
    ) : ViewModel() {

        private val _uiState = MutableStateFlow(CollectionUiState())
        val uiState: StateFlow<CollectionUiState> = _uiState.asStateFlow()

        fun load(type: String, id: String) {
            viewModelScope.launch {
                _uiState.update { it.copy(isLoading = true, error = null) }
                when (type) {
                    "liked" -> {
                        libraryRepository.likedTracks.collect { tracks ->
                            _uiState.value = CollectionUiState(
                                isLoading = false,
                                details = PlaylistDetails(
                                    id = "liked",
                                    title = "Liked Songs",
                                    thumbnailUrl = tracks.firstOrNull()?.highResThumbnailUrl.orEmpty(),
                                    author = "Your Library",
                                    trackCount = tracks.size,
                                    description = "Your favorite tracks saved on this device.",
                                    tracks = tracks,
                                ),
                            )
                        }
                    }
                    "downloads" -> {
                        libraryRepository.downloadedTracks.collect { tracks ->
                            _uiState.value = CollectionUiState(
                                isLoading = false,
                                details = PlaylistDetails(
                                    id = "downloads",
                                    title = "Downloads",
                                    thumbnailUrl = tracks.firstOrNull()?.highResThumbnailUrl.orEmpty(),
                                    author = "Offline Library",
                                    trackCount = tracks.size,
                                    description = "Downloaded for offline playback.",
                                    tracks = tracks,
                                ),
                            )
                        }
                    }
                    "history" -> {
                        libraryRepository.recentHistory.collect { tracks ->
                            _uiState.value = CollectionUiState(
                                isLoading = false,
                                details = PlaylistDetails(
                                    id = "history",
                                    title = "Recently Played",
                                    thumbnailUrl = tracks.firstOrNull()?.highResThumbnailUrl.orEmpty(),
                                    author = "Your History",
                                    trackCount = tracks.size,
                                    tracks = tracks,
                                ),
                            )
                        }
                    }
                    "local" -> {
                        localAudioRepository.tracks.collect { tracks ->
                            _uiState.value = CollectionUiState(
                                isLoading = false,
                                details = PlaylistDetails(
                                    id = "local",
                                    title = "Local Audio",
                                    thumbnailUrl = tracks.firstOrNull()?.thumbnailUrl.orEmpty(),
                                    author = "On This Device",
                                    trackCount = tracks.size,
                                    tracks = tracks,
                                ),
                            )
                        }
                    }
                    "user_playlist" -> {
                        libraryRepository.observePlaylist(id).collect { row ->
                            _uiState.value = if (row != null) {
                                CollectionUiState(
                                    isLoading = false,
                                    isUserPlaylist = true,
                                    details = PlaylistDetails(
                                        id = row.playlist.id,
                                        title = row.playlist.title,
                                        thumbnailUrl = row.playlist.thumbnailUrl,
                                        author = "Created by you",
                                        trackCount = row.tracks.size,
                                        tracks = row.tracks,
                                    ),
                                )
                            } else {
                                CollectionUiState(isLoading = false, error = "Playlist not found")
                            }
                        }
                    }
                    else -> {
                        val isAlbum = type == "album"
                        val details = InnertubeMusicService.getAlbumOrPlaylistDetails(id, isAlbumHint = isAlbum)
                        _uiState.value = if (details != null) {
                            CollectionUiState(isLoading = false, details = details)
                        } else {
                            CollectionUiState(isLoading = false, error = "Failed to load collection")
                        }
                    }
                }
            }
        }

        fun loadMoreRemoteTracks() {
            val current = _uiState.value.details ?: return
            val token = current.continuation ?: return
            viewModelScope.launch {
                val (moreTracks, nextToken) = InnertubeMusicService.loadMorePlaylistTracks(token)
                if (moreTracks.isNotEmpty()) {
                    _uiState.update { state ->
                        val updated = state.details ?: return@update state
                        state.copy(
                            details = updated.copy(
                                tracks = updated.tracks + moreTracks,
                                continuation = nextToken,
                            ),
                        )
                    }
                }
            }
        }

        fun removeTrackFromUserPlaylist(playlistId: String, videoId: String) {
            viewModelScope.launch {
                libraryRepository.removeTrackFromPlaylist(playlistId, videoId)
            }
        }
    }

data class ArtistUiState(
    val isLoading: Boolean = true,
    val artist: ArtistDetails? = null,
    val error: String? = null,
)

@HiltViewModel
class ArtistViewModel
    @Inject
    constructor() : ViewModel() {

        private val _uiState = MutableStateFlow(ArtistUiState())
        val uiState: StateFlow<ArtistUiState> = _uiState.asStateFlow()

        fun load(channelId: String) {
            if (_uiState.value.artist?.channelId == channelId) return
            viewModelScope.launch {
                _uiState.value = ArtistUiState(isLoading = true)
                val details = InnertubeMusicService.getArtistDetails(channelId)
                _uiState.value = if (details != null) {
                    ArtistUiState(isLoading = false, artist = details)
                } else {
                    ArtistUiState(isLoading = false, error = "Couldn't load artist")
                }
            }
        }
    }

data class BrowseUiState(
    val isLoading: Boolean = true,
    val title: String = "",
    val shelves: List<HomeShelf> = emptyList(),
)

@HiltViewModel
class BrowseViewModel
    @Inject
    constructor() : ViewModel() {

        private val _uiState = MutableStateFlow(BrowseUiState())
        val uiState: StateFlow<BrowseUiState> = _uiState.asStateFlow()

        fun load(titleFallback: String, browseId: String, params: String?) {
            viewModelScope.launch {
                _uiState.value = BrowseUiState(isLoading = true, title = titleFallback)
                val (pageTitle, shelves) = InnertubeMusicService.browseMoodOrGenre(browseId, params)
                _uiState.value = BrowseUiState(
                    isLoading = false,
                    title = pageTitle ?: titleFallback,
                    shelves = shelves,
                )
            }
        }
    }

@HiltViewModel
class SettingsViewModel
    @Inject
    constructor(
        private val preferences: FlowMusicPreferences,
        private val libraryRepository: MusicLibraryRepository,
        private val playerController: MusicPlayerController,
    ) : ViewModel() {

        val themeMode: StateFlow<AppThemeMode> =
            preferences.themeMode.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppThemeMode.SPOTIFY_DARK)

        val audioQuality: StateFlow<AudioQuality> =
            preferences.audioQuality.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AudioQuality.AUTO)

        val endlessRadio: StateFlow<Boolean> =
            preferences.endlessRadio.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

        val loudnessNormalization: StateFlow<Boolean> =
            preferences.loudnessNormalization.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

        val dynamicPlayerTheme: StateFlow<Boolean> =
            preferences.dynamicPlayerTheme.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

        fun setThemeMode(mode: AppThemeMode) {
            viewModelScope.launch { preferences.setThemeMode(mode) }
        }

        fun setAudioQuality(quality: AudioQuality) {
            viewModelScope.launch { preferences.setAudioQuality(quality) }
        }

        fun setEndlessRadio(enabled: Boolean) {
            viewModelScope.launch { preferences.setEndlessRadio(enabled) }
        }

        fun setLoudnessNormalization(enabled: Boolean) {
            viewModelScope.launch { preferences.setLoudnessNormalization(enabled) }
        }

        fun setDynamicPlayerTheme(enabled: Boolean) {
            viewModelScope.launch { preferences.setDynamicPlayerTheme(enabled) }
        }

        fun clearStreamCache() {
            playerController.clearStreamCache()
        }

        fun clearListeningHistory() {
            viewModelScope.launch { libraryRepository.clearListeningHistory() }
        }

        fun clearSearchHistory() {
            viewModelScope.launch { libraryRepository.clearSearchHistory() }
        }
    }
