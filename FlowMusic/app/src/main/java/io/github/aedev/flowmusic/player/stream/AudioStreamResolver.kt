package io.github.aedev.flowmusic.player.stream

import android.net.Uri
import android.util.Log
import io.github.aedev.flowmusic.innertube.YouTube
import io.github.aedev.flowmusic.innertube.models.YouTubeClient
import io.github.aedev.flowmusic.innertube.models.YouTubeLocale
import io.github.aedev.flowmusic.innertube.models.response.PlayerResponse
import io.github.aedev.flowmusic.utils.ExpiringLruCache
import io.github.aedev.flowmusic.utils.cipher.CipherDeobfuscator
import io.github.aedev.flowmusic.utils.cipher.PipePipeNsigDecoder
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.net.URLDecoder
import java.util.concurrent.ConcurrentHashMap

enum class AudioQuality {
    AUTO,
    HIGH,
    MEDIUM,
    LOW,
}

data class ResolvedAudioStream(
    val url: String,
    val userAgent: String,
    val mimeType: String,
    val bitrate: Int,
    val loudnessDb: Double?,
    val expiresInSeconds: Int,
    val clientName: String,
)

object AudioStreamResolver {
    private const val TAG = "AudioStreamResolver"
    private const val CACHE_ENTRIES = 48
    private const val MAX_CACHE_TTL_MS = 600_000L
    private const val PER_CLIENT_TIMEOUT_MS = 8_000L

    private val cache = ExpiringLruCache<String, ResolvedAudioStream>(CACHE_ENTRIES)
    private val inFlight = ConcurrentHashMap<String, CompletableDeferred<Result<ResolvedAudioStream>>>()

    private val clientLadder = listOf(
        YouTubeClient.VISIONOS,
        YouTubeClient.VISIONOS_1_06,
        YouTubeClient.TV_TIZEN,
        YouTubeClient.TVHTML5_SIMPLY,
        YouTubeClient.ANDROID_VR_1_65_10,
        YouTubeClient.ANDROID_VR_1_61_48,
        YouTubeClient.ANDROID_VR_NO_AUTH,
        YouTubeClient.WEB_REMIX,
        YouTubeClient.MOBILE,
    )

    private fun clientKey(client: YouTubeClient): String =
        client.friendlyName ?: "${client.clientName}_${client.clientVersion}"

    private val failedClients = ConcurrentHashMap<String, MutableSet<String>>()

    fun cached(videoId: String): ResolvedAudioStream? = cache.fresh(videoId)

    fun invalidate(videoId: String, failedClientName: String? = null) {
        cache.remove(videoId)
        inFlight.remove(videoId)
        if (!failedClientName.isNullOrBlank()) {
            failedClients.getOrPut(videoId) { ConcurrentHashMap.newKeySet() }.add(failedClientName)
        }
    }

    fun clearCache() {
        cache.clear()
        failedClients.clear()
    }

    suspend fun resolve(
        videoId: String,
        quality: AudioQuality = AudioQuality.AUTO,
    ): Result<ResolvedAudioStream> =
        withContext(Dispatchers.IO) {
            cache.fresh(videoId)?.let { return@withContext Result.success(it) }

            inFlight[videoId]?.takeIf { it.isActive }?.let { return@withContext it.await() }

            val deferred = CompletableDeferred<Result<ResolvedAudioStream>>()
            val existing = inFlight.putIfAbsent(videoId, deferred)
            if (existing != null && existing.isActive) {
                return@withContext existing.await()
            }

            try {
                val result = resolveInternal(videoId, quality)
                result.getOrNull()?.let { resolved ->
                    val ttlMs = minOf(resolved.expiresInSeconds * 1000L - 60_000L, MAX_CACHE_TTL_MS).coerceAtLeast(30_000L)
                    cache.put(videoId, resolved, ttlMs)
                }
                deferred.complete(result)
                result
            } catch (e: Exception) {
                val failure = Result.failure<ResolvedAudioStream>(e)
                deferred.complete(failure)
                failure
            } finally {
                inFlight.remove(videoId, deferred)
            }
        }

    private suspend fun resolveInternal(
        videoId: String,
        quality: AudioQuality,
    ): Result<ResolvedAudioStream> {
        YouTube.ensureVisitorData()
        val skip = failedClients[videoId].orEmpty()

        for (client in clientLadder) {
            if (clientKey(client) in skip) continue
            val resolved = tryClient(videoId, client, quality)
            if (resolved != null) {
                Log.d(TAG, "Resolved $videoId via ${clientKey(client)} (${resolved.mimeType}, ${resolved.bitrate} bps)")
                return Result.success(resolved)
            }
        }

        // If all unskipped clients failed, clear skip list and try skipped ones once
        if (skip.isNotEmpty()) {
            failedClients.remove(videoId)
            for (client in clientLadder) {
                if (clientKey(client) !in skip) continue
                val resolved = tryClient(videoId, client, quality)
                if (resolved != null) return Result.success(resolved)
            }
        }

        // Check if YouTube Music moved the track to a newer videoId
        val movedId = runCatching {
            YouTube.resolveMusicUrl("https://music.youtube.com/watch?v=$videoId").getOrNull()
        }.getOrNull()?.takeIf { it.isNotBlank() && it != videoId }

        if (movedId != null) {
            for (client in clientLadder.take(4)) {
                val resolved = tryClient(movedId, client, quality)
                if (resolved != null) return Result.success(resolved)
            }
        }

        return Result.failure(IOException("Unable to resolve playable audio stream for $videoId"))
    }

    private suspend fun tryClient(
        videoId: String,
        client: YouTubeClient,
        quality: AudioQuality,
    ): ResolvedAudioStream? =
        withTimeoutOrNull(PER_CLIENT_TIMEOUT_MS) {
            val signatureTimestamp = if (client.useSignatureTimestamp) {
                if (client == YouTubeClient.TV_TIZEN) {
                    PipePipeNsigDecoder.signatureTimestamp() ?: CipherDeobfuscator.ensureSignatureTimestamp()
                } else {
                    CipherDeobfuscator.ensureSignatureTimestamp()
                }
            } else {
                null
            }

            val apiUrl = if (client == YouTubeClient.WEB_REMIX) {
                YouTubeClient.API_URL_YOUTUBE_MUSIC
            } else {
                YouTubeClient.API_URL_YOUTUBE
            }

            val response = YouTube.player(
                videoId = videoId,
                playlistId = null,
                client = client,
                signatureTimestamp = signatureTimestamp,
                localeOverride = YouTubeLocale.EXTRACTION,
                apiUrl = apiUrl,
            ).getOrNull() ?: return@withTimeoutOrNull null

            if (!response.playabilityStatus.status.equals("OK", ignoreCase = true)) {
                Log.d(TAG, "${clientKey(client)} rejected $videoId: ${response.playabilityStatus.status} - ${response.playabilityStatus.reason}")
                return@withTimeoutOrNull null
            }

            val audioFormats = (response.streamingData?.adaptiveFormats.orEmpty() + response.streamingData?.formats.orEmpty())
                .filter { it.isAudio && !it.isDynamicRangeCompressed }
                .ifEmpty {
                    (response.streamingData?.adaptiveFormats.orEmpty() + response.streamingData?.formats.orEmpty())
                        .filter { it.isAudio }
                }

            val bestFormat = selectBestAudioFormat(audioFormats, quality) ?: return@withTimeoutOrNull null
            val playableUrl = buildPlayableUrl(bestFormat) ?: return@withTimeoutOrNull null
            val streamUserAgent = if (client == YouTubeClient.VISIONOS_1_06) {
                YouTubeClient.VISIONOS.userAgent
            } else {
                client.userAgent
            }

            ResolvedAudioStream(
                url = playableUrl,
                userAgent = streamUserAgent,
                mimeType = bestFormat.mimeType,
                bitrate = bestFormat.bitrate,
                loudnessDb = bestFormat.loudnessDb ?: response.playerConfig?.audioConfig?.loudnessDb,
                expiresInSeconds = response.streamingData?.expiresInSeconds?.takeIf { it > 0 } ?: 1800,
                clientName = clientKey(client),
            )
        }

    private fun selectBestAudioFormat(
        formats: List<PlayerResponse.StreamingData.Format>,
        quality: AudioQuality,
    ): PlayerResponse.StreamingData.Format? {
        if (formats.isEmpty()) return null
        val preferred = formats.filter { it.isOriginal }.ifEmpty { formats }
        return when (quality) {
            AudioQuality.LOW -> preferred.minByOrNull { it.bitrate }
            AudioQuality.MEDIUM -> preferred.minByOrNull { kotlin.math.abs(it.bitrate - 128_000) }
            AudioQuality.HIGH, AudioQuality.AUTO ->
                preferred.maxByOrNull { format ->
                    val opusBonus = if (format.mimeType.contains("opus", ignoreCase = true) || format.mimeType.contains("webm", ignoreCase = true)) 15_000 else 0
                    format.bitrate + opusBonus
                }
        }
    }

    private suspend fun buildPlayableUrl(format: PlayerResponse.StreamingData.Format): String? {
        val rawUrl = format.url?.takeIf { it.isNotBlank() } ?: run {
            val cipherString = format.signatureCipher ?: format.cipher ?: return null
            decipherUrl(cipherString) ?: return null
        }

        // Transform throttle `n` parameter when present
        val withN = if (rawUrl.contains("n=")) {
            val localTransformed = CipherDeobfuscator.transformNParamInUrl(rawUrl)
            if (localTransformed != rawUrl) {
                localTransformed
            } else {
                PipePipeNsigDecoder.deobfuscateUrl(rawUrl) ?: rawUrl
            }
        } else {
            rawUrl
        }

        return withN
    }

    private suspend fun decipherUrl(cipherString: String): String? {
        val params = parseQueryParams(cipherString)
        val baseUrl = params["url"] ?: return null
        val encryptedSig = params["s"] ?: return baseUrl
        val sp = params["sp"] ?: "signature"

        val decryptedSig = CipherDeobfuscator.deobfuscateSignature(encryptedSig)
            ?: PipePipeNsigDecoder.decodeSignatures(listOf(encryptedSig))[encryptedSig]
            ?: return null

        val separator = if ('?' in baseUrl) '&' else '?'
        return "$baseUrl$separator${Uri.encode(sp)}=${Uri.encode(decryptedSig)}"
    }

    private fun parseQueryParams(query: String): Map<String, String> =
        query.split('&').mapNotNull { part ->
            val idx = part.indexOf('=')
            if (idx <= 0) return@mapNotNull null
            val key = URLDecoder.decode(part.substring(0, idx), "UTF-8")
            val value = URLDecoder.decode(part.substring(idx + 1), "UTF-8")
            key to value
        }.toMap()
}
