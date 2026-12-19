package io.github.aedev.raivotube.utils

object ThumbnailUrlResolver {
    private val youtubeVideoThumbnailPattern =
        Regex("""(?:https?:)?//(?:i\d*\.ytimg\.com|img\.youtube\.com)/(?:vi|vi_webp)/([^/?#]+)/[^/?#]+""")
    private val googleCdnSizePattern = Regex("""=s\d+[^?#]*|=w\d+-h\d+[^?#]*""")
    private const val AVATAR_SIZE_LIST = 176

    fun buildHighQualityYoutubeThumbnail(videoId: String): String {
        val id = videoId.trim()
        return if (id.isEmpty()) "" else "https://i.ytimg.com/vi/$id/hq720.jpg"
    }

    fun buildFallbackYoutubeThumbnail(videoId: String): String {
        val id = videoId.trim()
        return if (id.isEmpty()) "" else "https://i.ytimg.com/vi/$id/hqdefault.jpg"
    }

    fun buildMaxResYoutubeThumbnail(videoId: String): String {
        val id = videoId.trim()
        return if (id.isEmpty()) "" else "https://i.ytimg.com/vi/$id/maxresdefault.jpg"
    }

    fun normalizeVideoThumbnail(
        videoId: String,
        rawUrl: String?,
    ): String {
        val raw = rawUrl?.trim().orEmpty()
        if (raw.isEmpty()) return buildHighQualityYoutubeThumbnail(videoId)
        if (!youtubeVideoThumbnailPattern.containsMatchIn(raw)) return raw
        val resolvedId = youtubeVideoThumbnailPattern.find(raw)?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() } ?: videoId
        if (raw.contains("maxresdefault", ignoreCase = true)) {
            return buildMaxResYoutubeThumbnail(resolvedId).ifEmpty { raw }
        }
        if (raw.contains("oar", ignoreCase = true) || raw.contains("frame0", ignoreCase = true)) {
            return raw
        }
        return buildHighQualityYoutubeThumbnail(resolvedId).ifEmpty { raw }
    }

    fun resolveChannelAvatar(
        rawUrl: String?,
        size: Int = AVATAR_SIZE_LIST,
    ): String {
        val raw = rawUrl?.trim().orEmpty()
        if (raw.isEmpty()) return ""
        val isGoogleCdn = raw.contains("googleusercontent.com") || raw.contains("ggpht.com")
        if (!isGoogleCdn) return raw
        if (googleCdnSizePattern.containsMatchIn(raw)) {
            return raw.replace(googleCdnSizePattern, "=s$size-c-k-c0x00ffffff-no-rj")
        }
        return "$raw=s$size-c-k-c0x00ffffff-no-rj"
    }
}
