package io.github.aedev.flowmusic.utils

object ThumbnailUrlResolver {
    private val googleCdnSizePattern = Regex("""w\d+-h\d+""")
    private val googleCdnParamStartPattern = Regex("""=(?:w|s|h)""")

    fun isLocalUri(idOrUrl: String): Boolean =
        idOrUrl.startsWith("local_") ||
            idOrUrl.startsWith("file:") ||
            idOrUrl.startsWith("content:") ||
            idOrUrl.startsWith("/")

    fun resolveMusicThumbnail(
        videoId: String,
        rawUrl: String?,
        sizePx: Int = 544,
    ): String {
        val raw = rawUrl?.trim().orEmpty()
        if (raw.isEmpty()) {
            return if (videoId.isBlank() || isLocalUri(videoId)) "" else "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
        }
        if (isLocalUri(raw)) return raw
        if (raw.contains("lh3.googleusercontent.com") || raw.contains("yt3.ggpht.com")) {
            return when {
                googleCdnSizePattern.containsMatchIn(raw) ->
                    raw.replace(googleCdnSizePattern, "w$sizePx-h$sizePx")
                raw.contains("=") && googleCdnParamStartPattern.containsMatchIn(raw) ->
                    raw.replace(Regex("""=.*$"""), "=w$sizePx-h$sizePx-l90-rj")
                else -> "$raw=w$sizePx-h$sizePx-l90-rj"
            }
        }
        return raw
    }
}
