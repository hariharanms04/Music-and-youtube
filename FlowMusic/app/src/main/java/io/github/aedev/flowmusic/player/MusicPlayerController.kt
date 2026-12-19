package io.github.aedev.flowmusic.player

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.aedev.flowmusic.data.local.FlowMusicPreferences
import io.github.aedev.flowmusic.data.local.MusicLibraryRepository
import io.github.aedev.flowmusic.data.localmedia.LocalMediaIds
import io.github.aedev.flowmusic.data.lyrics.LyricsHelper
import io.github.aedev.flowmusic.data.lyrics.LyricsResult
import io.github.aedev.flowmusic.data.model.MusicTrack
import io.github.aedev.flowmusic.data.music.InnertubeMusicService
import io.github.aedev.flowmusic.service.FlowMusicService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MusicPlayerController
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val preferences: FlowMusicPreferences,
        private val libraryRepository: MusicLibraryRepository,
        private val lyricsHelper: LyricsHelper,
    ) {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        private val json = Json { ignoreUnknownKeys = true }

        private var controller: MediaController? = null
        private var positionPollJob: Job? = null
        private var sleepTimerJob: Job? = null
        private var lyricsJob: Job? = null
        private var radioFetchJob: Job? = null

        private val _queue = MutableStateFlow<List<MusicTrack>>(emptyList())
        val queue: StateFlow<List<MusicTrack>> = _queue.asStateFlow()

        private val _currentIndex = MutableStateFlow(-1)
        val currentIndex: StateFlow<Int> = _currentIndex.asStateFlow()

        private val _currentTrack = MutableStateFlow<MusicTrack?>(null)
        val currentTrack: StateFlow<MusicTrack?> = _currentTrack.asStateFlow()

        private val _isPlaying = MutableStateFlow(false)
        val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

        private val _isBuffering = MutableStateFlow(false)
        val isBuffering: StateFlow<Boolean> = _isBuffering.asStateFlow()

        private val _positionMs = MutableStateFlow(0L)
        val positionMs: StateFlow<Long> = _positionMs.asStateFlow()

        private val _durationMs = MutableStateFlow(0L)
        val durationMs: StateFlow<Long> = _durationMs.asStateFlow()

        private val _shuffleEnabled = MutableStateFlow(false)
        val shuffleEnabled: StateFlow<Boolean> = _shuffleEnabled.asStateFlow()

        private val _repeatMode = MutableStateFlow(Player.REPEAT_MODE_OFF)
        val repeatMode: StateFlow<Int> = _repeatMode.asStateFlow()

        private val _playbackSpeed = MutableStateFlow(1.0f)
        val playbackSpeed: StateFlow<Float> = _playbackSpeed.asStateFlow()

        private val _playingFrom = MutableStateFlow("")
        val playingFrom: StateFlow<String> = _playingFrom.asStateFlow()

        private val _playbackError = MutableStateFlow<String?>(null)
        val playbackError: StateFlow<String?> = _playbackError.asStateFlow()

        private val _lyrics = MutableStateFlow<LyricsResult?>(null)
        val lyrics: StateFlow<LyricsResult?> = _lyrics.asStateFlow()

        private val _isLyricsLoading = MutableStateFlow(false)
        val isLyricsLoading: StateFlow<Boolean> = _isLyricsLoading.asStateFlow()

        private val _sleepTimerRemainingMs = MutableStateFlow<Long?>(null)
        val sleepTimerRemainingMs: StateFlow<Long?> = _sleepTimerRemainingMs.asStateFlow()

        private val _sleepAfterCurrentTrack = MutableStateFlow(false)
        val sleepAfterCurrentTrack: StateFlow<Boolean> = _sleepAfterCurrentTrack.asStateFlow()

        private val _audioSessionId = MutableStateFlow(0)
        val audioSessionId: StateFlow<Int> = _audioSessionId.asStateFlow()

        private var pendingAction: ((MediaController) -> Unit)? = null
        private var lastRecordedPlayId: String? = null

        init {
            connectController()
            restoreSavedQueue()
        }

        private fun connectController() {
            val token = SessionToken(context, ComponentName(context, FlowMusicService::class.java))
            val future = MediaController.Builder(context, token).buildAsync()
            future.addListener(
                {
                    runCatching {
                        val mc = future.get()
                        controller = mc
                        mc.addListener(playerListener)
                        syncFromPlayer(mc)
                        pendingAction?.let { action ->
                            pendingAction = null
                            action(mc)
                        }
                    }
                },
                ContextCompat.getMainExecutor(context),
            )
        }

        private fun restoreSavedQueue() {
            scope.launch {
                val saved = preferences.persistedQueue.first()
                if (saved.tracksJson.isBlank()) return@launch
                val tracks = runCatching { json.decodeFromString<List<MusicTrack>>(saved.tracksJson) }.getOrNull().orEmpty()
                if (tracks.isEmpty()) return@launch
                if (_queue.value.isNotEmpty()) return@launch

                val index = saved.currentIndex.coerceIn(0, tracks.lastIndex)
                _queue.value = tracks
                _currentIndex.value = index
                _currentTrack.value = tracks[index]
                _playingFrom.value = saved.playingFrom
                _positionMs.value = saved.positionMs

                withController { mc ->
                    if (mc.mediaItemCount == 0) {
                        mc.setMediaItems(tracks.map { it.toMediaItem() }, index, saved.positionMs)
                        mc.prepare()
                        mc.playWhenReady = false
                    }
                }
                loadLyricsFor(tracks[index])
            }
        }

        private val playerListener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _isPlaying.value = isPlaying
                if (isPlaying) {
                    _playbackError.value = null
                    startPositionPolling()
                    _currentTrack.value?.let { track ->
                        if (lastRecordedPlayId != track.videoId) {
                            lastRecordedPlayId = track.videoId
                            scope.launch(Dispatchers.IO) {
                                libraryRepository.recordPlay(track)
                            }
                        }
                    }
                } else {
                    stopPositionPolling()
                    persistQueueState()
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                _isBuffering.value = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY) {
                    _playbackError.value = null
                }
                controller?.let { mc ->
                    val dur = mc.duration
                    if (dur > 0) _durationMs.value = dur
                }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                if (_sleepAfterCurrentTrack.value && reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                    _sleepAfterCurrentTrack.value = false
                    controller?.pause()
                }
                val mc = controller ?: return
                val idx = mc.currentMediaItemIndex
                val list = _queue.value
                if (idx in list.indices) {
                    _currentIndex.value = idx
                    val track = list[idx]
                    _currentTrack.value = track
                    _positionMs.value = 0L
                    _durationMs.value = (track.duration * 1000L).coerceAtLeast(0L)
                    _playbackError.value = null
                    lastRecordedPlayId = null
                    loadLyricsFor(track)
                    maybeExtendRadioQueue(idx, list)
                    persistQueueState()
                }
            }

            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                _shuffleEnabled.value = shuffleModeEnabled
            }

            override fun onRepeatModeChanged(repeatMode: Int) {
                _repeatMode.value = repeatMode
            }

            override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
                _playbackSpeed.value = playbackParameters.speed
            }

            override fun onPlayerError(error: PlaybackException) {
                _playbackError.value = error.localizedMessage ?: "Playback failed"
                _isBuffering.value = false
            }
        }

        private fun syncFromPlayer(mc: MediaController) {
            _isPlaying.value = mc.isPlaying
            _isBuffering.value = mc.playbackState == Player.STATE_BUFFERING
            _shuffleEnabled.value = mc.shuffleModeEnabled
            _repeatMode.value = mc.repeatMode
            _playbackSpeed.value = mc.playbackParameters.speed
            if (mc.duration > 0) _durationMs.value = mc.duration
            _positionMs.value = mc.currentPosition.coerceAtLeast(0L)
            if (mc.isPlaying) startPositionPolling()
        }

        private fun withController(action: (MediaController) -> Unit) {
            val mc = controller
            if (mc != null) {
                action(mc)
            } else {
                pendingAction = action
            }
        }

        fun playTrack(
            track: MusicTrack,
            queue: List<MusicTrack> = listOf(track),
            sourceLabel: String = "",
        ) {
            val normalizedQueue = if (queue.any { it.videoId == track.videoId }) queue else listOf(track) + queue
            val index = normalizedQueue.indexOfFirst { it.videoId == track.videoId }.coerceAtLeast(0)
            playQueue(normalizedQueue, startIndex = index, shuffle = false, sourceLabel = sourceLabel)
        }

        fun playQueue(
            tracks: List<MusicTrack>,
            startIndex: Int = 0,
            shuffle: Boolean = false,
            sourceLabel: String = "",
        ) {
            if (tracks.isEmpty()) return
            val ordered = if (shuffle) tracks.shuffled() else tracks
            val safeIndex = if (shuffle) 0 else startIndex.coerceIn(0, ordered.lastIndex)
            val target = ordered[safeIndex]

            _queue.value = ordered
            _currentIndex.value = safeIndex
            _currentTrack.value = target
            _playingFrom.value = sourceLabel
            _playbackError.value = null
            _positionMs.value = 0L
            _durationMs.value = (target.duration * 1000L).coerceAtLeast(0L)
            lastRecordedPlayId = null

            withController { mc ->
                mc.shuffleModeEnabled = false
                mc.setMediaItems(ordered.map { it.toMediaItem() }, safeIndex, 0L)
                mc.prepare()
                mc.play()
            }

            loadLyricsFor(target)
            maybeExtendRadioQueue(safeIndex, ordered)
            persistQueueState()
        }

        fun togglePlayPause() {
            withController { mc ->
                if (mc.isPlaying) mc.pause() else {
                    if (mc.playbackState == Player.STATE_IDLE) mc.prepare()
                    mc.play()
                }
            }
        }

        fun next() {
            withController { mc ->
                if (mc.hasNextMediaItem()) {
                    mc.seekToNextMediaItem()
                } else {
                    _currentTrack.value?.let { current ->
                        scope.launch {
                            val radio = InnertubeMusicService.getRelatedRadioTracks(current.videoId)
                            if (radio.isNotEmpty()) {
                                appendTracksToController(radio)
                                mc.seekToNextMediaItem()
                            }
                        }
                    }
                }
            }
        }

        fun previous() {
            withController { mc ->
                if (mc.currentPosition > 3_500L) {
                    mc.seekTo(0L)
                } else if (mc.hasPreviousMediaItem()) {
                    mc.seekToPreviousMediaItem()
                } else {
                    mc.seekTo(0L)
                }
            }
        }

        fun seekTo(positionMs: Long) {
            val clamped = positionMs.coerceAtLeast(0L)
            _positionMs.value = clamped
            withController { it.seekTo(clamped) }
        }

        fun skipToIndex(index: Int) {
            val list = _queue.value
            if (index !in list.indices) return
            withController { mc ->
                mc.seekToDefaultPosition(index)
                if (!mc.isPlaying) mc.play()
            }
        }

        fun toggleShuffle() {
            withController { mc ->
                mc.shuffleModeEnabled = !mc.shuffleModeEnabled
                _shuffleEnabled.value = mc.shuffleModeEnabled
            }
        }

        fun cycleRepeat() {
            withController { mc ->
                val nextMode = when (mc.repeatMode) {
                    Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                    Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                    else -> Player.REPEAT_MODE_OFF
                }
                mc.repeatMode = nextMode
                _repeatMode.value = nextMode
            }
        }

        fun setPlaybackSpeed(speed: Float) {
            val clamped = speed.coerceIn(0.5f, 2.0f)
            _playbackSpeed.value = clamped
            withController { mc -> mc.setPlaybackSpeed(clamped) }
            scope.launch { preferences.setPlaybackSpeed(clamped) }
        }

        fun playNext(track: MusicTrack) {
            val currentList = _queue.value.toMutableList()
            if (currentList.isEmpty()) {
                playTrack(track)
                return
            }
            val insertAt = (_currentIndex.value + 1).coerceIn(0, currentList.size)
            currentList.add(insertAt, track)
            _queue.value = currentList
            withController { mc -> mc.addMediaItem(insertAt, track.toMediaItem()) }
            persistQueueState()
        }

        fun addToQueue(track: MusicTrack) {
            val currentList = _queue.value.toMutableList()
            if (currentList.isEmpty()) {
                playTrack(track)
                return
            }
            currentList.add(track)
            _queue.value = currentList
            withController { mc -> mc.addMediaItem(track.toMediaItem()) }
            persistQueueState()
        }

        fun removeFromQueue(index: Int) {
            val currentList = _queue.value.toMutableList()
            if (index !in currentList.indices || index == _currentIndex.value) return
            currentList.removeAt(index)
            if (index < _currentIndex.value) {
                _currentIndex.value = (_currentIndex.value - 1).coerceAtLeast(0)
            }
            _queue.value = currentList
            withController { mc -> mc.removeMediaItem(index) }
            persistQueueState()
        }

        fun moveQueueItem(fromIndex: Int, toIndex: Int) {
            val currentList = _queue.value.toMutableList()
            if (fromIndex !in currentList.indices || toIndex !in currentList.indices || fromIndex == toIndex) return
            val item = currentList.removeAt(fromIndex)
            currentList.add(toIndex, item)
            val active = _currentIndex.value
            _currentIndex.value = when {
                active == fromIndex -> toIndex
                fromIndex < active && toIndex >= active -> active - 1
                fromIndex > active && toIndex <= active -> active + 1
                else -> active
            }
            _queue.value = currentList
            withController { mc -> mc.moveMediaItem(fromIndex, toIndex) }
            persistQueueState()
        }

        fun startSleepTimer(minutes: Int) {
            sleepTimerJob?.cancel()
            _sleepAfterCurrentTrack.value = false
            val totalMs = minutes * 60_000L
            _sleepTimerRemainingMs.value = totalMs
            sleepTimerJob = scope.launch {
                var remaining = totalMs
                while (remaining > 0L && isActive) {
                    delay(1_000L)
                    remaining = (remaining - 1_000L).coerceAtLeast(0L)
                    _sleepTimerRemainingMs.value = remaining
                }
                _sleepTimerRemainingMs.value = null
                controller?.pause()
            }
        }

        fun sleepAtEndOfTrack() {
            sleepTimerJob?.cancel()
            _sleepTimerRemainingMs.value = null
            _sleepAfterCurrentTrack.value = true
        }

        fun cancelSleepTimer() {
            sleepTimerJob?.cancel()
            _sleepTimerRemainingMs.value = null
            _sleepAfterCurrentTrack.value = false
        }

        fun refreshLyrics() {
            _currentTrack.value?.let { loadLyricsFor(it, forceRefresh = true) }
        }

        fun clearStreamCache() {
            withController { mc ->
                mc.sendCustomCommand(SessionCommand(FlowMusicService.ACTION_CLEAR_CACHE, Bundle.EMPTY), Bundle.EMPTY)
            }
        }

        private fun loadLyricsFor(track: MusicTrack, forceRefresh: Boolean = false) {
            lyricsJob?.cancel()
            _lyrics.value = null
            _isLyricsLoading.value = true
            lyricsJob = scope.launch {
                val result = lyricsHelper.getLyrics(
                    videoId = track.videoId,
                    title = track.title,
                    artist = track.artist,
                    durationSec = track.duration,
                    album = track.album.takeIf { it.isNotBlank() },
                    forceRefresh = forceRefresh,
                )
                if (_currentTrack.value?.videoId == track.videoId) {
                    _lyrics.value = result
                    _isLyricsLoading.value = false
                }
            }
        }

        private fun maybeExtendRadioQueue(currentIdx: Int, list: List<MusicTrack>) {
            val current = list.getOrNull(currentIdx) ?: return
            if (current.isLocal) return
            if (currentIdx < list.lastIndex - 1) return
            if (radioFetchJob?.isActive == true) return

            radioFetchJob = scope.launch {
                val endless = preferences.endlessRadio.first()
                if (!endless) return@launch
                val existingIds = _queue.value.map { it.videoId }.toSet()
                val related = InnertubeMusicService.getRelatedRadioTracks(current.videoId)
                    .filter { it.videoId !in existingIds }
                    .take(15)
                if (related.isNotEmpty()) {
                    appendTracksToController(related)
                }
            }
        }

        private fun appendTracksToController(tracks: List<MusicTrack>) {
            val updated = _queue.value + tracks
            _queue.value = updated
            withController { mc -> mc.addMediaItems(tracks.map { it.toMediaItem() }) }
        }

        private fun startPositionPolling() {
            if (positionPollJob?.isActive == true) return
            positionPollJob = scope.launch {
                while (isActive) {
                    controller?.let { mc ->
                        _positionMs.value = mc.currentPosition.coerceAtLeast(0L)
                        if (mc.duration > 0) _durationMs.value = mc.duration
                    }
                    delay(250L)
                }
            }
        }

        private fun stopPositionPolling() {
            positionPollJob?.cancel()
            positionPollJob = null
        }

        private fun persistQueueState() {
            val list = _queue.value
            if (list.isEmpty()) return
            val idx = _currentIndex.value.coerceIn(0, list.lastIndex)
            val pos = _positionMs.value
            val from = _playingFrom.value
            scope.launch(Dispatchers.IO) {
                val encoded = runCatching { json.encodeToString(list.take(50)) }.getOrNull() ?: return@launch
                preferences.saveQueue(encoded, idx, pos, from)
            }
        }

        private fun MusicTrack.toMediaItem(): MediaItem {
            val uri = if (isLocal) {
                localUri?.let(Uri::parse) ?: LocalMediaIds.audioUri(videoId) ?: Uri.EMPTY
            } else {
                Uri.parse("${FlowMusicService.MUSIC_SCHEME}://$videoId")
            }

            val builder = MediaItem.Builder()
                .setMediaId(videoId)
                .setUri(uri)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(title)
                        .setArtist(artist)
                        .setAlbumTitle(album.takeIf { it.isNotBlank() })
                        .setArtworkUri(highResThumbnailUrl.takeIf { it.isNotBlank() }?.let(Uri::parse))
                        .setDurationMs(duration.takeIf { it > 0 }?.let { it * 1000L })
                        .build(),
                )
            if (!isLocal) {
                builder.setCustomCacheKey(videoId)
            }
            return builder.build()
        }
    }
