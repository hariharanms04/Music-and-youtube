package io.github.aedev.flowmusic.data.lyrics

import android.content.Context
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.aedev.flowmusic.innertube.YouTube
import io.github.aedev.flowmusic.network.MetadataOkHttpClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Collections
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

@Serializable
data class LyricsEntry(
    val timeMs: Long,
    val text: String,
) : Comparable<LyricsEntry> {
    override fun compareTo(other: LyricsEntry): Int = timeMs.compareTo(other.timeMs)
}

@Serializable
data class LyricsResult(
    val entries: List<LyricsEntry>,
    val source: String,
    val isSynced: Boolean,
)

object LrcParser {
    private val TIMESTAMP_REGEX = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")

    fun parse(raw: String, source: String): LyricsResult? {
        val lines = raw.lines()
        val synced = mutableListOf<LyricsEntry>()
        val plain = mutableListOf<String>()

        for (line in lines) {
            val trimmed = line.trim()
            if (trimmed.isEmpty()) continue
            val matches = TIMESTAMP_REGEX.findAll(trimmed).toList()
            if (matches.isEmpty()) {
                if (!trimmed.startsWith("[")) plain.add(trimmed)
                continue
            }
            val lyricText = TIMESTAMP_REGEX.replace(trimmed, "").trim()
            if (lyricText.isEmpty() || lyricText == "♪") continue
            for (match in matches) {
                val mins = match.groupValues[1].toLongOrNull() ?: continue
                val secs = match.groupValues[2].toLongOrNull() ?: continue
                val fracStr = match.groupValues[3]
                val ms = when (fracStr.length) {
                    0 -> 0L
                    1 -> fracStr.toLong() * 100L
                    2 -> fracStr.toLong() * 10L
                    else -> fracStr.take(3).toLong()
                }
                val timeMs = (mins * 60_000L) + (secs * 1_000L) + ms
                synced.add(LyricsEntry(timeMs = timeMs, text = lyricText))
            }
        }

        if (synced.isNotEmpty()) {
            return LyricsResult(
                entries = synced.sorted(),
                source = source,
                isSynced = true,
            )
        }
        if (plain.isNotEmpty()) {
            return LyricsResult(
                entries = plain.mapIndexed { idx, text -> LyricsEntry(timeMs = idx.toLong(), text = text) },
                source = source,
                isSynced = false,
            )
        }
        return null
    }

    fun fromPlainText(text: String, source: String): LyricsResult? {
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.isEmpty()) return null
        return LyricsResult(
            entries = lines.mapIndexed { idx, line -> LyricsEntry(timeMs = idx.toLong(), text = line) },
            source = source,
            isSynced = false,
        )
    }
}

@Singleton
class LyricsHelper
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        @MetadataOkHttpClient private val client: OkHttpClient,
    ) {
        private val json = Json { ignoreUnknownKeys = true }
        private val memoryCache: MutableMap<String, LyricsResult> =
            Collections.synchronizedMap(
                object : LinkedHashMap<String, LyricsResult>(32, 0.75f, true) {
                    override fun removeEldestEntry(eldest: Map.Entry<String, LyricsResult>) = size > 32
                },
            )
        private val diskDir: File by lazy { File(context.filesDir, "lyrics_cache").apply { mkdirs() } }

        suspend fun getLyrics(
            videoId: String,
            title: String,
            artist: String,
            durationSec: Int,
            album: String? = null,
            localPath: String? = null,
            forceRefresh: Boolean = false,
        ): LyricsResult? =
            withContext(Dispatchers.IO) {
                if (!forceRefresh) {
                    memoryCache[videoId]?.let { return@withContext it }
                    readDiskCache(videoId)?.let {
                        memoryCache[videoId] = it
                        return@withContext it
                    }
                }

                // 1. Local sidecar .lrc for local files
                if (!localPath.isNullOrBlank()) {
                    readLocalLrc(localPath)?.let {
                        cache(videoId, it)
                        return@withContext it
                    }
                }

                val cleanTitle = cleanTrackQuery(title)
                val cleanArtist = artist.split(",", "&", "feat.", "ft.").firstOrNull()?.trim().orEmpty().ifBlank { artist }

                // 2. Query LRCLIB and YouTube Music concurrently for fastest synced result
                val result = coroutineScope {
                    val lrcLibDeferred = async {
                        withTimeoutOrNull(6_000L) { fetchFromLrcLib(cleanTitle, cleanArtist, album, durationSec) }
                    }
                    val ytDeferred = async {
                        if (!videoId.startsWith("local_")) {
                            withTimeoutOrNull(6_000L) { fetchFromYouTubeMusic(videoId) }
                        } else {
                            null
                        }
                    }
                    val simpDeferred = async {
                        if (!videoId.startsWith("local_")) {
                            withTimeoutOrNull(6_000L) { fetchFromSimpMusic(videoId) }
                        } else {
                            null
                        }
                    }

                    val candidates = listOfNotNull(
                        lrcLibDeferred.await(),
                        ytDeferred.await(),
                        simpDeferred.await(),
                    )
                    candidates.firstOrNull { it.isSynced } ?: candidates.firstOrNull()
                }

                result?.also { cache(videoId, it) }
            }

        private fun readLocalLrc(audioPath: String): LyricsResult? =
            runCatching {
                val file = File(audioPath)
                val lrc = File(file.parentFile, "${file.nameWithoutExtension}.lrc")
                if (lrc.exists() && lrc.canRead()) {
                    LrcParser.parse(lrc.readText(), "Local .lrc")
                } else {
                    null
                }
            }.getOrNull()

        private fun fetchFromLrcLib(
            title: String,
            artist: String,
            album: String?,
            durationSec: Int,
        ): LyricsResult? {
            if (title.isBlank()) return null
            // Direct /api/get when duration is known
            if (durationSec > 0 && artist.isNotBlank()) {
                val url = "https://lrclib.net/api/get".toHttpUrl().newBuilder()
                    .addQueryParameter("track_name", title)
                    .addQueryParameter("artist_name", artist)
                    .apply { if (!album.isNullOrBlank()) addQueryParameter("album_name", album) }
                    .addQueryParameter("duration", durationSec.toString())
                    .build()
                runCatching {
                    val req = Request.Builder().url(url).header("User-Agent", "FlowMusic/1.0").build()
                    client.newCall(req).execute().use { res ->
                        if (res.isSuccessful) {
                            parseLrcLibObject(JSONObject(res.body.string()))?.let { return it }
                        }
                    }
                }
            }

            // Fallback /api/search
            val searchUrl = "https://lrclib.net/api/search".toHttpUrl().newBuilder()
                .addQueryParameter("track_name", title)
                .apply { if (artist.isNotBlank()) addQueryParameter("artist_name", artist) }
                .build()
            return runCatching {
                val req = Request.Builder().url(searchUrl).header("User-Agent", "FlowMusic/1.0").build()
                client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) return@use null
                    val arr = JSONArray(res.body.string())
                    if (arr.length() == 0) return@use null
                    val candidates = (0 until arr.length()).map { arr.getJSONObject(it) }
                    val best = if (durationSec > 0) {
                        candidates.minByOrNull { abs(it.optDouble("duration", durationSec.toDouble()) - durationSec) }
                    } else {
                        candidates.firstOrNull { it.optString("syncedLyrics").isNotBlank() } ?: candidates.firstOrNull()
                    }
                    best?.let(::parseLrcLibObject)
                }
            }.getOrNull()
        }

        private fun parseLrcLibObject(obj: JSONObject): LyricsResult? {
            val synced = obj.optString("syncedLyrics").takeIf { it.isNotBlank() && it != "null" }
            if (synced != null) {
                LrcParser.parse(synced, "LRCLIB")?.let { return it }
            }
            val plain = obj.optString("plainLyrics").takeIf { it.isNotBlank() && it != "null" }
            if (plain != null) {
                return LrcParser.fromPlainText(plain, "LRCLIB")
            }
            return null
        }

        private suspend fun fetchFromYouTubeMusic(videoId: String): LyricsResult? =
            runCatching {
                val endpoint = YouTube.lyricsEndpoint(videoId).getOrNull() ?: return@runCatching null
                val timed = YouTube.timedLyrics(endpoint).getOrNull().orEmpty()
                if (timed.isNotEmpty()) {
                    return@runCatching LyricsResult(
                        entries = timed.map { LyricsEntry(it.startMs, it.text) },
                        source = "YouTube Music",
                        isSynced = true,
                    )
                }
                val plain = YouTube.lyrics(endpoint).getOrNull()
                if (!plain.isNullOrBlank()) {
                    return@runCatching LrcParser.fromPlainText(plain, "YouTube Music")
                }
                null
            }.getOrNull()

        private fun fetchFromSimpMusic(videoId: String): LyricsResult? =
            runCatching {
                val url = "https://api-lyrics.simpmusic.org/v1/$videoId"
                val req = Request.Builder().url(url).header("User-Agent", "FlowMusic/1.0").build()
                client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) return@use null
                    val root = JSONObject(res.body.string())
                    val data = root.optJSONArray("data")?.optJSONObject(0) ?: return@use null
                    val synced = data.optString("syncedLyrics").takeIf { it.isNotBlank() && it != "null" }
                    if (synced != null) {
                        LrcParser.parse(synced, "SimpMusic")?.let { return@use it }
                    }
                    val plain = data.optString("plainLyric").takeIf { it.isNotBlank() && it != "null" }
                    if (plain != null) {
                        return@use LrcParser.fromPlainText(plain, "SimpMusic")
                    }
                    null
                }
            }.getOrNull()

        private fun cleanTrackQuery(raw: String): String =
            raw.replace(Regex("""\((?:Official|Audio|Lyric|Video|Visualizer|HD|4K|Explicit|Clean)[^)]*\)""", RegexOption.IGNORE_CASE), "")
                .replace(Regex("""\[(?:Official|Audio|Lyric|Video|Visualizer|HD|4K)[^]]*]""", RegexOption.IGNORE_CASE), "")
                .replace(Regex("""\s+"""), " ")
                .trim()

        private fun cache(videoId: String, result: LyricsResult) {
            memoryCache[videoId] = result
            runCatching {
                val safeName = videoId.replace(Regex("""[^a-zA-Z0-9_-]"""), "_")
                File(diskDir, "$safeName.json").writeText(json.encodeToString(result))
            }.onFailure {
                Log.w("LyricsHelper", "Disk cache write failed: ${it.message}")
            }
        }

        private fun readDiskCache(videoId: String): LyricsResult? =
            runCatching {
                val safeName = videoId.replace(Regex("""[^a-zA-Z0-9_-]"""), "_")
                val file = File(diskDir, "$safeName.json")
                if (!file.exists()) return@runCatching null
                json.decodeFromString<LyricsResult>(file.readText())
            }.getOrNull()
    }
