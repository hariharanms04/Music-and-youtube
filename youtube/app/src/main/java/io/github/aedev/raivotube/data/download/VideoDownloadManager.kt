package io.github.aedev.raivotube.data.download

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.Environment
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.aedev.raivotube.data.local.VideoLibraryRepository
import io.github.aedev.raivotube.data.model.Video
import io.github.aedev.raivotube.network.StreamOkHttpClient
import io.github.aedev.raivotube.player.stream.AudioStreamFormat
import io.github.aedev.raivotube.player.stream.VideoQualityOption
import io.github.aedev.raivotube.player.stream.VideoStreamFormat
import io.github.aedev.raivotube.player.stream.VideoStreamResolver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import javax.inject.Inject
import javax.inject.Singleton

data class DownloadTaskState(
    val videoId: String,
    val qualityLabel: String,
    val progress: Float,
    val isCompleted: Boolean = false,
    val error: String? = null,
)

@Singleton
class VideoDownloadManager @Inject constructor(
    @ApplicationContext private val context: Context,
    @StreamOkHttpClient private val okHttpClient: OkHttpClient,
    private val streamResolver: VideoStreamResolver,
    private val libraryRepository: VideoLibraryRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _activeDownloads = MutableStateFlow<Map<String, DownloadTaskState>>(emptyMap())
    val activeDownloads: StateFlow<Map<String, DownloadTaskState>> = _activeDownloads.asStateFlow()

    private fun downloadDir(): File {
        val base = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: context.filesDir
        return File(base, "RaivoTube").apply { mkdirs() }
    }

    fun startDownload(video: Video, quality: VideoQualityOption) {
        val current = _activeDownloads.value[video.id]
        if (current != null && !current.isCompleted && current.error == null) return

        updateTask(
            DownloadTaskState(
                videoId = video.id,
                qualityLabel = quality.label,
                progress = 0.02f,
            )
        )

        scope.launch {
            runCatching {
                val resolved = streamResolver.resolve(video.id, forceRefresh = true).getOrThrow()
                val progressive = resolved.videoStreams
                    .filter { !it.isAdaptiveOnly }
                    .let { list ->
                        list.filter { it.height <= quality.maxHeight }.maxByOrNull { it.height }
                            ?: list.maxByOrNull { it.height }
                    }

                val desiredAdaptive = resolved.pickVideoStream(quality.maxHeight)
                val safeTitle = video.title.replace(Regex("[^A-Za-z0-9._ -]"), "_").take(40).trim().ifBlank { video.id }

                if (desiredAdaptive != null && desiredAdaptive.isAdaptiveOnly) {
                    val isMp4Video = desiredAdaptive.mimeType.contains("mp4", ignoreCase = true)
                    val matchingAudio = pickCompatibleAudio(resolved.audioStreams, preferMp4 = isMp4Video)
                    if (matchingAudio != null &&
                        ((isMp4Video && matchingAudio.mimeType.contains("mp4", ignoreCase = true)) ||
                            (!isMp4Video && matchingAudio.mimeType.contains("webm", ignoreCase = true)))
                    ) {
                        val ext = if (isMp4Video) "mp4" else "webm"
                        val muxFormat = if (isMp4Video) MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4 else MediaMuxer.OutputFormat.MUXER_OUTPUT_WEBM
                        val outFile = File(downloadDir(), "${video.id}_${safeTitle}.$ext")
                        val vTmp = File(downloadDir(), "${video.id}.vpart")
                        val aTmp = File(downloadDir(), "${video.id}.apart")
                        try {
                            downloadToFile(desiredAdaptive.url, desiredAdaptive.userAgent, vTmp) { frac ->
                                updateProgress(video.id, desiredAdaptive.qualityLabel, frac * 0.72f)
                            }
                            downloadToFile(matchingAudio.url, matchingAudio.userAgent, aTmp) { frac ->
                                updateProgress(video.id, desiredAdaptive.qualityLabel, 0.72f + frac * 0.18f)
                            }
                            updateProgress(video.id, desiredAdaptive.qualityLabel, 0.92f)
                            muxTracks(vTmp, aTmp, outFile, muxFormat)
                            libraryRepository.markDownloaded(
                                video = video,
                                path = outFile.absolutePath,
                                quality = desiredAdaptive.qualityLabel,
                                sizeBytes = outFile.length(),
                            )
                            updateTask(
                                DownloadTaskState(
                                    videoId = video.id,
                                    qualityLabel = desiredAdaptive.qualityLabel,
                                    progress = 1f,
                                    isCompleted = true,
                                )
                            )
                            return@runCatching
                        } catch (_: Throwable) {
                            vTmp.delete()
                            aTmp.delete()
                            outFile.delete()
                        } finally {
                            vTmp.delete()
                            aTmp.delete()
                        }
                    }
                }

                val fallbackStream = progressive
                    ?: desiredAdaptive
                    ?: throw IOException("No downloadable stream found")
                val outFile = File(downloadDir(), "${video.id}_${safeTitle}.mp4")
                downloadToFile(fallbackStream.url, fallbackStream.userAgent, outFile) { frac ->
                    updateProgress(video.id, fallbackStream.qualityLabel, frac)
                }
                libraryRepository.markDownloaded(
                    video = video,
                    path = outFile.absolutePath,
                    quality = fallbackStream.qualityLabel,
                    sizeBytes = outFile.length(),
                )
                updateTask(
                    DownloadTaskState(
                        videoId = video.id,
                        qualityLabel = fallbackStream.qualityLabel,
                        progress = 1f,
                        isCompleted = true,
                    )
                )
            }.onFailure { err ->
                updateTask(
                    DownloadTaskState(
                        videoId = video.id,
                        qualityLabel = quality.label,
                        progress = 0f,
                        error = err.message ?: "Download failed",
                    )
                )
            }
        }
    }

    fun dismissTaskState(videoId: String) {
        _activeDownloads.update { it - videoId }
    }

    private fun pickCompatibleAudio(audioStreams: List<AudioStreamFormat>, preferMp4: Boolean): AudioStreamFormat? {
        val originals = audioStreams.filter { it.isOriginal }.ifEmpty { audioStreams }
        return if (preferMp4) {
            originals.filter { it.mimeType.contains("mp4", ignoreCase = true) }.maxByOrNull { it.bitrate }
        } else {
            originals.filter { it.mimeType.contains("webm", ignoreCase = true) }.maxByOrNull { it.bitrate }
        } ?: originals.maxByOrNull { it.bitrate }
    }

    private fun downloadToFile(
        url: String,
        userAgent: String,
        target: File,
        onProgress: (Float) -> Unit,
    ) {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", userAgent)
            .build()
        okHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("HTTP ${response.code} downloading stream")
            }
            val body = response.body
            val total = body.contentLength().coerceAtLeast(1L)
            val buffer = ByteArray(64 * 1024)
            var downloaded = 0L
            body.byteStream().use { input ->
                FileOutputStream(target).use { output ->
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        onProgress((downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                    }
                    output.flush()
                }
            }
        }
    }

    private fun muxTracks(
        videoFile: File,
        audioFile: File,
        outputFile: File,
        muxFormat: Int,
    ) {
        val videoExtractor = MediaExtractor()
        val audioExtractor = MediaExtractor()
        val muxer = MediaMuxer(outputFile.absolutePath, muxFormat)
        try {
            videoExtractor.setDataSource(videoFile.absolutePath)
            audioExtractor.setDataSource(audioFile.absolutePath)

            val vTrackIndex = findFirstTrack(videoExtractor, "video/")
            val aTrackIndex = findFirstTrack(audioExtractor, "audio/")
            if (vTrackIndex < 0 || aTrackIndex < 0) {
                throw IOException("Missing track for muxing")
            }

            videoExtractor.selectTrack(vTrackIndex)
            audioExtractor.selectTrack(aTrackIndex)

            val outVideoTrack = muxer.addTrack(videoExtractor.getTrackFormat(vTrackIndex))
            val outAudioTrack = muxer.addTrack(audioExtractor.getTrackFormat(aTrackIndex))
            muxer.start()

            val buffer = ByteBuffer.allocateDirect(1024 * 1024)
            val info = MediaCodec.BufferInfo()

            copySamples(videoExtractor, muxer, outVideoTrack, buffer, info)
            copySamples(audioExtractor, muxer, outAudioTrack, buffer, info)
            muxer.stop()
        } finally {
            runCatching { videoExtractor.release() }
            runCatching { audioExtractor.release() }
            runCatching { muxer.release() }
        }
    }

    private fun findFirstTrack(extractor: MediaExtractor, mimePrefix: String): Int {
        for (i in 0 until extractor.trackCount) {
            val format = extractor.getTrackFormat(i)
            val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
            if (mime.startsWith(mimePrefix)) return i
        }
        return -1
    }

    private fun copySamples(
        extractor: MediaExtractor,
        muxer: MediaMuxer,
        outTrack: Int,
        buffer: ByteBuffer,
        info: MediaCodec.BufferInfo,
    ) {
        while (true) {
            buffer.clear()
            val sampleSize = extractor.readSampleData(buffer, 0)
            if (sampleSize < 0) break
            info.offset = 0
            info.size = sampleSize
            info.presentationTimeUs = extractor.sampleTime.coerceAtLeast(0L)
            info.flags = extractor.sampleFlags
            muxer.writeSampleData(outTrack, buffer, info)
            extractor.advance()
        }
    }

    private fun updateProgress(videoId: String, qualityLabel: String, progress: Float) {
        updateTask(
            DownloadTaskState(
                videoId = videoId,
                qualityLabel = qualityLabel,
                progress = progress.coerceIn(0f, 0.99f),
            )
        )
    }

    private fun updateTask(state: DownloadTaskState) {
        _activeDownloads.update { it + (state.videoId to state) }
    }
}
