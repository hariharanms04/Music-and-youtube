package io.github.aedev.raivotube.innertube

import android.net.ConnectivityManager
import android.util.Log
import io.github.aedev.raivotube.RaivoTubeApplication
import io.github.aedev.raivotube.innertube.models.Context
import io.github.aedev.raivotube.innertube.models.YouTubeClient
import io.github.aedev.raivotube.innertube.models.YouTubeLocale
import io.github.aedev.raivotube.innertube.models.body.BrowseBody
import io.github.aedev.raivotube.innertube.models.body.NextBody
import io.github.aedev.raivotube.innertube.models.body.PlayerBody
import io.github.aedev.raivotube.innertube.models.body.ReelBody
import io.github.aedev.raivotube.innertube.models.body.ReelItemWatchBody
import io.github.aedev.raivotube.innertube.models.body.ResolveUrlBody
import io.github.aedev.raivotube.innertube.models.body.SearchBody
import io.github.aedev.raivotube.innertube.models.body.VisitorIdBody
import io.github.aedev.raivotube.innertube.models.normalizeYouTubeHostLanguage
import io.github.aedev.raivotube.innertube.utils.parseCookieString
import io.github.aedev.raivotube.innertube.utils.sha1
import io.github.aedev.raivotube.network.SharedConnectionPool
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.ClientRequestException
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.compression.ContentEncoding
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.headers
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.userAgent
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import okhttp3.Dispatcher
import okhttp3.Protocol
import java.net.Proxy
import java.util.Locale
import java.util.concurrent.TimeUnit

private const val TAG = "InnerTube"
private const val WATCH_OWNER_FIELDS = "contents.twoColumnWatchNextResults.results.results.contents.videoSecondaryInfoRenderer.owner"

class InnerTube {
    private var httpClient = createClient()

    var locale = sanitizeLocale(
        YouTubeLocale(
            gl = Locale.getDefault().country,
            hl = Locale.getDefault().toLanguageTag(),
        ),
    )
        set(value) {
            field = sanitizeLocale(value)
        }

    var visitorData: String? = null
        set(value) {
            if (field == value) return
            field = value
            onVisitorDataChanged?.invoke(value)
        }

    var onVisitorDataChanged: ((String?) -> Unit)? = null
    var dataSyncId: String? = null
    var cookie: String? = null
        set(value) {
            field = value
            cookieMap = if (value == null) emptyMap() else parseCookieString(value)
        }
    private var cookieMap = emptyMap<String, String>()

    var proxy: Proxy? = null
    var proxyAuth: String? = null

    internal var webClients = WebClients(fetchServiceWorker = ::getServiceWorker)

    private fun sanitizeLocale(value: YouTubeLocale): YouTubeLocale =
        YouTubeLocale(
            gl = sanitizeCountryCode(value.gl),
            hl = normalizeYouTubeHostLanguage(value.hl),
        )

    private fun sanitizeCountryCode(value: String): String {
        val normalized = value.trim().uppercase(Locale.US)
        return if (normalized.matches(Regex("[A-Z]{2}"))) normalized
        else Locale.getDefault().country.trim().uppercase(Locale.US).takeIf { it.matches(Regex("[A-Z]{2}")) } ?: "US"
    }

    @OptIn(ExperimentalSerializationApi::class)
    private fun createClient() =
        HttpClient(OkHttp) {
            expectSuccess = true
            install(ContentNegotiation) {
                json(
                    Json {
                        ignoreUnknownKeys = true
                        explicitNulls = false
                        encodeDefaults = true
                    },
                )
            }
            install(ContentEncoding) {
                gzip(0.9F)
                deflate(0.8F)
            }
            engine {
                config {
                    connectionPool(SharedConnectionPool.pool)
                    connectTimeout(15, TimeUnit.SECONDS)
                    readTimeout(30, TimeUnit.SECONDS)
                    writeTimeout(30, TimeUnit.SECONDS)
                    callTimeout(45, TimeUnit.SECONDS)
                    protocols(listOf(Protocol.HTTP_2, Protocol.HTTP_1_1))
                    retryOnConnectionFailure(true)
                    dispatcher(
                        Dispatcher().apply {
                            maxRequests = 48
                            maxRequestsPerHost = 8
                        },
                    )
                }
            }
            install(HttpTimeout) {
                requestTimeoutMillis = 45000
                connectTimeoutMillis = 15000
                socketTimeoutMillis = 30000
            }
            defaultRequest {
                url(YouTubeClient.API_URL_YOUTUBE)
                header("Accept", "application/json")
                header(HttpHeaders.AcceptLanguage, acceptLanguage(locale.hl))
                header("Cache-Control", "no-cache")
            }
        }

    private val retry = InnerTubeRetry(hasActiveNetwork = ::hasActiveNetwork)

    private suspend fun <T : Any> withRetry(block: suspend () -> T): T = retry.run(block)

    private fun hasActiveNetwork(): Boolean =
        runCatching {
            RaivoTubeApplication.appContext.getSystemService(ConnectivityManager::class.java)?.activeNetwork != null
        }.getOrDefault(true)

    private fun HttpRequestBuilder.webYouTubeHeaders(
        client: YouTubeClient,
        visitor: String? = visitorData,
    ) {
        headers {
            append("X-Goog-Api-Format-Version", "1")
            append("X-YouTube-Client-Name", client.clientId)
            append("X-YouTube-Client-Version", client.clientVersion)
            append("X-Origin", YouTubeClient.ORIGIN_YOUTUBE)
            append("Referer", YouTubeClient.REFERER_YOUTUBE)
            visitor?.let { append("X-Goog-Visitor-Id", it) }
        }
        contentType(ContentType.Application.Json)
        userAgent(client.userAgent)
        parameter("prettyPrint", false)
    }

    private fun HttpRequestBuilder.ytClient(
        client: YouTubeClient,
        setLogin: Boolean = false,
        apiUrl: String? = null,
    ) {
        val origin = YouTubeClient.ORIGIN_YOUTUBE
        val referer = YouTubeClient.REFERER_YOUTUBE
        contentType(ContentType.Application.Json)
        headers {
            append("X-Goog-Api-Format-Version", "1")
            append("X-YouTube-Client-Name", client.clientId)
            append("X-YouTube-Client-Version", client.clientVersion)
            append("X-Origin", origin)
            append("Referer", referer)
            visitorData?.let { append("X-Goog-Visitor-Id", it) }
            if (setLogin && client.loginSupported) {
                cookie?.let { cookie ->
                    append("cookie", cookie)
                    if ("SAPISID" !in cookieMap) return@let
                    val currentTime = System.currentTimeMillis() / 1000
                    val sapisidHash = sha1("$currentTime ${cookieMap["SAPISID"]} $origin")
                    append("Authorization", "SAPISIDHASH ${currentTime}_$sapisidHash")
                }
            }
        }
        userAgent(client.userAgent)
        parameter("prettyPrint", false)
    }

    private suspend fun <T> withVisitorDataFallback(
        includeVisitorData: Boolean = true,
        block: suspend (String?) -> T,
    ): T {
        val requestVisitorData = visitorData?.takeIf { includeVisitorData && it.isNotBlank() } ?: return block(null)
        return try {
            block(requestVisitorData)
        } catch (error: ClientRequestException) {
            if (error.response.status != HttpStatusCode.BadRequest) throw error
            val response = block(null)
            if (visitorData == requestVisitorData) visitorData = null
            Log.w(TAG, "InnerTube rejected visitor data; succeeded without it")
            response
        }
    }

    private suspend inline fun <reified T> mainSitePost(
        client: YouTubeClient,
        path: String,
        crossinline body: (String?) -> T,
    ) = withRetry {
        withVisitorDataFallback { requestVisitorData ->
            httpClient.post("https://www.youtube.com/youtubei/v1/$path") {
                webYouTubeHeaders(client, visitor = requestVisitorData)
                setBody(body(requestVisitorData))
            }
        }
    }

    suspend fun webSearch(
        client: YouTubeClient,
        query: String? = null,
        params: String? = null,
        continuation: String? = null,
        anonymous: Boolean = false,
        includeVisitorData: Boolean = !anonymous,
    ) = withRetry {
        withVisitorDataFallback(includeVisitorData) { requestVisitorData ->
            httpClient.post("https://www.youtube.com/youtubei/v1/search") {
                headers {
                    append("X-YouTube-Client-Name", client.clientId)
                    append("X-YouTube-Client-Version", client.clientVersion)
                    if (anonymous) {
                        append(HttpHeaders.Origin, YouTubeClient.ORIGIN_YOUTUBE)
                        append("Referer", YouTubeClient.ORIGIN_YOUTUBE)
                        append(HttpHeaders.Cookie, "SOCS=CAE=")
                    } else {
                        append("X-Origin", YouTubeClient.ORIGIN_YOUTUBE)
                        append("Referer", YouTubeClient.REFERER_YOUTUBE)
                    }
                    requestVisitorData?.let { append("X-Goog-Visitor-Id", it) }
                }
                contentType(ContentType.Application.Json)
                userAgent(client.userAgent)
                parameter("prettyPrint", false)
                setBody(
                    SearchBody(
                        context = client.toContext(locale, requestVisitorData, null),
                        query = query,
                        params = params,
                        continuation = continuation,
                    ),
                )
            }
        }
    }

    suspend fun searchSuggestions(query: String) =
        httpClient.get("https://suggestqueries-clients6.youtube.com/complete/search") {
            parameter("client", "youtube")
            parameter("ds", "yt")
            parameter("hl", locale.hl)
            parameter("gl", locale.gl)
            parameter("q", query)
            userAgent(YouTubeClient.WEB.userAgent)
        }

    suspend fun channelBrowse(
        client: YouTubeClient,
        channelId: String? = null,
        params: String? = null,
        continuation: String? = null,
    ) = mainSitePost(client, "browse") { requestVisitorData ->
        BrowseBody(
            context = client.toContext(locale, requestVisitorData, null),
            browseId = if (continuation == null) channelId else null,
            params = if (continuation == null) params else null,
            continuation = continuation,
        )
    }

    suspend fun channelSearch(
        client: YouTubeClient,
        channelId: String,
        query: String,
        continuation: String? = null,
        searchLocale: YouTubeLocale = locale,
    ) = mainSitePost(client, "browse") { requestVisitorData ->
        BrowseBody(
            context = client.toContext(searchLocale, requestVisitorData, null),
            browseId = if (continuation == null) channelId else null,
            params = if (continuation == null) "EgZzZWFyY2jyBgQKAloA" else null,
            query = if (continuation == null) query else null,
            continuation = continuation,
        )
    }

    suspend fun webBrowseContinuation(
        client: YouTubeClient,
        continuation: String,
    ) = mainSitePost(client, "browse") { requestVisitorData ->
        BrowseBody(
            context = client.toContext(locale, requestVisitorData, null),
            browseId = null,
            params = null,
            continuation = continuation,
        )
    }

    suspend fun resolveUrl(
        client: YouTubeClient,
        url: String,
    ) = mainSitePost(client, "navigation/resolve_url") { requestVisitorData ->
        ResolveUrlBody(context = client.toContext(locale, requestVisitorData, null), url = url)
    }

    suspend fun player(
        client: YouTubeClient,
        videoId: String,
        playlistId: String?,
        signatureTimestamp: Int?,
        poToken: String? = null,
        localeOverride: YouTubeLocale? = null,
        apiUrl: String? = null,
    ) = withRetry {
        httpClient.post(apiUrl?.let { "${it}player" } ?: "player") {
            ytClient(client, setLogin = true, apiUrl = apiUrl)
            setBody(
                PlayerBody(
                    context = client.toContext(localeOverride ?: locale, visitorData, dataSyncId).let {
                        if (client.isEmbedded) {
                            it.copy(thirdParty = Context.ThirdParty(embedUrl = "https://www.youtube.com/watch?v=$videoId"))
                        } else {
                            it
                        }
                    },
                    videoId = videoId,
                    playlistId = playlistId,
                    playbackContext =
                        if (client.useSignatureTimestamp && signatureTimestamp != null) {
                            PlayerBody.PlaybackContext(PlayerBody.PlaybackContext.ContentPlaybackContext(signatureTimestamp))
                        } else {
                            null
                        },
                    serviceIntegrityDimensions = poToken?.let { PlayerBody.ServiceIntegrityDimensions(it) },
                ),
            )
        }
    }

    suspend fun playerWeb(
        videoId: String,
        signatureTimestamp: Int?,
        poToken: String?,
        visitorData: String?,
        locale: YouTubeLocale,
        cpn: String?,
        reloadToken: String? = null,
        client: YouTubeClient = YouTubeClient.WEB,
    ) = withRetry {
        httpClient.post("https://www.youtube.com/youtubei/v1/player") {
            webYouTubeHeaders(client, visitor = visitorData)
            setBody(
                PlayerBody(
                    context = client.toContext(locale, visitorData, null),
                    videoId = videoId,
                    playlistId = null,
                    playbackContext =
                        if (signatureTimestamp != null || reloadToken != null) {
                            PlayerBody.PlaybackContext(
                                contentPlaybackContext = signatureTimestamp?.let {
                                    PlayerBody.PlaybackContext.ContentPlaybackContext(
                                        signatureTimestamp = it,
                                        referer = "https://www.youtube.com/watch?v=$videoId",
                                        vis = 0,
                                        splay = false,
                                        lactMilliseconds = "-1",
                                        html5Preference = "HTML5_PREF_WANTS",
                                    )
                                },
                                reloadPlaybackContext = reloadToken?.let {
                                    PlayerBody.PlaybackContext.ReloadPlaybackContext(
                                        PlayerBody.PlaybackContext.ReloadPlaybackContext.ReloadPlaybackParams(it),
                                    )
                                },
                            )
                        } else {
                            null
                        },
                    serviceIntegrityDimensions = poToken?.let { PlayerBody.ServiceIntegrityDimensions(it) },
                    contentCheckOk = true,
                    racyCheckOk = true,
                    cpn = cpn,
                ),
            )
        }
    }

    suspend fun nextWatch(
        videoId: String? = null,
        continuation: String? = null,
        playlistId: String? = null,
    ) = withRetry {
        val client = webClients.live(YouTubeClient.WEB)
        httpClient.post("https://www.youtube.com/youtubei/v1/next") {
            webYouTubeHeaders(client)
            setBody(
                NextBody(
                    context = client.toContext(locale, visitorData, null),
                    videoId = videoId,
                    playlistId = playlistId,
                    playlistSetVideoId = null,
                    index = null,
                    params = null,
                    continuation = continuation,
                ),
            )
        }
    }

    suspend fun watchOwner(videoId: String) =
        withRetry {
            val client = webClients.live(YouTubeClient.WEB)
            httpClient.post("https://www.youtube.com/youtubei/v1/next") {
                webYouTubeHeaders(client)
                header("X-Goog-FieldMask", WATCH_OWNER_FIELDS)
                setBody(
                    NextBody(
                        context = client.toContext(locale, visitorData, null),
                        videoId = videoId,
                        playlistId = null,
                        playlistSetVideoId = null,
                        index = null,
                        params = null,
                        continuation = null,
                    ),
                )
            }
        }

    suspend fun reel(
        client: YouTubeClient,
        sequenceParams: String,
    ) = mainSitePost(client, "reel/reel_watch_sequence") { requestVisitorData ->
        ReelBody(
            context = client.toContext(locale, requestVisitorData, null),
            sequenceParams = sequenceParams,
        )
    }

    suspend fun reelItemWatch(
        client: YouTubeClient,
        videoId: String,
        playerParams: String? = null,
        disablePlayerResponse: Boolean = true,
    ) = mainSitePost(client, "reel/reel_item_watch") { requestVisitorData ->
        ReelItemWatchBody(
            context = client.toContext(locale, requestVisitorData, null),
            playerRequest = ReelItemWatchBody.PlayerRequest(videoId = videoId, params = playerParams),
            disablePlayerResponse = disablePlayerResponse,
        )
    }

    suspend fun returnYouTubeDislike(videoId: String) =
        httpClient.get("https://returnyoutubedislikeapi.com/Votes?videoId=$videoId") {
            contentType(ContentType.Application.Json)
        }

    suspend fun visitorId(client: YouTubeClient) =
        withRetry {
            httpClient.post("https://www.youtube.com/youtubei/v1/visitor_id") {
                webYouTubeHeaders(client, visitor = null)
                setBody(VisitorIdBody(context = client.toContext(locale, null, null)))
            }
        }

    suspend fun getSwJsData() = httpClient.get("https://music.youtube.com/sw.js_data")

    suspend fun getServiceWorker(
        origin: String,
        userAgent: String,
    ): String =
        httpClient
            .get("$origin/sw.js") {
                header("Origin", origin)
                header("Referer", origin)
                userAgent(userAgent)
            }.bodyAsText()
}
