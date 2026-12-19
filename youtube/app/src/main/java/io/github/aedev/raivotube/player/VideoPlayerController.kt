package io.github.aedev.raivotube.player

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.source.SingleSampleMediaSource
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.aedev.raivotube.data.local.RaivoTubePreferences
import io.github.aedev.raivotube.data.local.SponsorBlockAction
import io.github.aedev.raivotube.data.local.VideoLibraryRepository
import io.github.aedev.raivotube.data.model.SponsorBlockSegment
import io.github.aedev.raivotube.data.model.Video
import io.github.aedev.raivotube.data.repository.SponsorBlockRepository
import io.github.aedev.raivotube.network.StreamOkHttpClient
import io.github.aedev.raivotube.player.stream.CaptionTrackOption
import io.github.aedev.raivotube.player.stream.ResolvedVideoPlayback
import io.github.aedev.raivotube.player.stream.StoryboardSpec
import io.github.aedev.raivotube.player.stream.VideoQualityOption
import io.github.aedev.raivotube.player.stream.VideoStreamFormat
import io.github.aedev.raivotube.player.stream.VideoStreamResolver
import io.github.aedev.raivotube.service.RaivoTubeService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

data class PlayerUiState(
    val currentVideo: Video? = null,
    val isPlayerOpen: Boolean = false,
    val isMinimized: Boolean = false,
    val isFullscreen: Boolean = false,
    val isLoadingStream: Boolean = false,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val error: String? = null,
    val selectedQuality: VideoQualityOption = VideoQualityOption.AUTO,
    val activeResolutionLabel: String = "",
    val availableQualities: List<VideoQualityOption> = listOf(VideoQualityOption.AUTO),
    val captions: List<CaptionTrackOption> = emptyList(),
    val selectedCaption: CaptionTrackOption? = null,
    val storyboardSpec: StoryboardSpec? = null,
    val playbackSpeed: Float = 1.0f,
    val sponsorSegments: List<SponsorBlockSegment> = emptyList(),
    val sponsorBanner: String? = null,
    val queue: List<Video> = emptyList(),
    val isLocalFile: Boolean = false,
)

@OptIn(UnstableApi::class)
@Singleton
class VideoPlayerController @Inject constructor(
    @ApplicationContext private val context: Context,
    @StreamOkHttpClient private val streamOkHttpClient: OkHttpClient,
    private val streamResolver: VideoStreamResolver,
    private val sponsorBlockRepository: SponsorBlockRepository,
    private val libraryRepository: VideoLibraryRepository,
    private val preferences: RaivoTubePreferences,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _uiState = MutableStateFlow(PlayerUiState())
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    private val _positionMs = MutableStateFlow(0L)
    val positionMs: StateFlow<Long> = _positionMs.asStateFlow()

    private val _durationMs = MutableStateFlow(0L)
    val durationMs: StateFlow<Long> = _durationMs.asStateFlow()

    private val _bufferedPositionMs = MutableStateFlow(0L)
    val bufferedPositionMs: StateFlow<Long> = _bufferedPositionMs.asStateFlow()

    private var resolvedPlayback: ResolvedVideoPlayback? = null
    private var loadJob: Job? = null
    private var sponsorJob: Job? = null
    private var sponsorBannerJob: Job? = null
    private var skippedSegmentUuids = mutableSetOf<String>()
    private var lastSavedPositionSec = -1L

    private var activeVideoHeight: Int = 0
    private var hasReachedReadyOnce = false
    private var recentRebufferTimestamps = mutableListOf<Long>()
    private var serviceConnected = false
    private var controllerFuture: ListenableFuture<MediaController>? = null

    private val bandwidthMeter: DefaultBandwidthMeter = DefaultBandwidthMeter.Builder(context).build()
    val player: ExoPlayer = buildExoPlayer()

    init {
        scope.launch {
            val savedSpeed = preferences.playbackSpeed.first()
            val savedQuality = preferences.preferredQuality.first()
            _uiState.update {
                it.copy(
                    playbackSpeed = savedSpeed,
                    selectedQuality = savedQuality,
                )
            }
            player.setPlaybackSpeed(savedSpeed)
        }
        startTickerLoop()
    }

    private fun buildExoPlayer(): ExoPlayer {
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(25_000, 90_000, 1_500, 2_500)
            .build()
        val audioAttributes = AudioAttributes.Builder()
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .setUsage(C.USAGE_MEDIA)
            .build()
        return ExoPlayer.Builder(context)
            .setLoadControl(loadControl)
            .setBandwidthMeter(bandwidthMeter)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
            .also { exo ->
                exo.addListener(
                    object : Player.Listener {
                        override fun onIsPlayingChanged(isPlaying: Boolean) {
                            _uiState.update { it.copy(isPlaying = isPlaying) }
                            if (isPlaying) ensureForegroundService()
                        }

                        override fun onPlaybackStateChanged(playbackState: Int) {
                            _uiState.update {
                                it.copy(
                                    isBuffering = playbackState == Player.STATE_BUFFERING,
                                )
                            }
                            if (playbackState == Player.STATE_READY) {
                                hasReachedReadyOnce = true
                                _durationMs.value = exo.duration.coerceAtLeast(0L)
                            } else if (playbackState == Player.STATE_BUFFERING && hasReachedReadyOnce) {
                                checkAutoQualityStepDown()
                            } else if (playbackState == Player.STATE_ENDED) {
                                handleVideoEnded()
                            }
                        }

                        override fun onPlayerError(error: PlaybackException) {
                            Log.e("VideoPlayerController", "ExoPlayer error", error)
                            val video = _uiState.value.currentVideo
                            val hasResolved = resolvedPlayback != null
                            if (video != null && hasResolved && !_uiState.value.isLocalFile) {
                                // Fallback once to lower quality or refresh stream
                                retryAfterStreamError(video, error.localizedMessage ?: "Playback error")
                            } else {
                                _uiState.update {
                                    it.copy(
                                        isLoadingStream = false,
                                        isBuffering = false,
                                        error = error.localizedMessage ?: "Playback failed",
                                    )
                                }
                            }
                        }
                    }
                )
            }
    }

    fun playVideo(
        video: Video,
        startPositionMs: Long? = null,
        queue: List<Video> = emptyList(),
        openFullPlayer: Boolean = true,
    ) {
        if (video.id.isBlank()) return
        loadJob?.cancel()
        sponsorJob?.cancel()
        skippedSegmentUuids.clear()
        recentRebufferTimestamps.clear()
        hasReachedReadyOnce = false
        activeVideoHeight = 0
        lastSavedPositionSec = -1L

        val sameVideo = _uiState.value.currentVideo?.id == video.id && resolvedPlayback != null
        if (sameVideo && !openFullPlayer) {
            _uiState.update { it.copy(isPlayerOpen = true, isMinimized = false) }
            return
        }

        _positionMs.value = 0L
        _durationMs.value = (video.duration.coerceAtLeast(0) * 1000L)
        _bufferedPositionMs.value = 0L

        _uiState.update {
            it.copy(
                currentVideo = video,
                isPlayerOpen = true,
                isMinimized = !openFullPlayer,
                isLoadingStream = true,
                error = null,
                sponsorSegments = emptyList(),
                sponsorBanner = null,
                queue = queue.ifEmpty { it.queue.filter { q -> q.id != video.id } },
                isLocalFile = false,
            )
        }

        loadJob = scope.launch {
            val preferredQuality = preferences.preferredQuality.first()
            val captionsDefault = preferences.captionsEnabledByDefault.first()
            val savedPos = startPositionMs ?: libraryRepository.getSavedPositionMs(video.id)

            // Offline download takes priority when available
            val offlinePath = libraryRepository.getDownloadedFilePath(video.id)
            if (offlinePath != null) {
                resolvedPlayback = null
                val uri = Uri.fromFile(File(offlinePath))
                val mediaItem = buildMediaItem(uri, video.title, video.channelName, video.thumbnailUrl)
                player.setMediaItem(mediaItem)
                player.prepare()
                if (savedPos > 3_000L) player.seekTo(savedPos)
                player.playWhenReady = true
                _uiState.update {
                    it.copy(
                        isLoadingStream = false,
                        isLocalFile = true,
                        activeResolutionLabel = "Downloaded",
                        availableQualities = listOf(VideoQualityOption.AUTO),
                        captions = emptyList(),
                        selectedCaption = null,
                    )
                }
                libraryRepository.recordWatchProgress(video, savedPos)
                ensureForegroundService()
                return@launch
            }

            // Launch SponsorBlock lookup in parallel
            sponsorJob = launch {
                if (preferences.sponsorBlockEnabled.first()) {
                    val segments = sponsorBlockRepository.getSegments(video.id)
                    _uiState.update { it.copy(sponsorSegments = segments) }
                }
            }

            val resolvedResult = streamResolver.resolve(video.id)
            resolvedResult.onSuccess { resolved ->
                resolvedPlayback = resolved
                val qualities = buildAvailableQualities(resolved)
                val initialCaption = if (captionsDefault) {
                    resolved.captions.firstOrNull { !it.isAutoGenerated } ?: resolved.captions.firstOrNull()
                } else null

                val updatedVideo = video.copy(
                    title = video.title.ifBlank { resolved.title },
                    channelName = video.channelName.ifBlank { resolved.author },
                    channelId = video.channelId.ifBlank { resolved.channelId },
                    duration = if (video.duration > 0) video.duration else resolved.durationSeconds,
                    isLive = resolved.isLive,
                )

                val resumeMs = if (resolved.isLive) C.TIME_UNSET else savedPos
                prepareMediaSource(
                    video = updatedVideo,
                    resolved = resolved,
                    quality = preferredQuality,
                    caption = initialCaption,
                    seekPositionMs = resumeMs,
                    autoPlay = true,
                )

                _uiState.update {
                    it.copy(
                        currentVideo = updatedVideo,
                        isLoadingStream = false,
                        selectedQuality = preferredQuality,
                        availableQualities = qualities,
                        captions = resolved.captions,
                        selectedCaption = initialCaption,
                        storyboardSpec = resolved.storyboardSpec,
                    )
                }
                libraryRepository.recordWatchProgress(updatedVideo, if (savedPos > 0L) savedPos else 0L)
                ensureForegroundService()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoadingStream = false,
                        isBuffering = false,
                        error = err.message ?: "Unable to load stream",
                    )
                }
            }
        }
    }

    fun playLocalVideo(uri: Uri, title: String) {
        loadJob?.cancel()
        sponsorJob?.cancel()
        resolvedPlayback = null
        val localVideo = Video(
            id = "local_${uri.toString().hashCode()}",
            title = title,
            channelName = "Device Video",
            channelId = "",
            thumbnailUrl = uri.toString(),
            duration = 0,
            viewCount = 0L,
            uploadDate = "",
        )
        val mediaItem = buildMediaItem(uri, title, "Device Video", "")
        player.setMediaItem(mediaItem)
        player.prepare()
        player.playWhenReady = true
        _uiState.update {
            it.copy(
                currentVideo = localVideo,
                isPlayerOpen = true,
                isMinimized = false,
                isLoadingStream = false,
                error = null,
                activeResolutionLabel = "Local File",
                availableQualities = listOf(VideoQualityOption.AUTO),
                captions = emptyList(),
                selectedCaption = null,
                sponsorSegments = emptyList(),
                isLocalFile = true,
            )
        }
    }

    fun selectQuality(quality: VideoQualityOption) {
        val resolved = resolvedPlayback ?: return
        val video = _uiState.value.currentVideo ?: return
        val currentPos = player.currentPosition.coerceAtLeast(0L)
        val wasPlaying = player.playWhenReady
        _uiState.update { it.copy(selectedQuality = quality) }
        prepareMediaSource(
            video = video,
            resolved = resolved,
            quality = quality,
            caption = _uiState.value.selectedCaption,
            seekPositionMs = if (resolved.isLive) C.TIME_UNSET else currentPos,
            autoPlay = wasPlaying,
        )
        scope.launch { preferences.setPreferredQuality(quality) }
    }

    fun selectCaption(caption: CaptionTrackOption?) {
        val resolved = resolvedPlayback ?: return
        val video = _uiState.value.currentVideo ?: return
        val currentPos = player.currentPosition.coerceAtLeast(0L)
        val wasPlaying = player.playWhenReady
        _uiState.update { it.copy(selectedCaption = caption) }
        prepareMediaSource(
            video = video,
            resolved = resolved,
            quality = _uiState.value.selectedQuality,
            caption = caption,
            seekPositionMs = if (resolved.isLive) C.TIME_UNSET else currentPos,
            autoPlay = wasPlaying,
        )
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.25f, 3.0f)
        player.setPlaybackSpeed(clamped)
        _uiState.update { it.copy(playbackSpeed = clamped) }
        scope.launch { preferences.setPlaybackSpeed(clamped) }
    }

    fun setTemporarySpeed(speed: Float) {
        player.setPlaybackSpeed(speed.coerceIn(0.25f, 3.0f))
    }

    fun restoreSavedSpeed() {
        player.setPlaybackSpeed(_uiState.value.playbackSpeed)
    }

    fun togglePlayPause() {
        if (player.isPlaying) {
            player.pause()
        } else {
            if (player.playbackState == Player.STATE_ENDED) {
                player.seekTo(0L)
            }
            player.play()
        }
    }

    fun seekTo(positionMs: Long) {
        val duration = player.duration.takeIf { it > 0L } ?: _durationMs.value
        val clamped = if (duration > 0L) positionMs.coerceIn(0L, duration) else positionMs.coerceAtLeast(0L)
        player.seekTo(clamped)
        _positionMs.value = clamped
    }

    fun seekBy(deltaMs: Long) {
        seekTo(player.currentPosition + deltaMs)
    }

    fun minimizePlayer() {
        _uiState.update { it.copy(isMinimized = true, isFullscreen = false) }
    }

    fun expandPlayer() {
        _uiState.update { it.copy(isPlayerOpen = true, isMinimized = false) }
    }

    fun setFullscreen(fullscreen: Boolean) {
        _uiState.update { it.copy(isFullscreen = fullscreen, isMinimized = if (fullscreen) false else it.isMinimized) }
    }

    fun closePlayer() {
        persistCurrentPosition()
        player.stop()
        player.clearMediaItems()
        resolvedPlayback = null
        _positionMs.value = 0L
        _durationMs.value = 0L
        _uiState.update {
            it.copy(
                currentVideo = null,
                isPlayerOpen = false,
                isMinimized = false,
                isFullscreen = false,
                isPlaying = false,
                isBuffering = false,
                isLoadingStream = false,
                error = null,
                sponsorSegments = emptyList(),
                sponsorBanner = null,
            )
        }
    }

    fun playNextInQueue() {
        val next = _uiState.value.queue.firstOrNull() ?: return
        val remaining = _uiState.value.queue.drop(1)
        playVideo(next, startPositionMs = 0L, queue = remaining, openFullPlayer = !_uiState.value.isMinimized)
    }

    fun updateQueue(videos: List<Video>) {
        val currentId = _uiState.value.currentVideo?.id
        _uiState.update { state ->
            state.copy(queue = videos.filter { it.id != currentId })
        }
    }

    fun retryCurrentVideo() {
        val video = _uiState.value.currentVideo ?: return
        if (_uiState.value.isLocalFile) return
        val pos = player.currentPosition.coerceAtLeast(0L)
        streamResolver.resolveAsyncFreshTrigger(video, pos)
    }

    private fun VideoStreamResolver.resolveAsyncFreshTrigger(video: Video, pos: Long) {
        resolvedPlayback = null
        playVideo(video, startPositionMs = pos, queue = _uiState.value.queue, openFullPlayer = !_uiState.value.isMinimized)
    }

    fun onActivityBackgrounded(inPipMode: Boolean) {
        if (inPipMode) return
        persistCurrentPosition()
        scope.launch {
            val allowBg = preferences.backgroundPlayEnabled.first()
            if (!allowBg && player.isPlaying) {
                player.pause()
            }
        }
    }

    private fun prepareMediaSource(
        video: Video,
        resolved: ResolvedVideoPlayback,
        quality: VideoQualityOption,
        caption: CaptionTrackOption?,
        seekPositionMs: Long,
        autoPlay: Boolean,
    ) {
        val mediaMetadata = MediaMetadata.Builder()
            .setTitle(video.title)
            .setArtist(video.channelName)
            .setArtworkUri(video.thumbnailUrl.takeIf { it.isNotBlank() }?.toUri())
            .build()

        if (resolved.isLive && !resolved.hlsManifestUrl.isNullOrBlank()) {
            val dsFactory = createHttpDataSourceFactory(resolved.videoStreams.firstOrNull()?.userAgent ?: "Mozilla/5.0")
            val mediaItem = MediaItem.Builder()
                .setUri(resolved.hlsManifestUrl)
                .setMediaMetadata(mediaMetadata)
                .setMimeType(MimeTypes.APPLICATION_M3U8)
                .build()
            val hlsSource = HlsMediaSource.Factory(dsFactory).createMediaSource(mediaItem)
            player.setMediaSource(hlsSource)
            player.prepare()
            player.playWhenReady = autoPlay
            _uiState.update { it.copy(activeResolutionLabel = "LIVE") }
            return
        }

        val pickedVideo = if (quality == VideoQualityOption.AUTO) {
            pickAdaptiveAutoVideoStream(resolved)
        } else {
            resolved.pickVideoStream(quality.maxHeight)
        }
        val pickedAudio = resolved.pickBestAudio()

        if (pickedVideo == null) {
            _uiState.update { it.copy(error = "No compatible video stream available") }
            return
        }

        activeVideoHeight = pickedVideo.height
        hasReachedReadyOnce = false

        val videoDsFactory = createChunkedHttpDataSourceFactory(pickedVideo.userAgent)
        val rawDsFactory = createHttpDataSourceFactory(pickedVideo.userAgent)
        val baseMediaItem = MediaItem.Builder()
            .setUri(pickedVideo.url)
            .setMediaMetadata(mediaMetadata)
            .build()
        val videoSource: MediaSource = ProgressiveMediaSource.Factory(videoDsFactory).createMediaSource(baseMediaItem)

        val finalSource: MediaSource = if (pickedVideo.isAdaptiveOnly && pickedAudio != null) {
            val audioDsFactory = createChunkedHttpDataSourceFactory(pickedAudio.userAgent)
            val audioSource = ProgressiveMediaSource.Factory(audioDsFactory)
                .createMediaSource(MediaItem.fromUri(pickedAudio.url))
            if (caption != null) {
                val subSource = buildSubtitleSource(caption, rawDsFactory)
                MergingMediaSource(true, true, videoSource, audioSource, subSource)
            } else {
                MergingMediaSource(true, true, videoSource, audioSource)
            }
        } else if (caption != null) {
            val subSource = buildSubtitleSource(caption, rawDsFactory)
            MergingMediaSource(true, true, videoSource, subSource)
        } else {
            videoSource
        }

        val resTag = buildString {
            append(pickedVideo.qualityLabel.ifBlank { "${pickedVideo.height}p" })
            if (pickedVideo.fps >= 48) append(" ${pickedVideo.fps}fps")
        }
        val resolutionBadge = if (quality == VideoQualityOption.AUTO) "Auto ($resTag)" else resTag

        player.setMediaSource(finalSource)
        player.prepare()
        if (seekPositionMs > 3_000L && seekPositionMs != C.TIME_UNSET) {
            player.seekTo(seekPositionMs)
        }
        player.setPlaybackSpeed(_uiState.value.playbackSpeed)
        player.playWhenReady = autoPlay

        _uiState.update { it.copy(activeResolutionLabel = resolutionBadge, error = null) }
    }

    private fun estimateNetworkBitrateBps(): Long {
        val measured = bandwidthMeter.bitrateEstimate
        if (measured > 0L) return measured
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val network = cm?.activeNetwork
        val caps = network?.let { cm.getNetworkCapabilities(it) }
        val isUnmetered = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) == true
        val linkBps = caps?.linkDownstreamBandwidthKbps?.takeIf { it > 0 }?.times(1000L)
        val capCeiling = if (isUnmetered) 10_000_000L else 3_500_000L
        return if (linkBps != null) minOf(linkBps, capCeiling) else capCeiling
    }

    private fun pickAdaptiveAutoVideoStream(resolved: ResolvedVideoPlayback, capHeight: Int? = null): VideoStreamFormat? {
        val streams = resolved.videoStreams
            .let { list -> if (capHeight != null) list.filter { it.height <= capHeight } else list }
        if (streams.isEmpty()) return resolved.videoStreams.minByOrNull { it.height }

        val estBps = estimateNetworkBitrateBps()
        val budgetBps = (estBps * 0.78).toLong()
        val fitting = streams.filter { it.bitrate <= budgetBps }
        return fitting.maxByOrNull { it.height }
            ?: streams.filter { it.height <= 720 }.maxByOrNull { it.height }
            ?: streams.minByOrNull { it.height }
    }

    private fun checkAutoQualityStepDown() {
        if (_uiState.value.selectedQuality != VideoQualityOption.AUTO) return
        val resolved = resolvedPlayback ?: return
        val video = _uiState.value.currentVideo ?: return
        if (resolved.isLive || activeVideoHeight <= 360) return

        val now = System.currentTimeMillis()
        recentRebufferTimestamps.removeAll { now - it > 15_000L }
        recentRebufferTimestamps.add(now)

        if (recentRebufferTimestamps.size >= 1) {
            recentRebufferTimestamps.clear()
            val lowerCap = when {
                activeVideoHeight > 1080 -> 1080
                activeVideoHeight > 720 -> 720
                activeVideoHeight > 480 -> 480
                else -> 360
            }
            val pos = player.currentPosition.coerceAtLeast(0L)
            val wasPlaying = player.playWhenReady
            val stepped = pickAdaptiveAutoVideoStream(resolved, capHeight = lowerCap) ?: return
            if (stepped.height >= activeVideoHeight) return

            val pickedAudio = resolved.pickBestAudio()
            val videoDsFactory = createChunkedHttpDataSourceFactory(stepped.userAgent)
            val vSource = ProgressiveMediaSource.Factory(videoDsFactory).createMediaSource(MediaItem.fromUri(stepped.url))
            val finalSource = if (stepped.isAdaptiveOnly && pickedAudio != null) {
                val audioDsFactory = createChunkedHttpDataSourceFactory(pickedAudio.userAgent)
                val aSource = ProgressiveMediaSource.Factory(audioDsFactory).createMediaSource(MediaItem.fromUri(pickedAudio.url))
                MergingMediaSource(true, true, vSource, aSource)
            } else {
                vSource
            }
            activeVideoHeight = stepped.height
            hasReachedReadyOnce = false
            player.setMediaSource(finalSource)
            player.prepare()
            if (pos > 1_000L) player.seekTo(pos)
            player.playWhenReady = wasPlaying
            val resTag = stepped.qualityLabel.ifBlank { "${stepped.height}p" }
            _uiState.update { it.copy(activeResolutionLabel = "Auto ($resTag)") }
            Log.d("VideoPlayerController", "Auto quality stepped down to ${stepped.height}p for ${video.id}")
        }
    }

    private fun buildSubtitleSource(
        caption: CaptionTrackOption,
        dsFactory: DefaultDataSource.Factory,
    ): MediaSource {
        val subUri = if (caption.url.contains("fmt=")) caption.url else "${caption.url}&fmt=vtt"
        val config = MediaItem.SubtitleConfiguration.Builder(subUri.toUri())
            .setMimeType(MimeTypes.TEXT_VTT)
            .setLanguage(caption.languageCode)
            .setLabel(caption.label)
            .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
            .build()
        return SingleSampleMediaSource.Factory(dsFactory).createMediaSource(config, C.TIME_UNSET)
    }

    private fun buildMediaItem(
        uri: Uri,
        title: String,
        channel: String,
        thumbnailUrl: String,
    ): MediaItem = MediaItem.Builder()
        .setUri(uri)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setArtist(channel)
                .setArtworkUri(thumbnailUrl.takeIf { it.isNotBlank() }?.toUri())
                .build()
        )
        .build()

    private fun createHttpDataSourceFactory(userAgent: String): DefaultDataSource.Factory {
        val okHttpFactory = OkHttpDataSource.Factory(streamOkHttpClient)
            .setUserAgent(userAgent)
        return DefaultDataSource.Factory(context, okHttpFactory)
    }

    private fun createChunkedHttpDataSourceFactory(userAgent: String): androidx.media3.datasource.DataSource.Factory =
        VideoChunkStitchingDataSource.wrap(createHttpDataSourceFactory(userAgent))

    private fun buildAvailableQualities(resolved: ResolvedVideoPlayback): List<VideoQualityOption> {
        val maxAvailable = resolved.videoStreams.maxOfOrNull { it.height } ?: 720
        val opts = mutableListOf(VideoQualityOption.AUTO)
        if (maxAvailable >= 2160) opts += VideoQualityOption.UHD_4K
        if (maxAvailable >= 1440) opts += VideoQualityOption.QHD_2K
        if (maxAvailable >= 1080) opts += VideoQualityOption.FHD_1080
        if (maxAvailable >= 720) opts += VideoQualityOption.HD_720
        if (maxAvailable >= 480) opts += VideoQualityOption.SD_480
        if (maxAvailable >= 360) opts += VideoQualityOption.SD_360
        return opts
    }

    private var retryAttempts = 0
    private fun retryAfterStreamError(video: Video, message: String) {
        if (retryAttempts >= 1) {
            retryAttempts = 0
            _uiState.update {
                it.copy(isLoadingStream = false, isBuffering = false, error = message)
            }
            return
        }
        retryAttempts++
        val pos = player.currentPosition.coerceAtLeast(0L)
        scope.launch {
            streamResolver.resolve(video.id, forceRefresh = true)
                .onSuccess { fresh ->
                    retryAttempts = 0
                    resolvedPlayback = fresh
                    prepareMediaSource(
                        video = video,
                        resolved = fresh,
                        quality = VideoQualityOption.HD_720,
                        caption = _uiState.value.selectedCaption,
                        seekPositionMs = pos,
                        autoPlay = true,
                    )
                    _uiState.update { it.copy(selectedQuality = VideoQualityOption.HD_720) }
                }
                .onFailure {
                    retryAttempts = 0
                    _uiState.update {
                        it.copy(isLoadingStream = false, isBuffering = false, error = message)
                    }
                }
        }
    }

    private fun handleVideoEnded() {
        persistCurrentPosition(forceZero = true)
        scope.launch {
            if (preferences.autoplayNext.first() && _uiState.value.queue.isNotEmpty()) {
                playNextInQueue()
            }
        }
    }

    private fun startTickerLoop() {
        scope.launch {
            var actionsCache: Map<String, SponsorBlockAction> = emptyMap()
            launch {
                preferences.sponsorBlockActionsMap.collect { actionsCache = it }
            }
            while (isActive) {
                val pos = player.currentPosition.coerceAtLeast(0L)
                val dur = player.duration.takeIf { it > 0L } ?: _durationMs.value
                _positionMs.value = pos
                _durationMs.value = dur
                _bufferedPositionMs.value = player.bufferedPosition.coerceAtLeast(0L)

                if (player.isPlaying) {
                    evaluateSponsorBlock(pos, actionsCache)
                    val sec = pos / 1000L
                    if (sec > 0L && sec % 5L == 0L && sec != lastSavedPositionSec) {
                        lastSavedPositionSec = sec
                        persistCurrentPosition()
                    }
                }
                delay(250L)
            }
        }
    }

    private fun evaluateSponsorBlock(
        positionMs: Long,
        actions: Map<String, SponsorBlockAction>,
    ) {
        val segments = _uiState.value.sponsorSegments
        if (segments.isEmpty()) return
        val posSec = positionMs / 1000.0
        var shouldMute = false
        for (segment in segments) {
            if (segment.isPoint) continue
            val action = actions[segment.category] ?: SponsorBlockAction.SKIP
            if (action == SponsorBlockAction.DISABLED || action == SponsorBlockAction.IGNORE) continue
            if (posSec >= segment.startTime && posSec < segment.endTime - 0.35) {
                when (action) {
                    SponsorBlockAction.SKIP -> {
                        if (skippedSegmentUuids.add(segment.uuid)) {
                            val targetMs = (segment.endTime * 1000.0).toLong()
                            player.seekTo(targetMs)
                            showSponsorBanner("Skipped ${formatSponsorCategory(segment.category)}")
                        }
                        return
                    }
                    SponsorBlockAction.MUTE -> {
                        shouldMute = true
                    }
                    SponsorBlockAction.SKIP_BUTTON -> {
                        showSponsorBanner("${formatSponsorCategory(segment.category)} segment")
                    }
                    else -> Unit
                }
            }
        }
        val desiredVol = if (shouldMute) 0f else 1f
        if (player.volume != desiredVol) {
            player.volume = desiredVol
        }
    }

    private fun showSponsorBanner(message: String) {
        sponsorBannerJob?.cancel()
        _uiState.update { it.copy(sponsorBanner = message) }
        sponsorBannerJob = scope.launch {
            delay(3_000L)
            _uiState.update { it.copy(sponsorBanner = null) }
        }
    }

    private fun formatSponsorCategory(category: String): String =
        when (category) {
            "sponsor" -> "Sponsor"
            "selfpromo" -> "Self-Promotion"
            "interaction" -> "Interaction Reminder"
            "intro" -> "Intro"
            "outro" -> "Outro"
            "music_offtopic" -> "Non-Music"
            "filler" -> "Filler"
            else -> category.replaceFirstChar { it.uppercase() }
        }

    private fun persistCurrentPosition(forceZero: Boolean = false) {
        val video = _uiState.value.currentVideo ?: return
        if (_uiState.value.isLocalFile || video.isLive) return
        val pos = if (forceZero) 0L else player.currentPosition.coerceAtLeast(0L)
        scope.launch(Dispatchers.IO) {
            libraryRepository.recordWatchProgress(video, pos)
        }
    }

    private fun ensureForegroundService() {
        if (serviceConnected) return
        serviceConnected = true
        runCatching {
            val token = SessionToken(context, ComponentName(context, RaivoTubeService::class.java))
            controllerFuture = MediaController.Builder(context, token).buildAsync()
        }.onFailure {
            serviceConnected = false
        }
    }

    fun release() {
        persistCurrentPosition()
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        player.release()
    }
}
