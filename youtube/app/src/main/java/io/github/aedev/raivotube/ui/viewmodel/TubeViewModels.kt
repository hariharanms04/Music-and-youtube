package io.github.aedev.raivotube.ui.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.aedev.raivotube.data.download.DownloadTaskState
import io.github.aedev.raivotube.data.download.VideoDownloadManager
import io.github.aedev.raivotube.data.local.PlaylistEntity
import io.github.aedev.raivotube.data.local.RaivoTubePreferences
import io.github.aedev.raivotube.data.local.SearchHistoryEntity
import io.github.aedev.raivotube.data.local.SponsorBlockAction
import io.github.aedev.raivotube.data.local.SubscriptionEntity
import io.github.aedev.raivotube.data.local.ThemeMode
import io.github.aedev.raivotube.data.local.VideoEntity
import io.github.aedev.raivotube.data.local.VideoLibraryRepository
import io.github.aedev.raivotube.data.localmedia.LocalVideoItem
import io.github.aedev.raivotube.data.localmedia.LocalVideoRepository
import io.github.aedev.raivotube.data.model.Channel
import io.github.aedev.raivotube.data.model.Comment
import io.github.aedev.raivotube.data.model.Playlist
import io.github.aedev.raivotube.data.model.SearchFilter
import io.github.aedev.raivotube.data.model.ShortVideo
import io.github.aedev.raivotube.data.model.Video
import io.github.aedev.raivotube.data.repository.HomeFeedCategory
import io.github.aedev.raivotube.data.repository.WatchPageMetadata
import io.github.aedev.raivotube.data.repository.YouTubeVideoRepository
import io.github.aedev.raivotube.innertube.pages.VideoCommentsSection
import io.github.aedev.raivotube.innertube.pages.VideoPlaylistPage
import io.github.aedev.raivotube.innertube.pages.channel.ChannelPage
import io.github.aedev.raivotube.innertube.pages.channel.ChannelTabContent
import io.github.aedev.raivotube.innertube.pages.channel.ChannelTabDescriptor
import io.github.aedev.raivotube.innertube.pages.renderer.FeedItem
import io.github.aedev.raivotube.innertube.pages.renderer.FeedItemOwner
import io.github.aedev.raivotube.innertube.pages.search.SearchSection
import io.github.aedev.raivotube.innertube.pages.search.SearchSuggestion
import io.github.aedev.raivotube.player.PlayerUiState
import io.github.aedev.raivotube.player.VideoPlayerController
import io.github.aedev.raivotube.player.stream.CaptionTrackOption
import io.github.aedev.raivotube.player.stream.VideoQualityOption
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

// ---------------------------------------------------------------------------
// Player ViewModel (Watch page + Mini-player + Quality/AudioBoost/SponsorBlock)
// ---------------------------------------------------------------------------
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class PlayerViewModel @Inject constructor(
    val controller: VideoPlayerController,
    private val videoRepository: YouTubeVideoRepository,
    private val libraryRepository: VideoLibraryRepository,
    private val downloadManager: VideoDownloadManager,
) : ViewModel() {

    val player get() = controller.player
    val uiState: StateFlow<PlayerUiState> = controller.uiState
    val positionMs: StateFlow<Long> = controller.positionMs
    val durationMs: StateFlow<Long> = controller.durationMs
    val bufferedPositionMs: StateFlow<Long> = controller.bufferedPositionMs
    val activeDownloads: StateFlow<Map<String, DownloadTaskState>> = downloadManager.activeDownloads
    val playlists: StateFlow<List<PlaylistEntity>> = libraryRepository.observePlaylists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _watchMetadata = MutableStateFlow<WatchPageMetadata?>(null)
    val watchMetadata: StateFlow<WatchPageMetadata?> = _watchMetadata.asStateFlow()

    private val _isLoadingMetadata = MutableStateFlow(false)
    val isLoadingMetadata: StateFlow<Boolean> = _isLoadingMetadata.asStateFlow()

    private val _relatedVideos = MutableStateFlow<List<Video>>(emptyList())
    val relatedVideos: StateFlow<List<Video>> = _relatedVideos.asStateFlow()

    private var relatedContinuation: String? = null

    private val _comments = MutableStateFlow<List<Comment>>(emptyList())
    val comments: StateFlow<List<Comment>> = _comments.asStateFlow()
    private val _commentsTurnedOff = MutableStateFlow(false)
    val commentsTurnedOff: StateFlow<Boolean> = _commentsTurnedOff.asStateFlow()
    private val _isLoadingComments = MutableStateFlow(false)
    val isLoadingComments: StateFlow<Boolean> = _isLoadingComments.asStateFlow()
    private var commentsContinuation: String? = null
    private var loadedVideoMetadataId: String? = null

    val currentVideoLocalState: StateFlow<VideoEntity?> = uiState
        .map { it.currentVideo?.id }
        .distinctUntilChanged()
        .flatMapLatest { id ->
            if (id.isNullOrBlank()) flowOf(null) else libraryRepository.observeVideoState(id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val isSubscribedToCurrentChannel: StateFlow<Boolean> = uiState
        .map { state ->
            state.currentVideo?.channelId?.takeIf { it.isNotBlank() }
                ?: _watchMetadata.value?.description?.channel?.channelId?.takeIf { it.isNotBlank() }
        }
        .distinctUntilChanged()
        .flatMapLatest { channelId ->
            if (channelId.isNullOrBlank()) flowOf(false) else libraryRepository.observeIsSubscribed(channelId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    init {
        viewModelScope.launch {
            uiState
                .map { it.currentVideo?.id to it.isLocalFile }
                .distinctUntilChanged()
                .collect { (videoId, isLocal) ->
                    if (!videoId.isNullOrBlank() && !isLocal && videoId != loadedVideoMetadataId) {
                        loadWatchMetadata(videoId)
                    } else if (videoId.isNullOrBlank() || isLocal) {
                        _watchMetadata.value = null
                        _relatedVideos.value = emptyList()
                        _comments.value = emptyList()
                        loadedVideoMetadataId = null
                    }
                }
        }
    }

    fun playVideo(video: Video, startPositionMs: Long? = null, queue: List<Video> = emptyList()) {
        controller.playVideo(video, startPositionMs = startPositionMs, queue = queue, openFullPlayer = true)
    }

    fun playLocalVideo(uri: Uri, title: String) {
        controller.playLocalVideo(uri, title)
    }

    private fun loadWatchMetadata(videoId: String) {
        loadedVideoMetadataId = videoId
        _isLoadingMetadata.value = true
        _watchMetadata.value = null
        _relatedVideos.value = emptyList()
        _comments.value = emptyList()
        _commentsTurnedOff.value = false
        relatedContinuation = null
        commentsContinuation = null

        viewModelScope.launch {
            videoRepository.loadWatchPage(videoId)
                .onSuccess { meta ->
                    _watchMetadata.value = meta
                    _relatedVideos.value = meta.related.videos
                    relatedContinuation = meta.related.continuation
                    if (meta.related.videos.isNotEmpty() && uiState.value.queue.isEmpty()) {
                        controller.updateQueue(meta.related.videos)
                    }
                    when (val section = meta.commentsSection) {
                        is VideoCommentsSection.Open -> {
                            commentsContinuation = section.token
                            loadFirstComments(section.token, videoId)
                        }
                        VideoCommentsSection.TurnedOff -> {
                            _commentsTurnedOff.value = true
                        }
                        null -> Unit
                    }
                }
            _isLoadingMetadata.value = false
        }
    }

    private fun loadFirstComments(token: String, videoId: String) {
        _isLoadingComments.value = true
        viewModelScope.launch {
            videoRepository.loadComments(token, videoId)
                .onSuccess { page ->
                    _comments.value = page.comments
                    commentsContinuation = page.continuation
                }
            _isLoadingComments.value = false
        }
    }

    fun loadMoreComments() {
        val token = commentsContinuation ?: return
        val videoId = uiState.value.currentVideo?.id ?: return
        if (_isLoadingComments.value) return
        _isLoadingComments.value = true
        viewModelScope.launch {
            videoRepository.loadComments(token, videoId)
                .onSuccess { page ->
                    _comments.update { (it + page.comments).distinctBy { c -> c.id } }
                    commentsContinuation = page.continuation
                }
            _isLoadingComments.value = false
        }
    }

    fun loadMoreRelated() {
        val token = relatedContinuation ?: return
        viewModelScope.launch {
            videoRepository.loadRelatedContinuation(token)
                .onSuccess { page ->
                    _relatedVideos.update { (it + page.videos).distinctBy { v -> v.id } }
                    relatedContinuation = page.continuation
                }
        }
    }

    fun toggleLike() {
        val video = enrichedCurrentVideo() ?: return
        viewModelScope.launch { libraryRepository.toggleLike(video) }
    }

    fun toggleWatchLater() {
        val video = enrichedCurrentVideo() ?: return
        viewModelScope.launch { libraryRepository.toggleWatchLater(video) }
    }

    fun toggleSubscribe() {
        val video = enrichedCurrentVideo() ?: return
        val descChannel = _watchMetadata.value?.description?.channel
        val chId = video.channelId.ifBlank { descChannel?.channelId.orEmpty() }
        val chName = video.channelName.ifBlank { descChannel?.name.orEmpty() }
        val avatar = video.channelThumbnailUrl.ifBlank { descChannel?.avatarUrl.orEmpty() }
        val subCount = descChannel?.subscribersText.orEmpty()
        if (chId.isBlank()) return
        viewModelScope.launch {
            libraryRepository.toggleSubscription(chId, chName, avatar, subCount)
        }
    }

    fun addToPlaylist(playlistId: String) {
        val video = enrichedCurrentVideo() ?: return
        viewModelScope.launch { libraryRepository.addVideoToPlaylist(playlistId, video) }
    }

    fun createPlaylistAndAdd(title: String) {
        val video = enrichedCurrentVideo()
        viewModelScope.launch { libraryRepository.createPlaylist(title, initialVideo = video) }
    }

    fun startDownload(quality: VideoQualityOption) {
        val video = enrichedCurrentVideo() ?: return
        downloadManager.startDownload(video, quality)
    }

    private fun enrichedCurrentVideo(): Video? {
        val current = uiState.value.currentVideo ?: return null
        val desc = _watchMetadata.value?.description
        return current.copy(
            channelId = current.channelId.ifBlank { desc?.channel?.channelId.orEmpty() },
            channelName = current.channelName.ifBlank { desc?.channel?.name.orEmpty() },
            channelThumbnailUrl = current.channelThumbnailUrl.ifBlank { desc?.channel?.avatarUrl.orEmpty() },
            viewCount = if (current.viewCount > 0L) current.viewCount else (desc?.viewCount ?: 0L),
            uploadDate = current.uploadDate.ifBlank { desc?.publishedDateText.orEmpty() },
            description = current.description.ifBlank { desc?.description?.text.orEmpty() },
        )
    }

    fun togglePlayPause() = controller.togglePlayPause()
    fun seekTo(positionMs: Long) = controller.seekTo(positionMs)
    fun seekBy(deltaMs: Long) = controller.seekBy(deltaMs)
    fun selectQuality(quality: VideoQualityOption) = controller.selectQuality(quality)
    fun selectCaption(caption: CaptionTrackOption?) = controller.selectCaption(caption)
    fun setPlaybackSpeed(speed: Float) = controller.setPlaybackSpeed(speed)
    fun setTemporarySpeed(speed: Float) = controller.setTemporarySpeed(speed)
    fun restoreSavedSpeed() = controller.restoreSavedSpeed()
    fun minimize() = controller.minimizePlayer()
    fun expand() = controller.expandPlayer()
    fun setFullscreen(fullscreen: Boolean) = controller.setFullscreen(fullscreen)
    fun close() = controller.closePlayer()
    fun retry() = controller.retryCurrentVideo()
    fun playNext() = controller.playNextInQueue()
}

// ---------------------------------------------------------------------------
// Home Feed ViewModel
// ---------------------------------------------------------------------------
data class HomeUiState(
    val selectedCategory: HomeFeedCategory = HomeFeedCategory.ALL,
    val videos: List<Video> = emptyList(),
    val continuation: String? = null,
    val isLoading: Boolean = true,
    val isLoadingMore: Boolean = false,
    val error: String? = null,
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val videoRepository: YouTubeVideoRepository,
    private val libraryRepository: VideoLibraryRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    val continueWatching: StateFlow<List<Video>> = libraryRepository.observeWatchHistory(limit = 10)
        .map { list -> list.filter { it.watchedPositionMs > 5_000L && !it.isShort }.map { it.toDomain() } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        selectCategory(HomeFeedCategory.ALL)
    }

    fun selectCategory(category: HomeFeedCategory, forceRefresh: Boolean = false) {
        _uiState.update {
            it.copy(
                selectedCategory = category,
                isLoading = true,
                error = null,
            )
        }
        viewModelScope.launch {
            videoRepository.loadHomeFeed(category, forceRefresh = forceRefresh)
                .onSuccess { (videos, cont) ->
                    _uiState.update {
                        it.copy(
                            videos = videos,
                            continuation = cont,
                            isLoading = false,
                            error = null,
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            error = err.message ?: "Unable to load feed",
                        )
                    }
                }
        }
    }

    fun refresh() = selectCategory(_uiState.value.selectedCategory, forceRefresh = true)

    fun loadMore() {
        val cont = _uiState.value.continuation ?: return
        if (_uiState.value.isLoadingMore) return
        _uiState.update { it.copy(isLoadingMore = true) }
        viewModelScope.launch {
            videoRepository.loadMoreHomeFeed(cont)
                .onSuccess { (more, nextCont) ->
                    _uiState.update {
                        it.copy(
                            videos = (it.videos + more).distinctBy { v -> v.id },
                            continuation = nextCont,
                            isLoadingMore = false,
                        )
                    }
                }
                .onFailure {
                    _uiState.update { it.copy(isLoadingMore = false) }
                }
        }
    }
}

// ---------------------------------------------------------------------------
// Shorts ViewModel
// ---------------------------------------------------------------------------
data class ShortsUiState(
    val shorts: List<ShortVideo> = emptyList(),
    val isLoading: Boolean = true,
    val error: String? = null,
    val continuation: String? = null,
)

@HiltViewModel
class ShortsViewModel @Inject constructor(
    private val videoRepository: YouTubeVideoRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(ShortsUiState())
    val uiState: StateFlow<ShortsUiState> = _uiState.asStateFlow()
    private val enrichedIds = mutableSetOf<String>()

    init {
        loadInitial()
    }

    fun loadInitial() {
        _uiState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            videoRepository.loadShortsFeed()
                .onSuccess { res ->
                    _uiState.update {
                        it.copy(shorts = res.shorts, continuation = res.continuation, isLoading = false, error = null)
                    }
                    res.shorts.firstOrNull()?.let { enrichShort(it.id) }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(isLoading = false, error = err.message ?: "Unable to load Shorts")
                    }
                }
        }
    }

    fun onPageSettled(index: Int) {
        val list = _uiState.value.shorts
        list.getOrNull(index)?.let { enrichShort(it.id) }
        list.getOrNull(index + 1)?.let { enrichShort(it.id) }
        if (index >= list.size - 4) {
            loadMore()
        }
    }

    private fun enrichShort(videoId: String) {
        if (!enrichedIds.add(videoId)) return
        val existing = _uiState.value.shorts.firstOrNull { it.id == videoId } ?: return
        viewModelScope.launch {
            val enriched = runCatching { videoRepository.enrichShort(existing) }.getOrNull() ?: return@launch
            _uiState.update { state ->
                state.copy(
                    shorts = state.shorts.map { if (it.id == videoId) enriched else it }
                )
            }
        }
    }

    private fun loadMore() {
        val cont = _uiState.value.continuation ?: return
        viewModelScope.launch {
            videoRepository.loadShortsFeed(cont)
                .onSuccess { res ->
                    _uiState.update {
                        it.copy(
                            shorts = (it.shorts + res.shorts).distinctBy { s -> s.id },
                            continuation = res.continuation,
                        )
                    }
                }
        }
    }
}

// ---------------------------------------------------------------------------
// Subscriptions ViewModel
// ---------------------------------------------------------------------------
data class SubscriptionsUiState(
    val channels: List<SubscriptionEntity> = emptyList(),
    val selectedChannelId: String? = null,
    val videos: List<Video> = emptyList(),
    val isLoading: Boolean = false,
)

@HiltViewModel
class SubscriptionsViewModel @Inject constructor(
    private val libraryRepository: VideoLibraryRepository,
    private val videoRepository: YouTubeVideoRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SubscriptionsUiState())
    val uiState: StateFlow<SubscriptionsUiState> = _uiState.asStateFlow()
    private var feedJob: Job? = null

    init {
        viewModelScope.launch {
            libraryRepository.observeSubscriptions().collect { subs ->
                _uiState.update { it.copy(channels = subs) }
                refreshFeed(subs, _uiState.value.selectedChannelId)
            }
        }
    }

    fun selectChannelFilter(channelId: String?) {
        val next = if (_uiState.value.selectedChannelId == channelId) null else channelId
        _uiState.update { it.copy(selectedChannelId = next) }
        refreshFeed(_uiState.value.channels, next)
    }

    fun refresh() = refreshFeed(_uiState.value.channels, _uiState.value.selectedChannelId)

    private fun refreshFeed(subs: List<SubscriptionEntity>, filterChannelId: String?) {
        feedJob?.cancel()
        if (subs.isEmpty()) {
            _uiState.update { it.copy(videos = emptyList(), isLoading = false) }
            return
        }
        feedJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            val targets = if (filterChannelId != null) {
                subs.filter { it.channelId == filterChannelId }
            } else {
                subs.take(10)
            }
            val videos = coroutineScope {
                targets.map { ch ->
                    async {
                        videoRepository.loadChannelVideos(ch.channelId, ch.name, ch.avatarUrl)
                            .getOrDefault(emptyList())
                            .take(8)
                    }
                }.awaitAll().flatten()
            }
                .distinctBy { it.id }
                .sortedByDescending { it.timestamp }
            _uiState.update { it.copy(videos = videos, isLoading = false) }
        }
    }
}

// ---------------------------------------------------------------------------
// Library ViewModel
// ---------------------------------------------------------------------------
@HiltViewModel
class LibraryViewModel @Inject constructor(
    private val libraryRepository: VideoLibraryRepository,
    private val localVideoRepository: LocalVideoRepository,
) : ViewModel() {
    val watchHistory: StateFlow<List<VideoEntity>> = libraryRepository.observeWatchHistory(100)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val watchLater: StateFlow<List<VideoEntity>> = libraryRepository.observeWatchLater()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val likedVideos: StateFlow<List<VideoEntity>> = libraryRepository.observeLikedVideos()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val downloads: StateFlow<List<VideoEntity>> = libraryRepository.observeDownloads()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val playlists: StateFlow<List<PlaylistEntity>> = libraryRepository.observePlaylists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _localVideos = MutableStateFlow<List<LocalVideoItem>>(emptyList())
    val localVideos: StateFlow<List<LocalVideoItem>> = _localVideos.asStateFlow()

    private val _hasLocalPermission = MutableStateFlow(localVideoRepository.hasPermission())
    val hasLocalPermission: StateFlow<Boolean> = _hasLocalPermission.asStateFlow()

    init {
        refreshLocalVideos()
    }

    fun refreshLocalVideos() {
        val granted = localVideoRepository.hasPermission()
        _hasLocalPermission.value = granted
        if (!granted) return
        viewModelScope.launch {
            _localVideos.value = localVideoRepository.loadLocalVideos()
        }
    }

    fun clearHistory() {
        viewModelScope.launch { libraryRepository.clearWatchHistory() }
    }

    fun removeFromHistory(videoId: String) {
        viewModelScope.launch { libraryRepository.removeFromHistory(videoId) }
    }

    fun deleteDownload(videoId: String) {
        viewModelScope.launch { libraryRepository.deleteDownload(videoId) }
    }

    fun createPlaylist(title: String) {
        viewModelScope.launch { libraryRepository.createPlaylist(title) }
    }

    fun deletePlaylist(playlistId: String) {
        viewModelScope.launch { libraryRepository.deletePlaylist(playlistId) }
    }
}

// ---------------------------------------------------------------------------
// Search ViewModel
// ---------------------------------------------------------------------------
data class SearchUiState(
    val query: String = "",
    val activeFilter: SearchFilter = SearchFilter.ALL,
    val suggestions: List<SearchSuggestion> = emptyList(),
    val videos: List<Video> = emptyList(),
    val channels: List<Channel> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
    val continuation: String? = null,
    val isSearching: Boolean = false,
    val isLoadingMore: Boolean = false,
    val hasSearched: Boolean = false,
    val error: String? = null,
)

@HiltViewModel
class SearchViewModel @Inject constructor(
    private val videoRepository: YouTubeVideoRepository,
    private val libraryRepository: VideoLibraryRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    val searchHistory: StateFlow<List<SearchHistoryEntity>> = libraryRepository.observeSearchHistory(20)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private var suggestionJob: Job? = null

    fun onQueryChange(newQuery: String) {
        _uiState.update { it.copy(query = newQuery) }
        suggestionJob?.cancel()
        if (newQuery.isBlank()) {
            _uiState.update { it.copy(suggestions = emptyList(), hasSearched = false) }
            return
        }
        suggestionJob = viewModelScope.launch {
            videoRepository.searchSuggestions(newQuery)
                .onSuccess { list -> _uiState.update { it.copy(suggestions = list) } }
        }
    }

    fun submitSearch(queryOverride: String? = null, filterOverride: SearchFilter? = null) {
        val query = (queryOverride ?: _uiState.value.query).trim()
        val filter = filterOverride ?: _uiState.value.activeFilter
        if (query.isBlank()) return
        suggestionJob?.cancel()
        _uiState.update {
            it.copy(
                query = query,
                activeFilter = filter,
                isSearching = true,
                hasSearched = true,
                error = null,
            )
        }
        viewModelScope.launch {
            libraryRepository.saveSearchQuery(query)
            videoRepository.searchVideos(query, filter)
                .onSuccess { page ->
                    val vids = mutableListOf<Video>()
                    val chs = mutableListOf<Channel>()
                    val pls = mutableListOf<Playlist>()
                    page.sections.forEach { sec ->
                        when (sec) {
                            is SearchSection.Result -> when (val item = sec.item) {
                                is FeedItem.VideoItem -> vids += item.video
                                is FeedItem.ShortItem -> vids += item.video
                                is FeedItem.RelatedChannelItem -> chs += item.channel
                                is FeedItem.PlaylistItem -> pls += item.playlist
                                else -> Unit
                            }
                            is SearchSection.Strip -> {
                                sec.shelf.items.forEach { item ->
                                    when (item) {
                                        is FeedItem.VideoItem -> vids += item.video
                                        is FeedItem.ShortItem -> vids += item.video
                                        else -> Unit
                                    }
                                }
                            }
                        }
                    }
                    _uiState.update {
                        it.copy(
                            videos = vids.distinctBy { v -> v.id },
                            channels = chs.distinctBy { c -> c.id },
                            playlists = pls.distinctBy { p -> p.id },
                            continuation = page.continuation,
                            isSearching = false,
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(isSearching = false, error = err.message ?: "Search failed")
                    }
                }
        }
    }

    fun selectFilter(filter: SearchFilter) {
        if (_uiState.value.query.isBlank()) {
            _uiState.update { it.copy(activeFilter = filter) }
        } else {
            submitSearch(filterOverride = filter)
        }
    }

    fun loadMore() {
        val cont = _uiState.value.continuation ?: return
        if (_uiState.value.isLoadingMore) return
        _uiState.update { it.copy(isLoadingMore = true) }
        viewModelScope.launch {
            videoRepository.searchVideos("", _uiState.value.activeFilter, continuation = cont)
                .onSuccess { page ->
                    val moreVideos = page.sections.flatMap { sec ->
                        when (sec) {
                            is SearchSection.Result -> when (val item = sec.item) {
                                is FeedItem.VideoItem -> listOf(item.video)
                                is FeedItem.ShortItem -> listOf(item.video)
                                else -> emptyList()
                            }
                            else -> emptyList()
                        }
                    }
                    _uiState.update {
                        it.copy(
                            videos = (it.videos + moreVideos).distinctBy { v -> v.id },
                            continuation = page.continuation,
                            isLoadingMore = false,
                        )
                    }
                }
                .onFailure {
                    _uiState.update { it.copy(isLoadingMore = false) }
                }
        }
    }

    fun removeHistoryItem(query: String) {
        viewModelScope.launch { libraryRepository.removeSearchQuery(query) }
    }

    fun clearHistory() {
        viewModelScope.launch { libraryRepository.clearSearchHistory() }
    }
}

// ---------------------------------------------------------------------------
// Channel ViewModel
// ---------------------------------------------------------------------------
data class ChannelUiState(
    val page: ChannelPage? = null,
    val selectedTabIndex: Int = 0,
    val tabContent: ChannelTabContent? = null,
    val isLoading: Boolean = true,
    val isLoadingTab: Boolean = false,
    val error: String? = null,
)

@HiltViewModel
class ChannelViewModel @Inject constructor(
    private val videoRepository: YouTubeVideoRepository,
    private val libraryRepository: VideoLibraryRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ChannelUiState())
    val uiState: StateFlow<ChannelUiState> = _uiState.asStateFlow()

    private val _channelId = MutableStateFlow("")
    @OptIn(ExperimentalCoroutinesApi::class)
    val isSubscribed: StateFlow<Boolean> = _channelId
        .flatMapLatest { id ->
            if (id.isBlank()) flowOf(false) else libraryRepository.observeIsSubscribed(id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    fun load(channelId: String) {
        if (_channelId.value == channelId && _uiState.value.page != null) return
        _channelId.value = channelId
        _uiState.update { ChannelUiState(isLoading = true) }
        viewModelScope.launch {
            videoRepository.loadChannel(channelId)
                .onSuccess { page ->
                    val selectedIdx = page.tabs.indexOfFirst { it.selected }.coerceAtLeast(0)
                    _uiState.update {
                        it.copy(
                            page = page,
                            selectedTabIndex = selectedIdx,
                            tabContent = page.initialTab,
                            isLoading = false,
                        )
                    }
                    if (page.initialTab == null && page.tabs.isNotEmpty()) {
                        selectTab(selectedIdx)
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(isLoading = false, error = err.message ?: "Unable to open channel")
                    }
                }
        }
    }

    fun selectTab(index: Int) {
        val page = _uiState.value.page ?: return
        val tab: ChannelTabDescriptor = page.tabs.getOrNull(index) ?: return
        val params = tab.params ?: return
        _uiState.update { it.copy(selectedTabIndex = index, isLoadingTab = true) }
        val owner = FeedItemOwner(
            id = page.header.id,
            name = page.header.title,
            avatarUrl = page.header.avatarUrl,
            handle = page.header.handle,
        )
        viewModelScope.launch {
            videoRepository.loadChannelTab(page.header.id, params, owner, tab.kind)
                .onSuccess { content ->
                    _uiState.update { it.copy(tabContent = content, isLoadingTab = false) }
                }
                .onFailure {
                    _uiState.update { it.copy(isLoadingTab = false) }
                }
        }
    }

    fun toggleSubscribe() {
        val header = _uiState.value.page?.header ?: return
        viewModelScope.launch {
            libraryRepository.toggleSubscription(
                channelId = header.id,
                name = header.title,
                avatarUrl = header.avatarUrl,
                subscriberCountText = header.subscriberCountText.orEmpty(),
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Playlist ViewModel
// ---------------------------------------------------------------------------
data class PlaylistUiState(
    val title: String = "Playlist",
    val ownerName: String = "",
    val description: String = "",
    val videos: List<Video> = emptyList(),
    val isLocal: Boolean = false,
    val isLoading: Boolean = true,
    val error: String? = null,
)

@HiltViewModel
class PlaylistViewModel @Inject constructor(
    private val videoRepository: YouTubeVideoRepository,
    private val libraryRepository: VideoLibraryRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(PlaylistUiState())
    val uiState: StateFlow<PlaylistUiState> = _uiState.asStateFlow()

    fun load(playlistId: String) {
        if (playlistId.startsWith("local_")) {
            viewModelScope.launch {
                val entity = libraryRepository.getPlaylist(playlistId)
                libraryRepository.observePlaylistVideos(playlistId).collect { list ->
                    _uiState.value = PlaylistUiState(
                        title = entity?.title ?: "Playlist",
                        ownerName = "You",
                        description = entity?.description.orEmpty(),
                        videos = list.map { it.toDomain() },
                        isLocal = true,
                        isLoading = false,
                    )
                }
            }
            return
        }

        _uiState.update { it.copy(isLoading = true, isLocal = false, error = null) }
        viewModelScope.launch {
            videoRepository.loadPlaylist(playlistId)
                .onSuccess { page: VideoPlaylistPage ->
                    _uiState.value = PlaylistUiState(
                        title = page.title ?: "Playlist",
                        ownerName = page.ownerName.orEmpty(),
                        description = page.description.orEmpty(),
                        videos = page.videos,
                        isLocal = false,
                        isLoading = false,
                    )
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(isLoading = false, error = err.message ?: "Unable to load playlist")
                    }
                }
        }
    }

    fun removeLocalVideo(playlistId: String, videoId: String) {
        viewModelScope.launch { libraryRepository.removeVideoFromPlaylist(playlistId, videoId) }
    }
}

// ---------------------------------------------------------------------------
// Settings ViewModel
// ---------------------------------------------------------------------------
@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val preferences: RaivoTubePreferences,
    private val libraryRepository: VideoLibraryRepository,
) : ViewModel() {

    val themeMode = preferences.themeMode.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ThemeMode.DARK)
    val preferredQuality = preferences.preferredQuality.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), VideoQualityOption.AUTO)
    val sponsorBlockEnabled = preferences.sponsorBlockEnabled.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)
    val rydEnabled = preferences.rydEnabled.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)
    val autoPipEnabled = preferences.autoPipEnabled.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)
    val backgroundPlayEnabled = preferences.backgroundPlayEnabled.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)
    val captionsEnabledByDefault = preferences.captionsEnabledByDefault.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)
    val autoplayNext = preferences.autoplayNext.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)
    val sponsorBlockActions = preferences.sponsorBlockActionsMap.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { preferences.setThemeMode(mode) }
    fun setPreferredQuality(q: VideoQualityOption) = viewModelScope.launch { preferences.setPreferredQuality(q) }
    fun setSponsorBlockEnabled(enabled: Boolean) = viewModelScope.launch { preferences.setSponsorBlockEnabled(enabled) }
    fun setRydEnabled(enabled: Boolean) = viewModelScope.launch { preferences.setRydEnabled(enabled) }
    fun setAutoPipEnabled(enabled: Boolean) = viewModelScope.launch { preferences.setAutoPipEnabled(enabled) }
    fun setBackgroundPlayEnabled(enabled: Boolean) = viewModelScope.launch { preferences.setBackgroundPlayEnabled(enabled) }
    fun setCaptionsEnabledByDefault(enabled: Boolean) = viewModelScope.launch { preferences.setCaptionsEnabledByDefault(enabled) }
    fun setAutoplayNext(enabled: Boolean) = viewModelScope.launch { preferences.setAutoplayNext(enabled) }
    fun setSponsorAction(category: String, action: SponsorBlockAction) =
        viewModelScope.launch { preferences.setSponsorBlockAction(category, action) }

    fun clearHistory() = viewModelScope.launch { libraryRepository.clearWatchHistory() }
    fun clearSearchHistory() = viewModelScope.launch { libraryRepository.clearSearchHistory() }
}
