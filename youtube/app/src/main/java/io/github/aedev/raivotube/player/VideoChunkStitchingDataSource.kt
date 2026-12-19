package io.github.aedev.raivotube.player

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.TransferListener
import java.io.IOException

/**
 * Fetches HTTP/HTTPS YouTube video & audio streams in bounded 512 KB chunks and stitches them
 * into one continuous stream so YouTube CDN does not throttle open-ended connections mid-video.
 */
@OptIn(UnstableApi::class)
internal class VideoChunkStitchingDataSource(
    private val upstream: DataSource,
) : DataSource {
    private var stitched: DataSpec? = null
    private var bytesRead = 0L
    private var bytesSinceOpen = 0L

    override fun addTransferListener(transferListener: TransferListener) = upstream.addTransferListener(transferListener)

    override fun open(dataSpec: DataSpec): Long {
        val length = upstream.open(dataSpec)
        val isHttp = dataSpec.uri.scheme.equals("http", ignoreCase = true) ||
            dataSpec.uri.scheme.equals("https", ignoreCase = true)
        val streamed = dataSpec.length == C.LENGTH_UNSET.toLong() && isHttp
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

    companion object {
        private const val CHUNK_LENGTH = 512L * 1024L
        private val URL_RANGE_PARAM_REGEX = Regex("""([?&])range=\d+-\d*(&?)""")

        fun wrap(baseFactory: DataSource.Factory): DataSource.Factory {
            val resolving = ResolvingDataSource.Factory(baseFactory) { dataSpec ->
                val scheme = dataSpec.uri.scheme
                if (!scheme.equals("http", ignoreCase = true) && !scheme.equals("https", ignoreCase = true)) {
                    return@Factory dataSpec
                }
                val cleanUrl = removeRangeParameter(dataSpec.uri.toString())
                val requestLength = if (dataSpec.length > 0L) dataSpec.length else CHUNK_LENGTH
                dataSpec.buildUpon()
                    .setUri(Uri.parse(cleanUrl))
                    .setLength(requestLength)
                    .build()
            }
            return Factory(resolving)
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
    }

    class Factory(
        private val upstream: DataSource.Factory,
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource = VideoChunkStitchingDataSource(upstream.createDataSource())
    }
}
