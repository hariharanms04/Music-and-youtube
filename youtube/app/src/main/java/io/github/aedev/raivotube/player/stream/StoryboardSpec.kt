package io.github.aedev.raivotube.player.stream

import kotlin.math.ceil

data class StoryboardFrame(
    val sheetUrl: String,
    val col: Int,
    val row: Int,
    val cols: Int,
    val rows: Int,
)

data class StoryboardLevel(
    val width: Int,
    val height: Int,
    val frameCount: Int,
    val cols: Int,
    val rows: Int,
    val intervalMs: Long,
    val namePattern: String,
    val sigh: String,
)

data class StoryboardSpec(
    val baseUrl: String,
    val levelIndex: Int,
    val level: StoryboardLevel,
) {
    fun frameForTime(positionMs: Long, durationMs: Long): StoryboardFrame? {
        if (level.cols <= 0 || level.rows <= 0 || level.frameCount <= 0) return null
        val interval = if (level.intervalMs > 0L) {
            level.intervalMs
        } else {
            val dur = durationMs.coerceAtLeast(1_000L)
            (dur / level.frameCount.coerceAtLeast(1)).coerceAtLeast(1_000L)
        }
        val frameIdx = (positionMs.coerceAtLeast(0L) / interval).toInt()
            .coerceIn(0, (level.frameCount - 1).coerceAtLeast(0))
        val perSheet = level.cols * level.rows
        if (perSheet <= 0) return null
        val sheetIdx = frameIdx / perSheet
        val localIdx = frameIdx % perSheet
        val row = localIdx / level.cols
        val col = localIdx % level.cols

        val sheetName = level.namePattern.replace("\$M", sheetIdx.toString())
        var url = baseUrl
            .replace("\$L", levelIndex.toString())
            .replace("\$N", sheetName)
        if (level.sigh.isNotBlank() && !url.contains("sigh=")) {
            url += (if ('?' in url) '&' else '?') + "sigh=${level.sigh}"
        }
        return StoryboardFrame(
            sheetUrl = url,
            col = col,
            row = row,
            cols = level.cols,
            rows = level.rows,
        )
    }

    companion object {
        fun parse(rawSpec: String?): StoryboardSpec? {
            if (rawSpec.isNullOrBlank()) return null
            val parts = rawSpec.split('|')
            if (parts.size < 2) return null
            val baseUrl = parts[0].takeIf { it.startsWith("http") } ?: return null
            val levels = parts.drop(1).mapIndexedNotNull { idx, rawLevel ->
                val fields = rawLevel.split('#')
                if (fields.size < 8) return@mapIndexedNotNull null
                val w = fields[0].toIntOrNull() ?: return@mapIndexedNotNull null
                val h = fields[1].toIntOrNull() ?: return@mapIndexedNotNull null
                val count = fields[2].toIntOrNull() ?: return@mapIndexedNotNull null
                val cols = fields[3].toIntOrNull()?.takeIf { it > 0 } ?: return@mapIndexedNotNull null
                val rows = fields[4].toIntOrNull()?.takeIf { it > 0 } ?: return@mapIndexedNotNull null
                val intervalMs = fields[5].toLongOrNull() ?: 0L
                val namePattern = fields[6].ifBlank { "M\$M" }
                val sigh = fields[7]
                idx to StoryboardLevel(
                    width = w,
                    height = h,
                    frameCount = count,
                    cols = cols,
                    rows = rows,
                    intervalMs = intervalMs,
                    namePattern = namePattern,
                    sigh = sigh,
                )
            }
            if (levels.isEmpty()) return null
            // Prefer level 2 or highest reasonable level (up to ~160x90) for crisp scrubbing preview
            val chosen = levels.lastOrNull { it.second.width <= 200 } ?: levels.last()
            return StoryboardSpec(
                baseUrl = baseUrl,
                levelIndex = chosen.first,
                level = chosen.second,
            )
        }
    }
}
