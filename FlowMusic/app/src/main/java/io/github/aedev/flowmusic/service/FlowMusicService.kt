package io.github.aedev.flowmusic.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.media.audiofx.LoudnessEnhancer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import dagger.hilt.android.AndroidEntryPoint
import io.github.aedev.flowmusic.MainActivity
import io.github.aedev.flowmusic.R
import io.github.aedev.flowmusic.data.local.FlowMusicPreferences
import io.github.aedev.flowmusic.data.local.MusicLibraryRepository
import io.github.aedev.flowmusic.innertube.models.YouTubeClient
import io.github.aedev.flowmusic.network.StreamOkHttpClient
import io.github.aedev.flowmusic.player.stream.AudioStreamResolver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import java.io.File
import java.io.IOException
import javax.inject.Inject
import kotlin.math.roundToInt

@OptIn(UnstableApi::class)
@AndroidEntryPoint
class FlowMusicService : MediaLibraryService() {

    companion object {
        private const val TAG = "FlowMusicService"
        const val MUSIC_SCHEME = "music"
        const val NOTIFICATION_ID = 1001
        const val NOTIFICATION_CHANNEL_ID = "flow_music_playback"
        private const val CACHE_MAX_BYTES = 256L * 1024L * 1024L
        private const val CHUNK_LENGTH = 512L * 1024L
        private val URL_RANGE_PARAM_REGEX = Regex("""([?&])range=\d+-\d*(&?)""")
        const val ACTION_CLEAR_CACHE = "io.github.aedev.flowmusic.CLEAR_CACHE"
    }

    @Inject
    @StreamOkHttpClient
    lateinit var okHttpClient: OkHttpClient

    @Inject
    lateinit var preferences: FlowMusicPreferences

    @Inject
    lateinit var libraryRepository: MusicLibraryRepository

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var player: ExoPlayer
    private var mediaSession: MediaLibrarySession? = null
    private var musicCache: SimpleCache? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var loudnessEnabled: Boolean = true
    private var lastErrorRetryVideoId: String? = null
    private var errorRetryCount: Int = 0

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()
        initCache()
        initPlayer()
        initMediaSession()
        observePreferences()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java) ?: return
            if (manager.getNotificationChannel(NOTIFICATION_CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    NOTIFICATION_CHANNEL_ID,
                    getString(R.string.notification_channel_name),
                    NotificationManager.IMPORTANCE_LOW,
                ).apply { setShowBadge(false) }
                manager.createNotificationChannel(channel)
            }
        }
    }

    private fun initCache() {
        val cacheDir = File(cacheDir, "music_stream_cache")
        val evictor = LeastRecentlyUsedCacheEvictor(CACHE_MAX_BYTES)
        val dbProvider = StandaloneDatabaseProvider(this)
        musicCache = SimpleCache(cacheDir, evictor, dbProvider)
    }

    private fun createDataSourceFactory(): DataSource.Factory {
        val httpFactory = OkHttpDataSource.Factory(okHttpClient)
            .setUserAgent(YouTubeClient.VISIONOS.userAgent)
        val baseFactory = DefaultDataSource.Factory(this, httpFactory)

        val resolvingFactory = ResolvingDataSource.Factory(baseFactory) { dataSpec ->
            val uri = dataSpec.uri
            if (uri.scheme != MUSIC_SCHEME) {
                return@Factory dataSpec
            }

            val videoId = uri.host?.takeIf { it.isNotBlank() }
                ?: uri.pathSegments.firstOrNull()
                ?: throw IOException("Missing videoId in music URI: $uri")

            runBlocking(Dispatchers.IO) {
                val downloadedPath = libraryRepository.getDownloadedPath(videoId)
                if (downloadedPath != null) {
                    val file = File(downloadedPath)
                    if (file.exists()) {
                        return@runBlocking dataSpec.buildUpon()
                            .setUri(Uri.fromFile(file))
                            .build()
                    }
                }

                val quality = preferences.audioQuality.first()
                val resolved = AudioStreamResolver.resolve(videoId, quality).getOrElse { err ->
                    throw IOException("Failed to resolve audio stream for $videoId", err)
                }

                serviceScope.launch {
                    applyLoudnessGain(resolved.loudnessDb)
                }

                val headers = HashMap(dataSpec.httpRequestHeaders)
                headers["User-Agent"] = resolved.userAgent
                val requestLength = if (dataSpec.length > 0L) dataSpec.length else CHUNK_LENGTH
                val cleanUrl = removeRangeParameter(resolved.url)

                dataSpec.buildUpon()
                    .setUri(Uri.parse(cleanUrl))
                    .setHttpRequestHeaders(headers)
                    .setLength(requestLength)
                    .build()
            }
        }

        return ChunkStitchingDataSource.Factory(resolvingFactory)
    }

    private fun removeRangeParameter(url: String): String {
        val withoutRange = URL_RANGE_PARAM_REGEX.replace(url) { match ->
            val prefix = match.groupValues[1]
            val hasTrailingParam = match.groupValues[2].isNotEmpty()
            when {
                prefix == "?" && hasTrailingParam -> "?"
                prefix == "?" -> ""
                hasTrailingParam -> "&"
                else -> ""
            }
        }
        return withoutRange.trimEnd('?', '&')
    }

    private fun initPlayer() {
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(20_000, 90_000, 1_500, 2_500)
            .build()

        player = ExoPlayer.Builder(this)
            .setLoadControl(loadControl)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setMediaSourceFactory(DefaultMediaSourceFactory(createDataSourceFactory()))
            .build()

        player.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                setupLoudnessEnhancer(audioSessionId)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    errorRetryCount = 0
                }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val videoId = mediaItem?.mediaId ?: return
                lastErrorRetryVideoId = videoId
                errorRetryCount = 0
                val cachedStream = AudioStreamResolver.cached(videoId)
                applyLoudnessGain(cachedStream?.loudnessDb)
            }

            override fun onPlayerError(error: PlaybackException) {
                Log.e(TAG, "Playback error: ${error.errorCodeName} - ${error.message}", error)
                val currentId = player.currentMediaItem?.mediaId ?: return
                val failedClient = AudioStreamResolver.cached(currentId)?.clientName
                AudioStreamResolver.invalidate(currentId, failedClientName = failedClient)
                runCatching { musicCache?.removeResource(currentId) }

                if (lastErrorRetryVideoId != currentId) {
                    lastErrorRetryVideoId = currentId
                    errorRetryCount = 0
                }
                if (errorRetryCount < 2) {
                    errorRetryCount++
                    val resumePos = player.currentPosition.coerceAtLeast(0L)
                    Log.d(TAG, "Auto-retrying $currentId (attempt $errorRetryCount) after skipping $failedClient")
                    serviceScope.launch {
                        player.seekTo(resumePos)
                        player.prepare()
                        player.playWhenReady = true
                    }
                }
            }
        })
    }

    private fun setupLoudnessEnhancer(audioSessionId: Int) {
        if (audioSessionId == C.AUDIO_SESSION_ID_UNSET) return
        runCatching {
            loudnessEnhancer?.release()
            loudnessEnhancer = LoudnessEnhancer(audioSessionId).apply {
                enabled = loudnessEnabled
            }
        }
    }

    private fun applyLoudnessGain(loudnessDb: Double?) {
        val enhancer = loudnessEnhancer ?: return
        runCatching {
            if (!loudnessEnabled || loudnessDb == null) {
                enhancer.setTargetGain(0)
                enhancer.enabled = false
                return
            }
            // Target ~ -14 LUFS; YouTube's loudnessDb is relative to -14 dBFS
            val gainMb = ((-loudnessDb) * 100.0).roundToInt().coerceIn(-600, 900)
            enhancer.setTargetGain(gainMb)
            enhancer.enabled = true
        }
    }

    private fun observePreferences() {
        serviceScope.launch {
            preferences.loudnessNormalization.collect { enabled ->
                loudnessEnabled = enabled
                val currentId = player.currentMediaItem?.mediaId
                applyLoudnessGain(currentId?.let { AudioStreamResolver.cached(it)?.loudnessDb })
            }
        }
    }

    private fun initMediaSession() {
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val sessionActivity = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notificationProvider = DefaultMediaNotificationProvider.Builder(this)
            .setNotificationId(NOTIFICATION_ID)
            .setChannelId(NOTIFICATION_CHANNEL_ID)
            .setChannelName(R.string.notification_channel_name)
            .build()
        notificationProvider.setSmallIcon(R.drawable.ic_music_note)
        setMediaNotificationProvider(notificationProvider)

        mediaSession = MediaLibrarySession.Builder(this, player, LibrarySessionCallback())
            .setSessionActivity(sessionActivity)
            .build()
    }

    private inner class LibrarySessionCallback : MediaLibrarySession.Callback {
        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            if (customCommand.customAction == ACTION_CLEAR_CACHE) {
                serviceScope.launch(Dispatchers.IO) {
                    AudioStreamResolver.clearCache()
                    runCatching {
                        musicCache?.keys?.toList()?.forEach { key ->
                            musicCache?.removeResource(key)
                        }
                    }
                }
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }
            return super.onCustomCommand(session, controller, customCommand, args)
        }

        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<MediaItem>> {
            val root = MediaItem.Builder()
                .setMediaId("flowmusic_root")
                .build()
            return Futures.immediateFuture(LibraryResult.ofItem(root, params))
        }

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> =
            Futures.immediateFuture(LibraryResult.ofItemList(ImmutableList.of(), params))
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? = mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (!player.playWhenReady) {
            stopSelf()
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        serviceScope.cancel()
        runCatching { loudnessEnhancer?.release() }
        mediaSession?.run {
            player.release()
            release()
            mediaSession = null
        }
        runCatching { musicCache?.release() }
        musicCache = null
        super.onDestroy()
    }
}
