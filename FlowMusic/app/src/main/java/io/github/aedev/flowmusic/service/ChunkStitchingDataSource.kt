package io.github.aedev.flowmusic.service

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import java.io.IOException

/**
 * Reads a streamed song as one continuous stream while [FlowMusicService] fetches bounded 512 KB
 * chunks from YouTube CDN, preventing open-ended connection throttling/stalls mid-song.
 */
@OptIn(UnstableApi::class)
internal class ChunkStitchingDataSource(
    private val upstream: DataSource,
) : DataSource {
    private var stitched: DataSpec? = null
    private var bytesRead = 0L
    private var bytesSinceOpen = 0L

    override fun addTransferListener(transferListener: TransferListener) = upstream.addTransferListener(transferListener)

    override fun open(dataSpec: DataSpec): Long {
        val length = upstream.open(dataSpec)
        val streamed =
            dataSpec.length == C.LENGTH_UNSET.toLong() &&
                dataSpec.uri.scheme == FlowMusicService.MUSIC_SCHEME &&
                upstream.uri?.scheme !in DEVICE_SCHEMES
        stitched = dataSpec.takeIf { streamed }
        bytesRead = 0L
        bytesSinceOpen = 0L
        return if (streamed) C.LENGTH_UNSET.toLong() else length
    }

    override fun read(
        buffer: ByteArray,
        offset: Int,
        length: Int,
    ): Int {
        if (length == 0) return 0
        val read = upstream.read(buffer, offset, length)
        val dataSpec = stitched ?: return read
        if (read != C.RESULT_END_OF_INPUT) {
            bytesRead += read
            bytesSinceOpen += read
            return read
        }
        if (bytesSinceOpen == 0L || !openNextChunk(dataSpec)) return C.RESULT_END_OF_INPUT
        return read(buffer, offset, length)
    }

    private fun openNextChunk(dataSpec: DataSpec): Boolean {
        upstream.close()
        bytesSinceOpen = 0L
        return try {
            upstream.open(dataSpec.subrange(bytesRead)) != 0L
        } catch (_: IOException) {
            false
        }
    }

    override fun getUri(): Uri? = upstream.uri

    override fun getResponseHeaders(): Map<String, List<String>> = upstream.responseHeaders

    override fun close() {
        stitched = null
        upstream.close()
    }

    class Factory(
        private val upstream: DataSource.Factory,
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource = ChunkStitchingDataSource(upstream.createDataSource())
    }

    companion object {
        private val DEVICE_SCHEMES = setOf("file", "content", "android.resource")
    }
}
