package io.github.aedev.flowmusic.innertube

import io.github.aedev.flowmusic.innertube.models.AlbumItem
import io.github.aedev.flowmusic.innertube.models.Artist
import io.github.aedev.flowmusic.innertube.models.BrowseEndpoint
import io.github.aedev.flowmusic.innertube.models.GridRenderer
import io.github.aedev.flowmusic.innertube.models.MusicCarouselShelfRenderer
import io.github.aedev.flowmusic.innertube.models.MusicResponsiveHeaderRenderer
import io.github.aedev.flowmusic.innertube.models.PlaylistItem
import io.github.aedev.flowmusic.innertube.models.SearchSuggestions
import io.github.aedev.flowmusic.innertube.models.SongItem
import io.github.aedev.flowmusic.innertube.models.WatchEndpoint
import io.github.aedev.flowmusic.innertube.models.YouTubeClient
import io.github.aedev.flowmusic.innertube.models.YouTubeClient.Companion.ANDROID_MUSIC
import io.github.aedev.flowmusic.innertube.models.YouTubeClient.Companion.WEB
import io.github.aedev.flowmusic.innertube.models.YouTubeClient.Companion.WEB_REMIX
import io.github.aedev.flowmusic.innertube.models.YouTubeLocale
import io.github.aedev.flowmusic.innertube.models.body.BrowseBody
import io.github.aedev.flowmusic.innertube.models.getContinuation
import io.github.aedev.flowmusic.innertube.models.getItems
import io.github.aedev.flowmusic.innertube.models.oddElements
import io.github.aedev.flowmusic.innertube.models.response.BrowseResponse
import io.github.aedev.flowmusic.innertube.models.response.GetQueueResponse
import io.github.aedev.flowmusic.innertube.models.response.GetSearchSuggestionsResponse
import io.github.aedev.flowmusic.innertube.models.response.GetTranscriptResponse
import io.github.aedev.flowmusic.innertube.models.response.NextResponse
import io.github.aedev.flowmusic.innertube.models.response.PlayerResponse
import io.github.aedev.flowmusic.innertube.models.response.ResolveUrlResponse
import io.github.aedev.flowmusic.innertube.models.response.SearchResponse
import io.github.aedev.flowmusic.innertube.pages.AlbumPage
import io.github.aedev.flowmusic.innertube.pages.ArtistItemsContinuationPage
import io.github.aedev.flowmusic.innertube.pages.ArtistItemsPage
import io.github.aedev.flowmusic.innertube.pages.ArtistPage
import io.github.aedev.flowmusic.innertube.pages.BrowseResult
import io.github.aedev.flowmusic.innertube.pages.ChartsPage
import io.github.aedev.flowmusic.innertube.pages.ExplorePage
import io.github.aedev.flowmusic.innertube.pages.HomePage
import io.github.aedev.flowmusic.innertube.pages.MoodAndGenres
import io.github.aedev.flowmusic.innertube.pages.NewReleaseAlbumPage
import io.github.aedev.flowmusic.innertube.pages.NextPage
import io.github.aedev.flowmusic.innertube.pages.NextResult
import io.github.aedev.flowmusic.innertube.pages.PlaylistContinuationPage
import io.github.aedev.flowmusic.innertube.pages.PlaylistPage
import io.github.aedev.flowmusic.innertube.pages.RelatedPage
import io.github.aedev.flowmusic.innertube.pages.SearchPage
import io.github.aedev.flowmusic.innertube.pages.SearchResult
import io.github.aedev.flowmusic.innertube.pages.SearchSuggestionPage
import io.github.aedev.flowmusic.innertube.pages.SearchSummaryPage
import io.github.aedev.flowmusic.innertube.pages.TimedLyricLine
import io.github.aedev.flowmusic.innertube.pages.timedLyricLines
import io.ktor.client.call.body
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.Proxy

object YouTube {
    private val innerTube = InnerTube()
    private val bodyGate = InnerTubeBodyGate()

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

    private suspend inline fun <reified T> HttpResponse.parsedBody(): T = parsedBody(bodyGate)

    private fun currentMusicClient(): YouTubeClient = innerTube.webClients.current(WEB_REMIX)

    private suspend fun currentWebClient(): YouTubeClient = innerTube.webClients.live(WEB)

    suspend fun liveWebClient(client: YouTubeClient): YouTubeClient = innerTube.webClients.live(client)

    suspend fun ensureVisitorData(): String? {
        if (!visitorData.isNullOrBlank()) return visitorData
        return visitorData().getOrNull()?.also { visitorData = it }
    }

    suspend fun searchSuggestions(query: String): Result<SearchSuggestions> =
        runCatching {
            val response = innerTube.getSearchSuggestions(currentMusicClient(), query).body<GetSearchSuggestionsResponse>()
            SearchSuggestions(
                queries =
                    response.contents
                        ?.getOrNull(0)
                        ?.searchSuggestionsSectionRenderer
                        ?.contents
                        ?.mapNotNull { content ->
                            content.searchSuggestionRenderer
                                ?.suggestion
                                ?.runs
                                ?.joinToString(separator = "") { it.text }
                        }.orEmpty(),
                recommendedItems =
                    response.contents
                        ?.getOrNull(1)
                        ?.searchSuggestionsSectionRenderer
                        ?.contents
                        ?.mapNotNull {
                            it.musicResponsiveListItemRenderer?.let { renderer ->
                                SearchSuggestionPage.fromMusicResponsiveListItemRenderer(renderer)
                            }
                        }.orEmpty(),
            )
        }

    suspend fun searchSummary(query: String): Result<SearchSummaryPage> =
        runCatching {
            SearchSummaryPage.fromSearchResponse(innerTube.search(currentMusicClient(), query).parsedBody<SearchResponse>())
        }

    suspend fun search(
        query: String,
        filter: SearchFilter,
    ): Result<SearchResult> =
        runCatching {
            val response = innerTube.search(currentMusicClient(), query, filter.value).parsedBody<SearchResponse>()
            val shelf =
                response.contents
                    ?.tabbedSearchResultsRenderer
                    ?.tabs
                    ?.firstOrNull()
                    ?.tabRenderer
                    ?.content
                    ?.sectionListRenderer
                    ?.contents
                    ?.firstNotNullOfOrNull { it.musicShelfRenderer }
            SearchResult(
                items = shelf?.contents?.getItems()?.mapNotNull(SearchPage::toYTItem).orEmpty(),
                continuation = shelf?.continuations?.getContinuation(),
            )
        }

    suspend fun searchContinuation(continuation: String): Result<SearchResult> =
        runCatching {
            val response = innerTube.search(currentMusicClient(), continuation = continuation).parsedBody<SearchResponse>()
            SearchResult(
                items =
                    response.continuationContents
                        ?.musicShelfContinuation
                        ?.contents
                        ?.mapNotNull { SearchPage.toYTItem(it.musicResponsiveListItemRenderer) }
                        .orEmpty(),
                continuation =
                    response.continuationContents
                        ?.musicShelfContinuation
                        ?.continuations
                        ?.getContinuation(),
            )
        }

    suspend fun album(
        browseId: String,
        withSongs: Boolean = true,
    ): Result<AlbumPage> =
        runCatching {
            val response = innerTube.browse(currentMusicClient(), browseId).parsedBody<BrowseResponse>()
            if (browseId.contains("FEmusic_library_privately_owned_release_detail")) {
                val playlistId =
                    response.header
                        ?.musicDetailHeaderRenderer
                        ?.menu
                        ?.menuRenderer
                        ?.topLevelButtons
                        ?.firstOrNull()
                        ?.buttonRenderer
                        ?.navigationEndpoint
                        ?.watchPlaylistEndpoint
                        ?.playlistId!!
                val albumItem =
                    AlbumItem(
                        browseId = browseId,
                        playlistId = playlistId,
                        title = response.header.musicDetailHeaderRenderer.title.runs?.firstOrNull()?.text!!,
                        artists =
                            response.header.musicDetailHeaderRenderer.subtitle.runs
                                ?.filter { it.navigationEndpoint != null }
                                ?.map { Artist(name = it.text, id = it.navigationEndpoint?.browseEndpoint?.browseId) },
                        year = response.header.musicDetailHeaderRenderer.subtitle.runs?.lastOrNull()?.text?.toIntOrNull(),
                        thumbnail = response.header.musicDetailHeaderRenderer.thumbnail.croppedSquareThumbnailRenderer?.thumbnail?.thumbnails?.lastOrNull()!!.url,
                        explicit = false,
                    )
                return@runCatching AlbumPage(
                    album = albumItem,
                    songs =
                        response.contents
                            ?.singleColumnBrowseResultsRenderer
                            ?.tabs?.firstOrNull()?.tabRenderer?.content?.sectionListRenderer?.contents?.firstOrNull()
                            ?.musicShelfRenderer?.contents?.getItems()
                            ?.mapNotNull { AlbumPage.getSong(it, albumItem) }!!
                            .toMutableList(),
                    otherVersions = emptyList(),
                )
            }
            val header =
                response.contents
                    ?.twoColumnBrowseResultsRenderer
                    ?.tabs
                    ?.firstOrNull()
                    ?.tabRenderer
                    ?.content
                    ?.sectionListRenderer
                    ?.contents
                    ?.firstOrNull()
                    ?.musicResponsiveHeaderRenderer
            val playlistId = response.microformat?.microformatDataRenderer?.urlCanonical?.substringAfterLast('=')!!
            val albumItem =
                AlbumItem(
                    browseId = browseId,
                    playlistId = playlistId,
                    title = header?.title?.runs?.firstOrNull()?.text!!,
                    artists =
                        header.straplineTextOne?.runs?.oddElements()?.map {
                            Artist(name = it.text, id = it.navigationEndpoint?.browseEndpoint?.browseId)
                        }.orEmpty(),
                    year = header.subtitle?.runs?.lastOrNull()?.text?.toIntOrNull(),
                    thumbnail = header.thumbnail?.musicThumbnailRenderer?.thumbnail?.thumbnails?.lastOrNull()?.url!!,
                    explicit = AlbumPage.isExplicit(header),
                )
            AlbumPage(
                album = albumItem,
                songs = if (withSongs) albumSongs(playlistId, albumItem).getOrThrow() else emptyList(),
                otherVersions = AlbumPage.otherVersions(response, albumItem),
                durationText = AlbumPage.durationText(header),
            )
        }

    suspend fun albumSongs(
        playlistId: String,
        album: AlbumItem? = null,
    ): Result<List<SongItem>> =
        runCatching {
            var response = innerTube.browse(currentMusicClient(), "VL$playlistId").parsedBody<BrowseResponse>()
            val playlistShelf =
                response.contents
                    ?.twoColumnBrowseResultsRenderer
                    ?.secondaryContents
                    ?.sectionListRenderer
                    ?.contents
                    ?.firstOrNull()
                    ?.musicPlaylistShelfRenderer
            val songs = playlistShelf?.contents?.getItems()?.mapNotNull { AlbumPage.getSong(it, album) }!!.toMutableList()
            var continuation = playlistShelf.contents.getContinuation()
            val seen = mutableSetOf<String>()
            var requests = 0
            while (continuation != null && requests < 50 && seen.add(continuation)) {
                requests++
                response = innerTube.browse(currentMusicClient(), continuation = continuation).parsedBody<BrowseResponse>()
                songs +=
                    response.onResponseReceivedActions
                        ?.firstOrNull()
                        ?.appendContinuationItemsAction
                        ?.continuationItems
                        ?.getItems()
                        ?.mapNotNull { AlbumPage.getSong(it, album) }
                        .orEmpty()
                continuation = response.continuationContents?.musicPlaylistShelfContinuation?.continuations?.getContinuation()
            }
            songs
        }

    suspend fun artist(browseId: String): Result<ArtistPage> =
        runCatching {
            ArtistPage.fromBrowseResponse(browseId, innerTube.browse(currentMusicClient(), browseId).parsedBody<BrowseResponse>())
        }

    suspend fun artistItems(endpoint: BrowseEndpoint): Result<ArtistItemsPage> =
        runCatching {
            val response = innerTube.browse(currentMusicClient(), endpoint.browseId, endpoint.params).parsedBody<BrowseResponse>()
            val sectionContent =
                response.contents
                    ?.singleColumnBrowseResultsRenderer
                    ?.tabs
                    ?.firstOrNull()
                    ?.tabRenderer
                    ?.content
                    ?.sectionListRenderer
                    ?.contents
                    ?.firstOrNull()
            val gridRenderer = sectionContent?.gridRenderer
            val musicCarouselShelfRenderer = sectionContent?.musicCarouselShelfRenderer
            val musicPlaylistShelfRenderer = sectionContent?.musicPlaylistShelfRenderer
            val musicShelfRenderer = sectionContent?.musicShelfRenderer
            when {
                gridRenderer != null ->
                    ArtistItemsPage(
                        title = gridRenderer.header?.gridHeaderRenderer?.title?.runs?.firstOrNull()?.text.orEmpty(),
                        items = gridRenderer.items.mapNotNull { it.musicTwoRowItemRenderer?.let(ArtistItemsPage::fromMusicTwoRowItemRenderer) },
                        continuation = gridRenderer.continuations?.getContinuation(),
                    )
                musicCarouselShelfRenderer != null ->
                    ArtistItemsPage(
                        title = musicCarouselShelfRenderer.header?.musicCarouselShelfBasicHeaderRenderer?.title?.runs?.firstOrNull()?.text.orEmpty(),
                        items =
                            musicCarouselShelfRenderer.contents.mapNotNull { content ->
                                content.musicTwoRowItemRenderer?.let(ArtistItemsPage::fromMusicTwoRowItemRenderer)
                                    ?: content.musicResponsiveListItemRenderer?.let(ArtistItemsPage::fromMusicResponsiveListItemRenderer)
                            },
                        continuation = null,
                    )
                musicShelfRenderer != null ->
                    ArtistItemsPage(
                        title =
                            musicShelfRenderer.title?.runs?.firstOrNull()?.text
                                ?: response.header?.musicHeaderRenderer?.title?.runs?.firstOrNull()?.text.orEmpty(),
                        items = musicShelfRenderer.contents?.getItems()?.mapNotNull(ArtistItemsPage::fromMusicResponsiveListItemRenderer).orEmpty(),
                        continuation = musicShelfRenderer.continuations?.getContinuation(),
                    )
                else ->
                    ArtistItemsPage(
                        title = response.header?.musicHeaderRenderer?.title?.runs?.firstOrNull()?.text.orEmpty(),
                        items = musicPlaylistShelfRenderer?.contents?.getItems()?.mapNotNull(ArtistItemsPage::fromMusicResponsiveListItemRenderer).orEmpty(),
                        continuation = musicPlaylistShelfRenderer?.contents?.getContinuation(),
                    )
            }
        }

    suspend fun artistItemsContinuation(continuation: String): Result<ArtistItemsContinuationPage> =
        runCatching {
            val response = innerTube.browse(currentMusicClient(), continuation = continuation).parsedBody<BrowseResponse>()
            when {
                response.continuationContents?.gridContinuation != null -> {
                    val grid = response.continuationContents.gridContinuation
                    ArtistItemsContinuationPage(
                        items = grid.items.mapNotNull { it.musicTwoRowItemRenderer?.let(ArtistItemsPage::fromMusicTwoRowItemRenderer) },
                        continuation = grid.continuations?.getContinuation(),
                    )
                }
                response.continuationContents?.musicPlaylistShelfContinuation != null -> {
                    val shelf = response.continuationContents.musicPlaylistShelfContinuation
                    ArtistItemsContinuationPage(
                        items = shelf.contents.getItems().mapNotNull(ArtistItemsPage::fromMusicResponsiveListItemRenderer),
                        continuation = shelf.continuations?.getContinuation(),
                    )
                }
                response.continuationContents?.musicShelfContinuation != null -> {
                    val shelf = response.continuationContents.musicShelfContinuation
                    ArtistItemsContinuationPage(
                        items = shelf.contents?.getItems()?.mapNotNull(ArtistItemsPage::fromMusicResponsiveListItemRenderer).orEmpty(),
                        continuation = shelf.continuations?.getContinuation(),
                    )
                }
                else -> {
                    val items = response.onResponseReceivedActions?.firstOrNull()?.appendContinuationItemsAction?.continuationItems
                    ArtistItemsContinuationPage(
                        items = items?.getItems()?.mapNotNull(ArtistItemsPage::fromMusicResponsiveListItemRenderer).orEmpty(),
                        continuation = items?.getContinuation(),
                    )
                }
            }
        }

    private suspend fun podcastHeader(playlistId: String): MusicResponsiveHeaderRenderer? =
        runCatching {
            innerTube
                .browse(client = currentMusicClient(), browseId = "MPSP$playlistId", setLogin = true)
                .parsedBody<BrowseResponse>()
                .contents
                ?.twoColumnBrowseResultsRenderer
                ?.tabs
                ?.firstOrNull()
                ?.tabRenderer
                ?.content
                ?.sectionListRenderer
                ?.contents
                ?.firstOrNull()
                ?.musicResponsiveHeaderRenderer
        }.getOrNull()

    suspend fun playlist(playlistId: String): Result<PlaylistPage> =
        runCatching {
            val response =
                innerTube.browse(client = currentMusicClient(), browseId = "VL$playlistId", setLogin = true).parsedBody<BrowseResponse>()
            val base =
                response.contents
                    ?.twoColumnBrowseResultsRenderer
                    ?.tabs
                    ?.firstOrNull()
                    ?.tabRenderer
                    ?.content
                    ?.sectionListRenderer
                    ?.contents
                    ?.firstOrNull()
            val header =
                base?.musicResponsiveHeaderRenderer
                    ?: base?.musicEditablePlaylistDetailHeaderRenderer?.header?.musicResponsiveHeaderRenderer
                    ?: podcastHeader(playlistId)
            val editable = base?.musicEditablePlaylistDetailHeaderRenderer != null

            PlaylistPage(
                playlist =
                    PlaylistItem(
                        id = playlistId,
                        title = header?.title?.runs?.firstOrNull()?.text!!,
                        author =
                            header.straplineTextOne?.runs?.firstOrNull()?.let {
                                Artist(name = it.text, id = it.navigationEndpoint?.browseEndpoint?.browseId)
                            },
                        songCountText = header.secondSubtitle?.runs?.firstOrNull()?.text,
                        thumbnail = header.thumbnail?.musicThumbnailRenderer?.thumbnail?.thumbnails?.lastOrNull()?.url!!,
                        playEndpoint = null,
                        shuffleEndpoint =
                            header.buttons
                                .lastOrNull()
                                ?.menuRenderer
                                ?.items
                                ?.firstOrNull()
                                ?.menuNavigationItemRenderer
                                ?.navigationEndpoint
                                ?.watchPlaylistEndpoint,
                        radioEndpoint =
                            header.buttons
                                .getOrNull(2)
                                ?.menuRenderer
                                ?.items
                                ?.find { it.menuNavigationItemRenderer?.icon?.iconType == "MIX" }
                                ?.menuNavigationItemRenderer
                                ?.navigationEndpoint
                                ?.watchPlaylistEndpoint,
                        isEditable = editable,
                    ),
                songs =
                    response.contents
                        ?.twoColumnBrowseResultsRenderer
                        ?.secondaryContents
                        ?.sectionListRenderer
                        ?.contents
                        ?.firstOrNull()
                        ?.musicPlaylistShelfRenderer
                        ?.contents
                        ?.getItems()
                        ?.mapNotNull(PlaylistPage::fromMusicResponsiveListItemRenderer)
                        ?: emptyList(),
                songsContinuation =
                    response.contents
                        ?.twoColumnBrowseResultsRenderer
                        ?.secondaryContents
                        ?.sectionListRenderer
                        ?.contents
                        ?.firstOrNull()
                        ?.musicPlaylistShelfRenderer
                        ?.contents
                        ?.getContinuation(),
                continuation =
                    response.contents
                        ?.twoColumnBrowseResultsRenderer
                        ?.secondaryContents
                        ?.sectionListRenderer
                        ?.continuations
                        ?.getContinuation(),
                trackCount = PlaylistPage.trackCountFrom(header.secondSubtitle),
            )
        }

    suspend fun playlistContinuation(continuation: String): Result<PlaylistContinuationPage> =
        runCatching {
            val response =
                innerTube
                    .browse(client = currentMusicClient(), continuation = continuation, browseId = "", setLogin = true)
                    .parsedBody<BrowseResponse>()
            val mainContents =
                response.continuationContents
                    ?.sectionListContinuation
                    ?.contents
                    ?.flatMap { it.musicPlaylistShelfRenderer?.contents.orEmpty() }
                    .orEmpty()
            val appendedContents =
                response.onResponseReceivedActions
                    ?.firstOrNull()
                    ?.appendContinuationItemsAction
                    ?.continuationItems
                    .orEmpty()
            val songs =
                (mainContents + appendedContents)
                    .mapNotNull { it.musicResponsiveListItemRenderer }
                    .mapNotNull(PlaylistPage::fromMusicResponsiveListItemRenderer)
            val nextContinuation =
                response.continuationContents?.sectionListContinuation?.continuations?.getContinuation()
                    ?: response.continuationContents?.musicPlaylistShelfContinuation?.continuations?.getContinuation()
                    ?: response.continuationContents?.musicShelfContinuation?.continuations?.getContinuation()
                    ?: response.onResponseReceivedActions?.firstOrNull()?.appendContinuationItemsAction?.continuationItems?.getContinuation()
            PlaylistContinuationPage(songs = songs, continuation = nextContinuation)
        }

    suspend fun home(
        continuation: String? = null,
        browseId: String = "FEmusic_home",
        params: String? = null,
    ): Result<HomePage> =
        runCatching {
            if (continuation != null) {
                return@runCatching homeContinuation(continuation).getOrThrow()
            }
            val response = innerTube.browse(currentMusicClient(), browseId = browseId, params = params).parsedBody<BrowseResponse>()
            val sectionListRender =
                response.contents
                    ?.singleColumnBrowseResultsRenderer
                    ?.tabs
                    ?.firstOrNull()
                    ?.tabRenderer
                    ?.content
                    ?.sectionListRenderer
            val sections =
                sectionListRender
                    ?.contents!!
                    .mapNotNull { it.musicCarouselShelfRenderer }
                    .mapNotNull { HomePage.Section.fromMusicCarouselShelfRenderer(it, chipPage = params != null) }
                    .toMutableList()
            val chips =
                sectionListRender.header
                    ?.chipCloudRenderer
                    ?.chips
                    ?.mapNotNull { HomePage.Chip.fromChipCloudChipRenderer(it) }
            HomePage(chips, sections, sectionListRender.continuations?.getContinuation())
        }

    private suspend fun homeContinuation(continuation: String): Result<HomePage> =
        runCatching {
            val response = innerTube.browse(currentMusicClient(), continuation = continuation).parsedBody<BrowseResponse>()
            HomePage(
                chips = null,
                sections =
                    response.continuationContents
                        ?.sectionListContinuation
                        ?.contents
                        ?.mapNotNull { it.musicCarouselShelfRenderer }
                        ?.mapNotNull { HomePage.Section.fromMusicCarouselShelfRenderer(it) }
                        .orEmpty(),
                continuation = response.continuationContents?.sectionListContinuation?.continuations?.getContinuation(),
            )
        }

    suspend fun explore(): Result<ExplorePage> =
        runCatching {
            val response = innerTube.browse(currentMusicClient(), browseId = "FEmusic_explore").parsedBody<BrowseResponse>()
            val contents =
                response.contents
                    ?.singleColumnBrowseResultsRenderer
                    ?.tabs
                    ?.firstOrNull()
                    ?.tabRenderer
                    ?.content
                    ?.sectionListRenderer
                    ?.contents
                    .orEmpty()
            ExplorePage(
                newReleaseAlbums =
                    contents
                        .find {
                            it.musicCarouselShelfRenderer?.header?.musicCarouselShelfBasicHeaderRenderer?.moreContentButton
                                ?.buttonRenderer?.navigationEndpoint?.browseEndpoint?.browseId == "FEmusic_new_releases_albums"
                        }?.musicCarouselShelfRenderer?.contents
                        ?.mapNotNull { it.musicTwoRowItemRenderer }
                        ?.mapNotNull(NewReleaseAlbumPage::fromMusicTwoRowItemRenderer)
                        .orEmpty(),
                moodAndGenres =
                    contents
                        .find {
                            it.musicCarouselShelfRenderer?.header?.musicCarouselShelfBasicHeaderRenderer?.moreContentButton
                                ?.buttonRenderer?.navigationEndpoint?.browseEndpoint?.browseId == "FEmusic_moods_and_genres"
                        }?.musicCarouselShelfRenderer?.contents
                        ?.mapNotNull { it.musicNavigationButtonRenderer }
                        ?.mapNotNull(MoodAndGenres.Companion::fromMusicNavigationButtonRenderer)
                        .orEmpty(),
            )
        }

    suspend fun newReleaseAlbums(): Result<List<AlbumItem>> =
        runCatching {
            val response = innerTube.browse(currentMusicClient(), browseId = "FEmusic_new_releases_albums").parsedBody<BrowseResponse>()
            response.contents
                ?.singleColumnBrowseResultsRenderer
                ?.tabs
                ?.firstOrNull()
                ?.tabRenderer
                ?.content
                ?.sectionListRenderer
                ?.contents
                ?.firstOrNull()
                ?.gridRenderer
                ?.items
                ?.mapNotNull { it.musicTwoRowItemRenderer }
                ?.mapNotNull(NewReleaseAlbumPage::fromMusicTwoRowItemRenderer)
                .orEmpty()
        }

    suspend fun moodAndGenres(): Result<List<MoodAndGenres>> =
        runCatching {
            val response = innerTube.browse(currentMusicClient(), browseId = "FEmusic_moods_and_genres").parsedBody<BrowseResponse>()
            response.contents
                ?.singleColumnBrowseResultsRenderer
                ?.tabs
                ?.firstOrNull()
                ?.tabRenderer
                ?.content
                ?.sectionListRenderer
                ?.contents!!
                .mapNotNull(MoodAndGenres.Companion::fromSectionListRendererContent)
        }

    suspend fun browse(
        browseId: String,
        params: String?,
    ): Result<BrowseResult> =
        runCatching {
            val response = innerTube.browse(currentMusicClient(), browseId = browseId, params = params).parsedBody<BrowseResponse>()
            BrowseResult(
                title = response.header?.musicHeaderRenderer?.title?.runs?.firstOrNull()?.text,
                items =
                    response.contents
                        ?.singleColumnBrowseResultsRenderer
                        ?.tabs
                        ?.firstOrNull()
                        ?.tabRenderer
                        ?.content
                        ?.sectionListRenderer
                        ?.contents
                        ?.mapNotNull { content ->
                            when {
                                content.gridRenderer != null ->
                                    BrowseResult.Item(
                                        title = content.gridRenderer.header?.gridHeaderRenderer?.title?.runs?.firstOrNull()?.text,
                                        items =
                                            content.gridRenderer.items
                                                .mapNotNull(GridRenderer.Item::musicTwoRowItemRenderer)
                                                .mapNotNull(RelatedPage.Companion::fromMusicTwoRowItemRenderer),
                                    )
                                content.musicCarouselShelfRenderer != null ->
                                    BrowseResult.Item(
                                        title = content.musicCarouselShelfRenderer.header?.musicCarouselShelfBasicHeaderRenderer?.title?.runs?.firstOrNull()?.text,
                                        items =
                                            content.musicCarouselShelfRenderer.contents
                                                .mapNotNull(MusicCarouselShelfRenderer.Content::musicTwoRowItemRenderer)
                                                .mapNotNull(RelatedPage.Companion::fromMusicTwoRowItemRenderer),
                                    )
                                else -> null
                            }
                        }.orEmpty(),
            )
        }

    suspend fun getChartsPage(
        country: String? = null,
        continuation: String? = null,
    ): Result<ChartsPage> =
        runCatching {
            val response =
                innerTube
                    .browse(
                        client = currentMusicClient(),
                        browseId = "FEmusic_charts",
                        params = "ggMGCgQIgAQ%3D",
                        continuation = continuation,
                        formData = country?.let { BrowseBody.FormData(selectedValues = listOf(it)) },
                    ).parsedBody<BrowseResponse>()
            ChartsPage.fromBrowseResponse(response, country)
        }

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

    suspend fun playerWeb(
        videoId: String,
        signatureTimestamp: Int?,
        poToken: String?,
        visitorData: String?,
        locale: YouTubeLocale,
        cpn: String?,
        reloadToken: String? = null,
        client: YouTubeClient = WEB,
    ): Result<PlayerResponse> =
        runCatching {
            innerTube
                .playerWeb(videoId, signatureTimestamp, poToken, visitorData, locale, cpn, reloadToken, innerTube.webClients.live(client))
                .parsedBody<PlayerResponse>()
        }

    suspend fun resolveMusicUrl(url: String): Result<String?> =
        runCatching {
            innerTube.musicResolveUrl(currentMusicClient(), url).parsedBody<ResolveUrlResponse>().endpoint?.watchEndpoint?.videoId
        }

    suspend fun next(
        endpoint: WatchEndpoint,
        continuation: String? = null,
    ): Result<NextResult> =
        runCatching {
            val response =
                innerTube
                    .next(
                        currentMusicClient(),
                        endpoint.videoId,
                        endpoint.playlistId,
                        endpoint.playlistSetVideoId,
                        endpoint.index,
                        endpoint.params,
                        continuation,
                    ).parsedBody<NextResponse>()
            val watchNextTabs =
                response.contents.singleColumnMusicWatchNextResultsRenderer
                    ?.tabbedRenderer
                    ?.watchNextTabbedResultsRenderer
                    ?.tabs
            val lyricsBrowseEndpoint = response.lyricsBrowseEndpoint()
            val relatedBrowseEndpoint =
                watchNextTabs?.firstNotNullOfOrNull { tab ->
                    tab.tabRenderer.endpoint?.browseEndpoint?.takeIf { it.browseId.startsWith("MPTRt") }
                }
            val playlistPanelRenderer =
                response.continuationContents?.playlistPanelContinuation
                    ?: watchNextTabs?.get(0)?.tabRenderer?.content?.musicQueueRenderer?.content?.playlistPanelRenderer!!
            val title =
                watchNextTabs?.get(0)?.tabRenderer?.content?.musicQueueRenderer?.header?.musicQueueHeaderRenderer?.subtitle?.runs?.firstOrNull()?.text
            val items =
                playlistPanelRenderer.contents.mapNotNull { content ->
                    content.playlistPanelVideoRenderer?.let(NextPage::fromPlaylistPanelVideoRenderer)?.let {
                        it to content.playlistPanelVideoRenderer.selected
                    }
                }
            val songs = items.map { it.first }
            val currentIndex = items.indexOfFirst { it.second }.takeIf { it != -1 }
            playlistPanelRenderer.contents
                .lastOrNull()
                ?.automixPreviewVideoRenderer
                ?.content
                ?.automixPlaylistVideoRenderer
                ?.navigationEndpoint
                ?.watchPlaylistEndpoint
                ?.let { watchPlaylistEndpoint ->
                    return@runCatching next(watchPlaylistEndpoint).getOrThrow().let { result ->
                        result.copy(
                            title = title,
                            items = songs + result.items,
                            lyricsEndpoint = lyricsBrowseEndpoint,
                            relatedEndpoint = relatedBrowseEndpoint,
                            currentIndex = currentIndex,
                            endpoint = watchPlaylistEndpoint,
                        )
                    }
                }
            NextResult(
                title = title,
                items = songs,
                currentIndex = currentIndex,
                lyricsEndpoint = lyricsBrowseEndpoint,
                relatedEndpoint = relatedBrowseEndpoint,
                continuation = playlistPanelRenderer.continuations?.getContinuation(),
                endpoint = endpoint,
            )
        }

    private fun NextResponse.lyricsBrowseEndpoint(): BrowseEndpoint? =
        contents.singleColumnMusicWatchNextResultsRenderer
            ?.tabbedRenderer
            ?.watchNextTabbedResultsRenderer
            ?.tabs
            ?.firstNotNullOfOrNull { tab ->
                tab.tabRenderer.endpoint?.browseEndpoint?.takeIf { it.browseId.startsWith("MPLYt") }
            }

    suspend fun lyricsEndpoint(videoId: String): Result<BrowseEndpoint?> =
        runCatching {
            innerTube.next(currentMusicClient(), videoId, null, null, null, null).parsedBody<NextResponse>().lyricsBrowseEndpoint()
        }

    suspend fun timedLyrics(endpoint: BrowseEndpoint): Result<List<TimedLyricLine>> =
        runCatching {
            timedLyricLines(innerTube.browse(ANDROID_MUSIC, endpoint.browseId, endpoint.params).parsedBody<JsonObject>())
        }

    suspend fun lyrics(endpoint: BrowseEndpoint): Result<String?> =
        runCatching {
            val response = innerTube.browse(currentMusicClient(), endpoint.browseId, endpoint.params).parsedBody<BrowseResponse>()
            response.contents
                ?.sectionListRenderer
                ?.contents
                ?.firstOrNull()
                ?.musicDescriptionShelfRenderer
                ?.description
                ?.runs
                ?.firstOrNull()
                ?.text
        }

    suspend fun related(endpoint: BrowseEndpoint): Result<RelatedPage> =
        runCatching {
            RelatedPage.fromBrowseResponse(innerTube.browse(currentMusicClient(), endpoint.browseId).parsedBody<BrowseResponse>())
        }

    suspend fun queue(
        videoIds: List<String>? = null,
        playlistId: String? = null,
    ): Result<List<SongItem>> =
        runCatching {
            innerTube
                .getQueue(currentMusicClient(), videoIds, playlistId)
                .parsedBody<GetQueueResponse>()
                .queueDatas
                .mapNotNull { it.content.playlistPanelVideoRenderer?.let(NextPage::fromPlaylistPanelVideoRenderer) }
        }

    suspend fun transcript(videoId: String): Result<String> =
        runCatching {
            val response = innerTube.getTranscript(currentMusicClient(), videoId).body<GetTranscriptResponse>()
            response.actions
                ?.firstOrNull()
                ?.updateEngagementPanelAction
                ?.content
                ?.transcriptRenderer
                ?.body
                ?.transcriptBodyRenderer
                ?.cueGroups
                ?.joinToString(separator = "\n") { group ->
                    val time = group.transcriptCueGroupRenderer.cues[0].transcriptCueRenderer.startOffsetMs
                    val text = group.transcriptCueGroupRenderer.cues[0].transcriptCueRenderer.cue.simpleText.trim('♪', ' ')
                    "[%02d:%02d.%03d]$text".format(time / 60000, (time / 1000) % 60, time % 1000)
                }!!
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

    @JvmInline
    value class SearchFilter(val value: String) {
        companion object {
            val FILTER_SONG = SearchFilter("EgWKAQIIAWoKEAkQBRAKEAMQBA%3D%3D")
            val FILTER_VIDEO = SearchFilter("EgWKAQIQAWoKEAkQChAFEAMQBA%3D%3D")
            val FILTER_ALBUM = SearchFilter("EgWKAQIYAWoKEAkQChAFEAMQBA%3D%3D")
            val FILTER_ARTIST = SearchFilter("EgWKAQIgAWoKEAkQChAFEAMQBA%3D%3D")
            val FILTER_FEATURED_PLAYLIST = SearchFilter("EgeKAQQoADgBagwQDhAKEAMQBRAJEAQ%3D")
            val FILTER_COMMUNITY_PLAYLIST = SearchFilter("EgeKAQQoAEABagoQAxAEEAoQCRAF")
        }
    }
}
