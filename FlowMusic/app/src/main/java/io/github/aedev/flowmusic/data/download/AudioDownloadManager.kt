package io.github.aedev.flowmusic.data.download

import android.content.Context
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.aedev.flowmusic.data.local.FlowMusicPreferences
import io.github.aedev.flowmusic.data.local.MusicLibraryRepository
import io.github.aedev.flowmusic.data.model.MusicTrack
import io.github.aedev.flowmusic.network.StreamOkHttpClient
import io.github.aedev.flowmusic.player.stream.AudioStreamResolver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AudioDownloadManager
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        @StreamOkHttpClient private val okHttpClient: OkHttpClient,
        private val libraryRepository: MusicLibraryRepository,
        private val preferences: FlowMusicPreferences,
    ) {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private val downloadsDir: File by lazy {
            File(context.filesDir, "downloaded_music").apply { mkdirs() }
        }

        private val _progress = MutableStateFlow<Map<String, Float>>(emptyMap())
        val progress: StateFlow<Map<String, Float>> = _progress.asStateFlow()

        fun download(track: MusicTrack) {
            if (track.isLocal) return
            if (_progress.value.containsKey(track.videoId)) return

            scope.launch {
                _progress.update { it + (track.videoId to 0f) }
                try {
                    val quality = preferences.audioQuality.first()
                    val resolved = AudioStreamResolver.resolve(track.videoId, quality).getOrThrow()
                    val ext = if (resolved.mimeType.contains("webm", ignoreCase = true) || resolved.mimeType.contains("opus", ignoreCase = true)) {
                        "webm"
                    } else {
                        "m4a"
                    }
                    val targetFile = File(downloadsDir, "${track.videoId}.$ext")
                    val tempFile = File(downloadsDir, "${track.videoId}.tmp")

                    val request = Request.Builder()
                        .url(resolved.url)
                        .header("User-Agent", resolved.userAgent)
                        .build()

                    okHttpClient.newCall(request).execute().use { response ->
                        if (!response.isSuccessful) {
                            throw IllegalStateException("Download HTTP ${response.code}")
                        }
                        val body = response.body
                        val totalBytes = body.contentLength().coerceAtLeast(1L)
                        var downloaded = 0L
                        body.byteStream().use { input ->
                            FileOutputStream(tempFile).use { output ->
                                val buffer = ByteArray(16 * 1024)
                                while (true) {
                                    val read = input.read(buffer)
                                    if (read <= 0) break
                                    output.write(buffer, 0, read)
                                    downloaded += read
                                    val pct = (downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 0.99f)
                                    _progress.update { it + (track.videoId to pct) }
                                }
                            }
                        }
                    }

                    if (targetFile.exists()) targetFile.delete()
                    if (!tempFile.renameTo(targetFile)) {
                        tempFile.copyTo(targetFile, overwrite = true)
                        tempFile.delete()
                    }
                    libraryRepository.markDownloaded(track, targetFile.absolutePath)
                } catch (e: Exception) {
                    Log.e("AudioDownloadManager", "Failed to download ${track.videoId}: ${e.message}", e)
                } finally {
                    _progress.update { it - track.videoId }
                }
            }
        }

        fun remove(videoId: String) {
            scope.launch {
                libraryRepository.removeDownload(videoId)
            }
        }
    }
