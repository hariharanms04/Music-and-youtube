package io.github.aedev.raivotube.data.repository

import io.github.aedev.raivotube.data.model.Channel
import io.github.aedev.raivotube.data.model.Comment
import io.github.aedev.raivotube.data.model.SearchFilter
import io.github.aedev.raivotube.data.model.ShortLinkedVideo
import io.github.aedev.raivotube.data.model.ShortVideo
import io.github.aedev.raivotube.data.model.ShortsSequenceResult
import io.github.aedev.raivotube.data.model.Video
import io.github.aedev.raivotube.data.model.WatchRelatedPage
import io.github.aedev.raivotube.data.model.toShortVideo
import io.github.aedev.raivotube.innertube.YouTube
import io.github.aedev.raivotube.innertube.YouTubeSearchParams
import io.github.aedev.raivotube.innertube.models.ReturnYouTubeDislikeResponse
import io.github.aedev.raivotube.innertube.models.response.WatchMetadataResponse
import io.github.aedev.raivotube.innertube.pages.VideoCommentsPage
import io.github.aedev.raivotube.innertube.pages.VideoCommentsSection
import io.github.aedev.raivotube.innertube.pages.VideoDescriptionPage
import io.github.aedev.raivotube.innertube.pages.VideoPlaylistPage
import io.github.aedev.raivotube.innertube.pages.WatchPageHeader
import io.github.aedev.raivotube.innertube.pages.WatchRelatedEntry
import io.github.aedev.raivotube.innertube.pages.channel.ChannelPage
import io.github.aedev.raivotube.innertube.pages.channel.ChannelTabContent
import io.github.aedev.raivotube.innertube.pages.channel.ChannelTabKind
import io.github.aedev.raivotube.innertube.pages.channel.parseLengthText
import io.github.aedev.raivotube.innertube.pages.parseYouTubeViewCount
import io.github.aedev.raivotube.innertube.pages.relatedContinuationResults
import io.github.aedev.raivotube.innertube.pages.renderer.FeedItem
import io.github.aedev.raivotube.innertube.pages.renderer.FeedItemOwner
import io.github.aedev.raivotube.innertube.pages.search.SearchResultsPage
import io.github.aedev.raivotube.innertube.pages.search.SearchSuggestion
import io.github.aedev.raivotube.innertube.pages.search.resultVideos
import io.github.aedev.raivotube.innertube.pages.toWatchPageHeader
import io.github.aedev.raivotube.innertube.pages.watchRelatedResults
import io.github.aedev.raivotube.innertube.pages.watchUpNextVideoId
import io.github.aedev.raivotube.player.stream.VideoStreamResolver
import io.github.aedev.raivotube.utils.ThumbnailUrlResolver
import io.github.aedev.raivotube.utils.avatarImageIdentityKey
import io.github.aedev.raivotube.utils.relativedate.RelativeUploadDateParser
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.JsonElement
import javax.inject.Inject
import javax.inject.Singleton

enum class HomeFeedCategory(val label: String, val searchQueries: List<String>) {
    ALL("All", listOf("4K HDR travel documentary nature", "new technology review 2026", "trending music video official 4k")),
    TRENDING("Trending", listOf("viral trending videos today 2026", "most popular videos this week")),
    TECH("Tech", listOf("smartphone flagship review 2026", "AI coding hardware workstation")),
    GAMING("Gaming", listOf("4K 60fps gameplay walkthrough new game", "esports tournament highlights")),
    MUSIC("Music", listOf("official music video 4k 2026", "live concert performance acoustic")),
    LIVE("Live", listOf("live stream news lofi space cam")),
    DOCUMENTARY("4K Cinema", listOf("4k 60fps ultra hd nature wildlife documentary", "cinematography short film 4k")),
    PODCASTS("Podcasts", listOf("full video podcast interview 2026", "tech science podcast episode")),
}

data class WatchPageMetadata(
    val header: WatchPageHeader,
    val description: VideoDescriptionPage,
    val related: WatchRelatedPage,
    val commentsSection: VideoCommentsSection?,
    val commentsTotalText: String?,
    val dislikeData: ReturnYouTubeDislikeResponse?,
)

@Singleton
class YouTubeVideoRepository @Inject constructor(
    private val streamResolver: VideoStreamResolver,
) {
    private val homeCache = mutableMapOf<HomeFeedCategory, Pair<List<Video>, String?>>()

    suspend fun loadHomeFeed(
        category: HomeFeedCategory,
        forceRefresh: Boolean = false,
    ): Result<Pair<List<Video>, String?>> = runCatching {
        if (!forceRefresh) {
            homeCache[category]?.let { return@runCatching it }
        }
        val params = when (category) {
            HomeFeedCategory.LIVE -> YouTubeSearchParams.build(
                contentType = YouTubeSearchParams.ContentType.VIDEO,
                features = setOf(YouTubeSearchParams.Feature.LIVE),
            )
            HomeFeedCategory.DOCUMENTARY -> YouTubeSearchParams.build(
                contentType = YouTubeSearchParams.ContentType.VIDEO,
                features = setOf(YouTubeSearchParams.Feature.FOUR_K),
            )
            HomeFeedCategory.TRENDING -> YouTubeSearchParams.build(
                sortBy = YouTubeSearchParams.SortBy.VIEW_COUNT,
                contentType = YouTubeSearchParams.ContentType.VIDEO,
                uploadDate = YouTubeSearchParams.UploadDate.THIS_WEEK,
            )
            else -> YouTubeSearchParams.build(
                contentType = YouTubeSearchParams.ContentType.VIDEO,
                uploadDate = YouTubeSearchParams.UploadDate.THIS_MONTH,
            )
        }
        val query = category.searchQueries.random()
        val page = YouTube.videoSearch(query = query, params = params).getOrThrow()
        val videos = page.resultVideos().filter { !it.isShort && it.id.isNotBlank() }.distinctBy { it.id }
        val result = videos to page.continuation
        if (videos.isNotEmpty()) {
            homeCache[category] = result
        }
        result
    }

    suspend fun loadMoreHomeFeed(continuation: String): Result<Pair<List<Video>, String?>> = runCatching {
        val page = YouTube.videoSearch(query = "", continuation = continuation).getOrThrow()
        val videos = page.resultVideos().filter { !it.isShort && it.id.isNotBlank() }.distinctBy { it.id }
        videos to page.continuation
    }

    suspend fun searchSuggestions(query: String): Result<List<SearchSuggestion>> =
        YouTube.videoSearchSuggestions(query)

    suspend fun searchVideos(
        query: String,
        filter: SearchFilter = SearchFilter.ALL,
        continuation: String? = null,
    ): Result<SearchResultsPage> {
        val params = if (continuation == null) {
            when (filter) {
                SearchFilter.ALL -> null
                SearchFilter.VIDEOS -> YouTubeSearchParams.build(contentType = YouTubeSearchParams.ContentType.VIDEO)
                SearchFilter.SHORTS -> YouTubeSearchParams.build(contentType = YouTubeSearchParams.ContentType.SHORTS)
                SearchFilter.CHANNELS -> YouTubeSearchParams.build(contentType = YouTubeSearchParams.ContentType.CHANNEL)
                SearchFilter.PLAYLISTS -> YouTubeSearchParams.build(contentType = YouTubeSearchParams.ContentType.PLAYLIST)
                SearchFilter.LIVE -> YouTubeSearchParams.build(
                    contentType = YouTubeSearchParams.ContentType.VIDEO,
                    features = setOf(YouTubeSearchParams.Feature.LIVE),
                )
            }
        } else null
        return YouTube.videoSearch(query = query, params = params, continuation = continuation)
    }

    suspend fun loadWatchPage(videoId: String, playlistId: String? = null): Result<WatchPageMetadata> = runCatching {
        coroutineScope {
            val watchNextDeferred = async { YouTube.watchNextJson(videoId, playlistId) }
            val rydDeferred = async { YouTube.returnYouTubeDislike(videoId).getOrNull() }

            val watchJson = watchNextDeferred.await().getOrThrow()
            val hl = YouTube.locale.hl
            val header = watchJson.toWatchPageHeader(videoId)
            val description = YouTube.videoDescription(watchJson, videoId)
            val relatedRaw = watchJson.watchRelatedResults(hl)
            val upNext = watchJson.watchUpNextVideoId()
            val commentsSection = YouTube.commentsSection(watchJson)
            val commentsHeader = YouTube.commentsPanelHeader(watchJson)
            val dislike = rydDeferred.await()

            WatchPageMetadata(
                header = header,
                description = description,
                related = WatchRelatedPage(
                    videos = relatedRaw.entries.flatMap { entry ->
                        when (entry) {
                            is WatchRelatedEntry.Videos -> entry.videos.mapNotNull { it.toVideo(hl) }
                            else -> emptyList()
                        }
                    }.distinctBy { it.id },
                    upNextVideoId = upNext,
                    continuation = relatedRaw.continuation,
                ),
                commentsSection = commentsSection,
                commentsTotalText = commentsHeader?.totalText,
                dislikeData = dislike,
            )
        }
    }

    suspend fun loadRelatedContinuation(continuation: String): Result<WatchRelatedPage> = runCatching {
        val json = YouTube.relatedContinuationJson(continuation).getOrThrow()
        val hl = YouTube.locale.hl
        val results = json.relatedContinuationResults(hl)
        WatchRelatedPage(
            videos = results.entries.flatMap { entry ->
                when (entry) {
                    is WatchRelatedEntry.Videos -> entry.videos.mapNotNull { it.toVideo(hl) }
                    else -> emptyList()
                }
            }.distinctBy { it.id },
            continuation = results.continuation,
        )
    }

    suspend fun loadComments(continuation: String, videoId: String): Result<VideoCommentsPage> =
        YouTube.comments(continuation, videoId)

    suspend fun loadCommentReplies(continuation: String, videoId: String): Result<VideoCommentsPage> =
        YouTube.commentReplies(continuation, videoId)

    suspend fun loadShortsFeed(continuation: String? = null): Result<ShortsSequenceResult> = runCatching {
        val page = YouTube.shorts(continuation).getOrThrow()
        ShortsSequenceResult(
            shorts = page.entries.map { it.toShortVideo() }.distinctBy { it.id },
            continuation = page.continuation,
        )
    }

    suspend fun enrichShort(short: ShortVideo): ShortVideo {
        val reelItem = YouTube.reelItem(short.id).getOrNull()
        val overlay = reelItem?.overlay
        val desc = reelItem?.description
        val fallbackPlayback = if (overlay?.title.isNullOrBlank()) {
            streamResolver.resolve(short.id).getOrNull()
        } else null

        val linked = overlay?.companionVideoId?.let {
            ShortLinkedVideo(id = it, title = overlay.companionVideoTitle)
        }
        return short.copy(
            title = overlay?.title?.takeIf { it.isNotBlank() } ?: fallbackPlayback?.title ?: short.title,
            channelName = overlay?.channelName?.takeIf { it.isNotBlank() }
                ?: desc?.channel?.name
                ?: fallbackPlayback?.author
                ?: short.channelName,
            channelId = overlay?.channelId?.takeIf { it.isNotBlank() }
                ?: desc?.channel?.channelId
                ?: fallbackPlayback?.channelId
                ?: short.channelId,
            channelThumbnailUrl = overlay?.channelAvatarUrl?.takeIf { it.isNotBlank() }
                ?: desc?.channel?.avatarUrl
                ?: short.channelThumbnailUrl,
            likeCount = overlay?.likeCount ?: short.likeCount,
            commentCount = overlay?.commentCount ?: reelItem?.comments?.header?.totalCount ?: short.commentCount,
            uploadDate = overlay?.relativeTimestamp ?: desc?.publishedDateText ?: short.uploadDate,
            viewCount = desc?.viewCount ?: short.viewCount,
            description = desc?.description?.text ?: short.description,
            soundTitle = overlay?.soundTitle ?: short.soundTitle,
            soundThumbnailUrl = overlay?.soundThumbnailUrl ?: short.soundThumbnailUrl,
            linkedVideo = linked ?: short.linkedVideo,
        )
    }

    suspend fun loadChannel(idOrHandle: String): Result<ChannelPage> =
        YouTube.channel(idOrHandle)

    suspend fun loadChannelTab(
        channelId: String,
        params: String,
        owner: FeedItemOwner,
        kind: ChannelTabKind,
    ): Result<ChannelTabContent> =
        YouTube.channelTab(channelId, params, owner, kind)

    suspend fun loadChannelVideos(
        channelId: String,
        channelName: String,
        channelAvatarUrl: String,
    ): Result<List<Video>> = runCatching {
        YouTube.channelVideos(channelId, channelName, channelAvatarUrl).getOrThrow().videos
    }

    suspend fun loadPlaylist(playlistId: String, continuation: String? = null): Result<VideoPlaylistPage> =
        YouTube.videoPlaylistPage(playlistId, continuation)

    private fun WatchMetadataResponse.CompactVideo.toVideo(hl: String?): Video? {
        val id = videoId?.takeIf { it.isNotBlank() } ?: return null
        val titleText = title?.simpleText ?: title?.runs?.joinToString("") { it.text.orEmpty() }
        if (titleText.isNullOrBlank()) return null

        val primaryChannelRun = longBylineText?.runs?.firstOrNull()
        val channelName = primaryChannelRun?.text?.trim().orEmpty()
        val channelId = resolvedChannelId
            ?: primaryChannelRun?.navigationEndpoint?.browseEndpoint?.browseId
            ?: ""

        val thumb = thumbnail?.thumbnails?.maxByOrNull { it.width ?: 0 }?.url
            ?: ThumbnailUrlResolver.buildHighQualityYoutubeThumbnail(id)
        val views = parseYouTubeViewCount(
            viewCountText?.simpleText ?: viewCountText?.runs?.joinToString("") { it.text.orEmpty() }
        )
        val durationSec = parseLengthText(
            lengthText?.simpleText ?: lengthText?.runs?.joinToString("") { it.text.orEmpty() }
        )
        val upload = publishedTimeText?.simpleText ?: publishedTimeText?.runs?.joinToString("") { it.text.orEmpty() }.orEmpty()
        val avatars = listOfNotNull(channelAvatarUrl).filter { it.isNotBlank() }.distinctBy { it.avatarImageIdentityKey() }
        return Video(
            id = id,
            title = titleText,
            channelName = channelName,
            channelId = channelId,
            thumbnailUrl = ThumbnailUrlResolver.normalizeVideoThumbnail(id, thumb),
            duration = durationSec,
            viewCount = views,
            uploadDate = upload,
            timestamp = RelativeUploadDateParser.parse(upload, hl) ?: 0L,
            channelThumbnailUrl = avatars.firstOrNull().orEmpty(),
            channelThumbnailUrls = avatars,
            isLive = isLive,
            collaborators = collaborators,
        )
    }
}
