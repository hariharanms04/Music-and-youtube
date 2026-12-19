package io.github.aedev.raivotube.data.localmedia

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

data class LocalVideoItem(
    val id: Long,
    val uri: Uri,
    val title: String,
    val durationSeconds: Int,
    val sizeBytes: Long,
    val dateModifiedSec: Long,
    val folderName: String,
)

@Singleton
class LocalVideoRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    fun hasPermission(): Boolean {
        val perm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_VIDEO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        return ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
    }

    suspend fun loadLocalVideos(): List<LocalVideoItem> = withContext(Dispatchers.IO) {
        if (!hasPermission()) return@withContext emptyList()
        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.TITLE,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.DATE_MODIFIED,
            MediaStore.Video.Media.BUCKET_DISPLAY_NAME,
        )
        val sortOrder = "${MediaStore.Video.Media.DATE_MODIFIED} DESC"
        val result = mutableListOf<LocalVideoItem>()
        runCatching {
            context.contentResolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                sortOrder,
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val displayCol = cursor.getColumnIndex(MediaStore.Video.Media.DISPLAY_NAME)
                val titleCol = cursor.getColumnIndex(MediaStore.Video.Media.TITLE)
                val durationCol = cursor.getColumnIndex(MediaStore.Video.Media.DURATION)
                val sizeCol = cursor.getColumnIndex(MediaStore.Video.Media.SIZE)
                val dateCol = cursor.getColumnIndex(MediaStore.Video.Media.DATE_MODIFIED)
                val bucketCol = cursor.getColumnIndex(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val contentUri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)
                    val title = cursor.getStringOrNull(titleCol)?.takeIf { it.isNotBlank() }
                        ?: cursor.getStringOrNull(displayCol)
                        ?: "Local Video"
                    val durationMs = cursor.getLongOrZero(durationCol)
                    val sizeBytes = cursor.getLongOrZero(sizeCol)
                    val modified = cursor.getLongOrZero(dateCol)
                    val folder = cursor.getStringOrNull(bucketCol).orEmpty()
                    if (sizeBytes > 0L) {
                        result += LocalVideoItem(
                            id = id,
                            uri = contentUri,
                            title = title,
                            durationSeconds = (durationMs / 1000L).toInt(),
                            sizeBytes = sizeBytes,
                            dateModifiedSec = modified,
                            folderName = folder,
                        )
                    }
                }
            }
        }
        result
    }

    private fun android.database.Cursor.getStringOrNull(idx: Int): String? =
        if (idx >= 0 && !isNull(idx)) getString(idx) else null

    private fun android.database.Cursor.getLongOrZero(idx: Int): Long =
        if (idx >= 0 && !isNull(idx)) getLong(idx) else 0L
}
