package io.github.aedev.raivotube.innertube

import io.github.aedev.raivotube.data.model.Comment
import io.github.aedev.raivotube.data.model.Video
import io.github.aedev.raivotube.innertube.models.ReturnYouTubeDislikeResponse
import io.github.aedev.raivotube.innertube.models.YouTubeClient
import io.github.aedev.raivotube.innertube.models.YouTubeClient.Companion.WEB
import io.github.aedev.raivotube.innertube.models.YouTubeLocale
import io.github.aedev.raivotube.innertube.models.response.ChannelSearchResponse
import io.github.aedev.raivotube.innertube.models.response.ChannelVideosResponse
import io.github.aedev.raivotube.innertube.models.response.PlayerResponse
import io.github.aedev.raivotube.innertube.models.response.ResolveUrlResponse
import io.github.aedev.raivotube.innertube.models.response.channelVideoCountText
import io.github.aedev.raivotube.innertube.pages.VideoCommentsPage
import io.github.aedev.raivotube.innertube.pages.VideoCommentsPanelHeader
import io.github.aedev.raivotube.innertube.pages.VideoCommentsSection
import io.github.aedev.raivotube.innertube.pages.VideoDescriptionPage
import io.github.aedev.raivotube.innertube.pages.VideoPlaylistPage
import io.github.aedev.raivotube.innertube.pages.channel.CHANNEL_SEARCH_FALLBACK_LANGUAGE
import io.github.aedev.raivotube.innertube.pages.channel.ChannelAbout
import io.github.aedev.raivotube.innertube.pages.channel.ChannelHeader
import io.github.aedev.raivotube.innertube.pages.channel.ChannelPage
import io.github.aedev.raivotube.innertube.pages.channel.ChannelShortsPage
import io.github.aedev.raivotube.innertube.pages.channel.ChannelSortOption
import io.github.aedev.raivotube.innertube.pages.channel.ChannelTabContent
import io.github.aedev.raivotube.innertube.pages.channel.ChannelTabKind
import io.github.aedev.raivotube.innertube.pages.channel.channelAboutContinuation
import io.github.aedev.raivotube.innertube.pages.channel.channelSortOptions
import io.github.aedev.raivotube.innertube.pages.channel.parseChannelSearchResponse
import io.github.aedev.raivotube.innertube.pages.channel.parseLengthText
import io.github.aedev.raivotube.innertube.pages.channel.shouldSearchChannelInEnglish
import io.github.aedev.raivotube.innertube.pages.channel.toChannelAbout
import io.github.aedev.raivotube.innertube.pages.channel.toChannelHeader
import io.github.aedev.raivotube.innertube.pages.channel.toChannelShortsPage
import io.github.aedev.raivotube.innertube.pages.channel.toChannelTabContent
import io.github.aedev.raivotube.innertube.pages.channel.toChannelTabs
import io.github.aedev.raivotube.innertube.pages.parseYouTubeViewCount
import io.github.aedev.raivotube.innertube.pages.reel.ReelItem
import io.github.aedev.raivotube.innertube.pages.reel.ReelLockup
import io.github.aedev.raivotube.innertube.pages.reel.ReelParams
import io.github.aedev.raivotube.innertube.pages.reel.ReelSequencePage
import io.github.aedev.raivotube.innertube.pages.reel.toReelItem
import io.github.aedev.raivotube.innertube.pages.reel.toReelLockups
import io.github.aedev.raivotube.innertube.pages.reel.toReelSequencePage
import io.github.aedev.raivotube.innertube.pages.renderer.FeedItem
import io.github.aedev.raivotube.innertube.pages.renderer.FeedItemOwner
import io.github.aedev.raivotube.innertube.pages.renderer.lockupDateAndViews
import io.github.aedev.raivotube.innertube.pages.search.SearchResultsPage
import io.github.aedev.raivotube.innertube.pages.search.SearchSuggestion
import io.github.aedev.raivotube.innertube.pages.search.parseSearchSuggestions
import io.github.aedev.raivotube.innertube.pages.search.toSearchResultsPage
import io.github.aedev.raivotube.innertube.pages.throwIfRefused
import io.github.aedev.raivotube.innertube.pages.toCommentRepliesPage
import io.github.aedev.raivotube.innertube.pages.toVideoCommentsPage
import io.github.aedev.raivotube.innertube.pages.toVideoDescriptionPage
import io.github.aedev.raivotube.innertube.pages.toVideoPlaylistPage
import io.github.aedev.raivotube.innertube.pages.videoCommentsPanelHeader
import io.github.aedev.raivotube.innertube.pages.videoCommentsSection
import io.github.aedev.raivotube.utils.avatarImageIdentityKey
import io.github.aedev.raivotube.utils.relativedate.RelativeUploadDateParser
import io.ktor.client.call.body
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.Proxy
import java.util.concurrent.ConcurrentHashMap

object YouTube {
    private val innerTube = InnerTube()
    private val bodyGate = InnerTubeBodyGate()
    private const val CHANNEL_VIDEOS_PARAMS = "EgZ2aWRlb3PyBgQKAjoA"
    private const val CHANNEL_LIVE_PARAMS = "EgdzdHJlYW1z8gYECgJ6AA%3D%3D"
    private const val CHANNEL_SHORTS_PARAMS = "EgZzaG9ydHPyBgUKA5oBAA=="

    var locale: YouTubeLocale
        get() = innerTube.locale
        set(value) {
            innerTube.locale = value
        }
    var visitorData: String?
        get() = innerTube.visitorData
        set(value) {
            innerTube.visitorData = value
        }
    var onVisitorDataChanged: ((String?) -> Unit)?
        get() = innerTube.onVisitorDataChanged
        set(value) {
            innerTube.onVisitorDataChanged = value
        }
    var dataSyncId: String?
        get() = innerTube.dataSyncId
        set(value) {
            innerTube.dataSyncId = value
        }
    var cookie: String?
        get() = innerTube.cookie
        set(value) {
            innerTube.cookie = value
        }
    var proxy: Proxy?
        get() = innerTube.proxy
        set(value) {
            innerTube.proxy = value
        }
    var proxyAuth: String?
        get() = innerTube.proxyAuth
        set(value) {
            innerTube.proxyAuth = value
        }

    private val channelBrowses = ChannelBrowseCache(gate = bodyGate)
    private val resolvedChannelIds = ConcurrentHashMap<String, String>()

    private suspend inline fun <reified T> HttpResponse.parsedBody(): T = parsedBody(bodyGate)

    private suspend fun HttpResponse.parsedJson(): JsonElement = parsedJson(bodyGate)

    private suspend fun currentWebClient(): YouTubeClient = innerTube.webClients.live(WEB)

    suspend fun liveWebClient(client: YouTubeClient): YouTubeClient = innerTube.webClients.live(client)

    suspend fun ensureVisitorData(): String? {
        if (!visitorData.isNullOrBlank()) return visitorData
        return visitorData().getOrNull()?.also { visitorData = it }
    }

    suspend fun videoSearchSuggestions(query: String): Result<List<SearchSuggestion>> =
        runCatching {
            parseSearchSuggestions(innerTube.searchSuggestions(query).bodyAsText())
        }

    suspend fun videoSearch(
        query: String,
        params: String? = null,
        continuation: String? = null,
    ): Result<SearchResultsPage> =
        runCatching {
            ensureVisitorData()
            innerTube
                .webSearch(
                    client = currentWebClient(),
                    query = query.takeIf { continuation == null },
                    params = params?.takeIf { continuation == null },
                    continuation = continuation,
                    anonymous = true,
                    includeVisitorData = true,
                ).parsedBody<JsonObject>()
                .toSearchResultsPage()
        }

    suspend fun searchShorts(query: String): Result<List<ReelLockup>> =
        runCatching {
            ensureVisitorData()
            innerTube
                .webSearch(
                    client = currentWebClient(),
                    query = query,
                    params = ReelParams.SEARCH_SHORTS_FILTER,
                    anonymous = true,
                    includeVisitorData = true,
                ).parsedBody<JsonObject>()
                .toReelLockups()
        }

    suspend fun channel(idOrHandle: String): Result<ChannelPage> =
        runCatching {
            val response = channelBrowseJson(browseId = idOrHandle)
            response.throwIfRefused()
            val about = response.channelAboutContinuation()
                ?.let { token -> runCatching { channelBrowseJson(continuation = token, keep = true).toChannelAbout() }.getOrNull() }
            response.toChannelPage(response.toChannelHeader(idOrHandle).mergedWith(about))
        }

    suspend fun resolveChannelId(url: String): Result<String> =
        runCatching {
            resolvedChannelIds[url]?.let { return@runCatching it }
            val channelId = innerTube.resolveUrl(currentWebClient(), url)
                .body<ResolveUrlResponse>()
                .endpoint
                ?.browseEndpoint
                ?.browseId
                ?.takeIf { it.startsWith("UC") }
                ?: error("No channel behind $url")
            resolvedChannelIds[url] = channelId
            channelId
        }

    suspend fun channelLanding(channelId: String): Result<ChannelPage> =
        runCatching {
            val response = channelBrowseJson(browseId = channelId)
            response.throwIfRefused()
            response.toChannelPage(response.toChannelHeader(channelId))
        }

    private fun JsonElement.toChannelPage(header: ChannelHeader): ChannelPage {
        val tabs = toChannelTabs()
        return ChannelPage(
            header = header,
            tabs = tabs,
            initialTab = tabs.firstOrNull { it.selected }?.let { tab -> toChannelTabContent(tab.kind, header.toOwner()) },
        )
    }

    suspend fun channelTab(
        browseId: String,
        params: String,
        owner: FeedItemOwner = FeedItemOwner(id = browseId),
        kind: ChannelTabKind = ChannelTabKind.Unknown,
    ): Result<ChannelTabContent> =
        runCatching {
            channelBrowseJson(browseId = browseId, params = params).toChannelTabContent(kind, owner)
        }

    suspend fun channelTabContinuation(
        continuation: String,
        owner: FeedItemOwner,
        kind: ChannelTabKind = ChannelTabKind.Unknown,
    ): Result<ChannelTabContent> =
        runCatching {
            channelBrowseJson(continuation = continuation).toChannelTabContent(kind, owner)
        }

    private suspend fun channelBrowseJson(
        browseId: String? = null,
        params: String? = null,
        continuation: String? = null,
        keep: Boolean = continuation == null,
    ): JsonElement {
        val client = currentWebClient()
        val request = suspend { innerTube.channelBrowse(client, browseId, params, continuation) }
        if (!keep) return request().parsedJson()
        val key = ChannelBrowseCache.Key(
            browseId = browseId.takeIf { continuation == null },
            params = params.takeIf { continuation == null },
            continuation = continuation,
            locale = locale,
            visitorData = visitorData,
        )
        return channelBrowses.read(key, request) { it.bodyAsText() }
    }

    private fun ChannelHeader.mergedWith(about: ChannelAbout?): ChannelHeader =
        if (about == null) this else copy(
            description = about.description ?: description,
            subscriberCountText = about.subscriberCountText ?: subscriberCountText,
            videoCountText = about.videoCountText ?: videoCountText,
            joinedDateText = about.joinedDateText,
            viewCountText = about.viewCountText,
            countryText = about.countryText,
            canonicalUrl = about.canonicalUrl ?: canonicalUrl,
            links = about.links,
        )

    private fun ChannelHeader.toOwner() = FeedItemOwner(id = id, name = title, avatarUrl = avatarUrl, handle = handle)

    data class ChannelVideoSearchResult(
        val videos: List<Video>,
        val continuation: String?,
        val channelVideoCountText: String? = null,
        val sorts: List<ChannelSortOption> = emptyList(),
        val playlists: List<FeedItem.PlaylistItem> = emptyList(),
    )

    suspend fun channelSearch(
        channelId: String,
        channelName: String,
        channelThumbnailUrl: String,
        query: String,
    ): Result<ChannelVideoSearchResult> =
        runCatching {
            suspend fun search(searchLocale: YouTubeLocale): ChannelVideoSearchResult {
                val httpResponse = innerTube.channelSearch(currentWebClient(), channelId, query, searchLocale = searchLocale)
                val (response, element) = bodyGate.withPermit {
                    val lenientJson = Json { ignoreUnknownKeys = true; explicitNulls = false }
                    val rawBody = httpResponse.bodyAsText()
                    val json = lenientJson.parseToJsonElement(rawBody)
                    lenientJson.decodeFromJsonElement<ChannelSearchResponse>(json) to json
                }
                return parseChannelSearchResponse(response, element, channelId, channelName, channelThumbnailUrl)
            }
            val first = search(locale)
            if (!shouldSearchChannelInEnglish(first.videos.size + first.playlists.size, locale.hl)) return@runCatching first
            search(locale.copy(hl = CHANNEL_SEARCH_FALLBACK_LANGUAGE))
        }

    suspend fun channelVideos(
        channelId: String,
        channelName: String,
        channelThumbnailUrl: String,
    ): Result<ChannelVideoSearchResult> = channelVideosPage(channelId, channelName, channelThumbnailUrl, CHANNEL_VIDEOS_PARAMS, false)

    suspend fun channelVideosContinuation(
        continuation: String,
        channelId: String,
        channelName: String,
        channelThumbnailUrl: String,
    ): Result<ChannelVideoSearchResult> = channelVideosPage(channelId, channelName, channelThumbnailUrl, null, false, continuation)

    suspend fun channelLiveStreams(
        channelId: String,
        channelName: String,
        channelThumbnailUrl: String,
    ): Result<ChannelVideoSearchResult> = channelVideosPage(channelId, channelName, channelThumbnailUrl, CHANNEL_LIVE_PARAMS, true)

    suspend fun channelLiveStreamsContinuation(
        continuation: String,
        channelId: String,
        channelName: String,
        channelThumbnailUrl: String,
    ): Result<ChannelVideoSearchResult> = channelVideosPage(channelId, channelName, channelThumbnailUrl, null, true, continuation)

    suspend fun channelShorts(channelId: String): Result<ChannelShortsPage> =
        runCatching {
            channelBrowseJson(browseId = channelId, params = CHANNEL_SHORTS_PARAMS).jsonObject.toChannelShortsPage()
        }

    suspend fun channelShortsContinuation(continuation: String): Result<ChannelShortsPage> =
        runCatching {
            channelBrowseJson(continuation = continuation).jsonObject.toChannelShortsPage()
        }

    suspend fun videoPlaylistPage(
        playlistId: String,
        continuation: String? = null,
        params: String? = null,
    ): Result<VideoPlaylistPage> =
        runCatching {
            val response = innerTube.channelBrowse(
                client = currentWebClient(),
                channelId = "VL$playlistId".takeIf { continuation == null },
                params = params.takeIf { continuation == null },
                continuation = continuation,
            )
            response.parsedJson().toVideoPlaylistPage()
        }

    private suspend fun channelVideosPage(
        channelId: String,
        channelName: String,
        channelThumbnailUrl: String,
        params: String?,
        isLive: Boolean,
        continuation: String? = null,
    ): Result<ChannelVideoSearchResult> =
        runCatching {
            val client = currentWebClient()
            val httpResponse = innerTube.channelBrowse(
                client = client,
                channelId = if (continuation == null) channelId else null,
                params = params,
                continuation = continuation,
            )
            val (response, sorts) = bodyGate.withPermit {
                val rawBody = httpResponse.bodyAsText()
                val lenientJson = Json { ignoreUnknownKeys = true; explicitNulls = false }
                lenientJson.decodeFromString<ChannelVideosResponse>(rawBody) to Json.parseToJsonElement(rawBody).channelSortOptions()
            }
            parseChannelVideosResponse(response, channelId, channelName, channelThumbnailUrl, isLive).copy(sorts = sorts)
        }

    private fun parseChannelVideosResponse(
        response: ChannelVideosResponse,
        channelId: String,
        channelName: String,
        channelThumbnailUrl: String,
        isLive: Boolean,
    ): ChannelVideoSearchResult {
        val metadata = response.metadata?.channelMetadataRenderer
        val resolvedChannelId = metadata?.externalChannelId ?: metadata?.externalId ?: channelId
        val resolvedChannelName = metadata?.title?.takeIf { it.isNotBlank() } ?: channelName
        val resolvedThumbnail = metadata?.avatar?.thumbnails?.maxByOrNull { it.width ?: 0 }?.url ?: channelThumbnailUrl

        val richItems = mutableListOf<ChannelVideosResponse.RichItem>()
        response.onResponseReceivedActions?.flatMap {
            it.appendContinuationItemsAction?.continuationItems.orEmpty() +
                it.reloadContinuationItemsCommand?.continuationItems.orEmpty()
        }?.let { richItems += it }
        response.continuationContents?.richGridContinuation?.contents?.let { richItems += it }

        val tabs = response.contents?.twoColumnBrowseResultsRenderer?.tabs.orEmpty()
        val selectedTab = tabs.firstOrNull { it.tabRenderer?.selected == true }?.tabRenderer
            ?: tabs.firstOrNull { it.tabRenderer?.content?.richGridRenderer != null }?.tabRenderer
            ?: tabs.firstOrNull { it.expandableTabRenderer?.content?.richGridRenderer != null }?.expandableTabRenderer
        selectedTab?.content?.richGridRenderer?.contents?.let { richItems += it }

        val videos = mutableListOf<Video>()
        var nextContinuation: String? = null
        richItems.forEach { richItem ->
            val content = richItem.richItemRenderer?.content
            content?.lockupViewModel
                ?.let { parseLockupViewModel(it, resolvedChannelId, resolvedChannelName, resolvedThumbnail, isLive) }
                ?.let { videos.add(it) }
            content?.videoRenderer
                ?.let { parseBrowseVideoRenderer(it, resolvedChannelId, resolvedChannelName, resolvedThumbnail, isLive) }
                ?.let { videos.add(it) }
            richItem.continuationItemRenderer?.continuationEndpoint?.continuationCommand?.token?.let { nextContinuation = it }
        }

        return ChannelVideoSearchResult(
            videos = videos.distinctBy { it.id },
            continuation = nextContinuation,
            channelVideoCountText = response.channelVideoCountText(),
        )
    }

    private fun parseLockupViewModel(
        lockup: ChannelVideosResponse.LockupViewModel,
        channelId: String,
        channelName: String,
        channelThumbnailUrl: String,
        isLive: Boolean,
    ): Video? {
        val videoId = lockup.contentId ?: return null
        val metadata = lockup.metadata?.lockupMetadataViewModel
        val title = metadata?.title?.content?.takeIf { it.isNotBlank() } ?: return null
        val thumbnail = lockup.contentImage?.thumbnailViewModel?.image?.sources?.maxByOrNull { it.width ?: 0 }?.url
            ?: "https://i.ytimg.com/vi/$videoId/hq720.jpg"
        val durationText = lockup.contentImage?.thumbnailViewModel?.overlays?.firstNotNullOfOrNull { overlay ->
            overlay.thumbnailBottomOverlayViewModel?.badges?.firstNotNullOfOrNull { it.thumbnailBadgeViewModel?.text }
        }
        val parts = metadata.metadata?.contentMetadataViewModel?.metadataRows?.firstOrNull()?.metadataParts
            ?.mapNotNull { it.text?.content?.takeIf(String::isNotBlank) }.orEmpty()
        val (viewsText, uploadText, uploadTimestamp) = lockupDateAndViews(parts, locale.hl)
        return Video(
            id = videoId,
            title = title,
            channelName = channelName,
            channelId = channelId,
            thumbnailUrl = thumbnail,
            duration = parseLengthText(durationText),
            viewCount = parseYouTubeViewCount(viewsText),
            uploadDate = uploadText,
            timestamp = uploadTimestamp ?: 0L,
            channelThumbnailUrl = channelThumbnailUrl,
            isLive = isLive || viewsText?.contains("watching", ignoreCase = true) == true,
        )
    }

    private fun parseBrowseVideoRenderer(
        r: ChannelVideosResponse.VideoRenderer,
        channelId: String,
        channelName: String,
        channelThumbnailUrl: String,
        isLive: Boolean,
    ): Video? {
        val videoId = r.videoId ?: return null
        val title = r.title?.textValue()?.takeIf { it.isNotBlank() } ?: return null
        val thumbnail = r.thumbnail?.thumbnails?.maxByOrNull { it.width ?: 0 }?.url
            ?: "https://i.ytimg.com/vi/$videoId/hq720.jpg"
        val uploadText = r.publishedTimeText?.textValue().orEmpty()
        val viewsText = r.viewCountText?.textValue()
        val linkedAvatar = r.channelThumbnailSupportedRenderers?.channelThumbnailWithLinkRenderer?.thumbnail?.thumbnails?.maxByOrNull { it.width ?: 0 }?.url
        val avatars = listOfNotNull(linkedAvatar, channelThumbnailUrl).filter { it.isNotBlank() }.distinctBy { it.avatarImageIdentityKey() }
        return Video(
            id = videoId,
            title = title,
            channelName = channelName,
            channelId = channelId,
            thumbnailUrl = thumbnail,
            duration = parseLengthText(r.lengthText?.textValue()),
            viewCount = parseYouTubeViewCount(viewsText),
            uploadDate = uploadText,
            timestamp = RelativeUploadDateParser.parse(uploadText, locale.hl) ?: 0L,
            channelThumbnailUrl = avatars.firstOrNull().orEmpty(),
            channelThumbnailUrls = avatars,
            isLive = isLive || viewsText?.contains("watching", ignoreCase = true) == true,
        )
    }

    private fun ChannelVideosResponse.SimpleText.textValue(): String? = simpleText ?: runs?.joinToString("") { it.text.orEmpty() }

    suspend fun player(
        videoId: String,
        playlistId: String? = null,
        client: YouTubeClient,
        signatureTimestamp: Int? = null,
        poToken: String? = null,
        localeOverride: YouTubeLocale? = null,
        apiUrl: String? = null,
    ): Result<PlayerResponse> =
        runCatching {
            innerTube.player(client, videoId, playlistId, signatureTimestamp, poToken, localeOverride, apiUrl).parsedBody<PlayerResponse>()
        }

    suspend fun watchNextJson(
        videoId: String,
        playlistId: String? = null,
    ): Result<JsonElement> =
        runCatching {
            innerTube.nextWatch(videoId = videoId, playlistId = playlistId).parsedJson()
        }

    suspend fun relatedContinuationJson(continuation: String): Result<JsonElement> =
        runCatching {
            innerTube.nextWatch(continuation = continuation).parsedJson()
        }

    fun videoDescription(
        watchNext: JsonElement,
        videoId: String,
    ): VideoDescriptionPage = watchNext.toVideoDescriptionPage(videoId)

    fun commentsSection(watchNext: JsonElement): VideoCommentsSection? = watchNext.videoCommentsSection()

    fun commentsPanelHeader(watchNext: JsonElement): VideoCommentsPanelHeader? = watchNext.videoCommentsPanelHeader()

    suspend fun comments(
        continuation: String,
        ownVideoId: String?,
    ): Result<VideoCommentsPage> =
        runCatching {
            innerTube.nextWatch(continuation = continuation).parsedJson().toVideoCommentsPage(ownVideoId)
        }

    suspend fun commentReplies(
        continuation: String,
        ownVideoId: String?,
    ): Result<VideoCommentsPage> =
        runCatching {
            innerTube.nextWatch(continuation = continuation).parsedJson().toCommentRepliesPage(ownVideoId)
        }

    suspend fun returnYouTubeDislike(videoId: String): Result<ReturnYouTubeDislikeResponse> =
        runCatching {
            innerTube.returnYouTubeDislike(videoId).body<ReturnYouTubeDislikeResponse>()
        }

    suspend fun shorts(sequenceParams: String? = null): Result<ReelSequencePage> =
        runCatching {
            ensureVisitorData()
            val params = sequenceParams ?: ReelParams.INITIAL_SEQUENCE
            runCatching { innerTube.reel(YouTubeClient.IOS, params).parsedBody<JsonObject>().toReelSequencePage() }
                .getOrNull()
                ?.takeIf { it.entries.isNotEmpty() }
                ?: innerTube.reel(YouTubeClient.ANDROID, params).parsedBody<JsonObject>().toReelSequencePage()
        }

    suspend fun shortsFromVideo(videoId: String): Result<ReelSequencePage> = shorts(ReelParams.seedSequenceParams(videoId))

    suspend fun reelItem(videoId: String): Result<ReelItem?> =
        runCatching {
            innerTube.reelItemWatch(client = currentWebClient(), videoId = videoId).parsedBody<JsonObject>().toReelItem(videoId)
        }

    suspend fun reelComments(
        continuation: String,
        ownVideoId: String?,
    ): Result<VideoCommentsPage> =
        runCatching {
            innerTube.webBrowseContinuation(currentWebClient(), continuation).parsedJson().toVideoCommentsPage(ownVideoId)
        }

    suspend fun reelCommentReplies(
        continuation: String,
        ownVideoId: String?,
    ): Result<VideoCommentsPage> =
        runCatching {
            innerTube.webBrowseContinuation(currentWebClient(), continuation).parsedJson().toCommentRepliesPage(ownVideoId)
        }

    private val visitorDataMint =
        VisitorDataMint(
            visitorId = {
                innerTube.visitorId(currentWebClient()).body<JsonObject>()["responseContext"]
                    ?.jsonObject?.get("visitorData")?.jsonPrimitive?.contentOrNull
            },
            swJsData = {
                Json.parseToJsonElement(innerTube.getSwJsData().bodyAsText().substring(5))
                    .jsonArray[0].jsonArray[2].jsonArray
                    .first {
                        (it as? JsonPrimitive)?.contentOrNull?.let { candidate ->
                            VisitorDataMint.VISITOR_DATA.containsMatchIn(candidate)
                        } ?: false
                    }.jsonPrimitive.content
            },
        )

    suspend fun visitorData(): Result<String> = runCatching { visitorDataMint.mint() }
}
